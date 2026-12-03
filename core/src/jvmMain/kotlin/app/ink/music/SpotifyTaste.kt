package app.ink.music

import org.json.JSONObject
import java.io.File

/**
 * Your Spotify taste, for similar (the queue going on with songs like it; after Meld's, 2026-12-01): what radio's
 * three ears (YouTube Music's, Deezer's, Last.fm's) hear near a song, leant toward who you play on Spotify, and a
 * fourth ear, Spotify's own "fans also like" for the song's artist.
 *
 * Meld weighs your top artists (Spotify's public API, which turns the web player's passes away: SpotifyCanvas), so
 * here it's who your liked songs are by (the newest counting most) and the artists on your Spotify home: read once a
 * day, kept on disk (radio reads it with the app closed). An artist's "fans also like" is kept a month.
 */
object SpotifyTaste {
    private const val DAY = 86_400_000L
    private const val LIKED = 500

    @Volatile private var dir: File? = null
    @Volatile private var weights: Map<String, Double> = emptyMap()
    @Volatile private var readAt = 0L
    private val near = HashMap<String, Pair<List<String>, Long>>()

    /** Where it's kept (each app's own folder: the phone's player reads what its screens wrote); what's kept, taken back. */
    @Synchronized fun keepIn(d: File) {
        if (dir != null) return
        dir = d
        read()
        runCatching { JSONObject(File(d, "spotify-near.json").readText()).let { o -> o.keys().forEach { k ->
            o.optJSONObject(k)?.let { e -> near[k] = e.optJSONArray("names").let { a -> (0 until (a?.length() ?: 0)).map { a!!.optString(it) } } to e.optLong("at") }
        } } }
    }

    /** Read again from its file (the phone's player: its screens may have written it since). */
    @Synchronized fun read() {
        val d = dir ?: return
        runCatching {
            val o = JSONObject(File(d, "spotify-taste.json").readText())
            readAt = o.optLong("at")
            val w = o.optJSONObject("weights") ?: JSONObject()
            weights = w.keys().asSequence().associateWith { w.optDouble(it) }
        }
    }

    /** Signed out: nothing kept of your taste. */
    @Synchronized fun forget() {
        weights = emptyMap(); readAt = 0L
        dir?.let { File(it, "spotify-taste.json").delete() }
    }

    /** Read again from Spotify once a day (or `now`): your liked songs' artists, and those on your Spotify home. Blocking. */
    @Synchronized fun refresh(pass: SpotifyCanvas.Pass, now: Boolean = false): Boolean {
        val t = System.currentTimeMillis()
        if (!now && t - readAt < DAY && weights.isNotEmpty()) return false
        val liked = runCatching { SpotifyLibrary.songs(SpotifyLibrary.LIKED_ID, pass, max = LIKED) }.getOrNull() ?: return false
        val home = SpotifyHome.sections.value.flatMap { s -> s.items.filter { it.kind == SpotifyHome.Kind.ARTIST }.map { it.name } }
        val w = weightsOf(liked.map { it.artist }, home)
        if (w.isEmpty()) return false
        weights = w; readAt = t
        dir?.let { d -> runCatching { File(d, "spotify-taste.json").writeText(JSONObject().put("at", t).put("weights", JSONObject(w)).toString()) } }
        return true
    }

    /** How much you play this artist on Spotify: 0 (not at all, or no taste read) to 1 (most). Any of a song's artists counts. */
    fun of(artist: String): Double = if (weights.isEmpty()) 0.0 else
        artist.split(", ", " & ").maxOfOrNull { weights[who(it)] ?: 0.0 } ?: 0.0

    /** Whether there's a taste to lean on. */
    val known get() = weights.isNotEmpty()

    /**
     * Spotify's "fans also like" for an artist, its order (kept a month; blocking): the artist found by name, then
     * their page. Empty when Spotify hasn't them, or couldn't be asked.
     */
    fun near(artist: String, pass: SpotifyCanvas.Pass): List<String> {
        val k = who(artist)
        if (k.isEmpty()) return emptyList()
        synchronized(near) { near[k]?.takeIf { System.currentTimeMillis() - it.second < 30 * DAY }?.let { return it.first } }
        val names = runCatching {
            val uri = Tours.spotifyArtist(artist, pass) ?: return@runCatching emptyList()
            nearOf(SpotifyQueries.ask("queryArtistOverview", JSONObject().put("uri", uri).put("locale", "").put("includePrerelease", false), pass))
        }.getOrNull() ?: return emptyList()
        synchronized(near) {
            near[k] = names to System.currentTimeMillis()
            dir?.let { d -> runCatching {
                val o = JSONObject(); near.forEach { (n, v) -> o.put(n, JSONObject().put("names", org.json.JSONArray(v.first)).put("at", v.second)) }
                File(d, "spotify-near.json").writeText(o.toString())
            } }
        }
        return names
    }

    private val discovered = java.util.concurrent.ConcurrentHashMap<String, Pair<List<SpotifyHome.Item>, Long>>()

    /**
     * The playlists an artist is on, "discovered on" on their Spotify page (kept in memory a day; blocking). Empty when
     * Spotify hasn't them or couldn't be asked.
     */
    fun discoveredOn(artist: String, pass: SpotifyCanvas.Pass): List<SpotifyHome.Item> {
        val k = who(artist)
        if (k.isEmpty()) return emptyList()
        discovered[k]?.takeIf { System.currentTimeMillis() - it.second < DAY }?.let { return it.first }
        val lists = runCatching {
            val uri = Tours.spotifyArtist(artist, pass) ?: return@runCatching emptyList()
            discoveredOf(SpotifyQueries.ask("queryArtistOverview", JSONObject().put("uri", uri).put("locale", "").put("includePrerelease", false), pass))
        }.getOrNull() ?: return emptyList()
        discovered[k] = lists to System.currentTimeMillis()
        return lists
    }

    /** "Discovered on" on an artist's page (queryArtistOverview's answer), wherever it sits under that name: its playlists. */
    fun discoveredOf(root: JSONObject): List<SpotifyHome.Item> {
        val seen = HashSet<String>()
        fun walk(o: Any?, out: MutableList<SpotifyHome.Item>) {
            when (o) {
                is JSONObject -> o.keys().forEach { key ->
                    val v = o.opt(key)
                    if (key.startsWith("discoveredOn") && v is JSONObject) v.optJSONArray("items")?.let { a ->
                        for (i in 0 until a.length()) {
                            val w = a.optJSONObject(i) ?: continue
                            // a wrapper with its type, or just the playlist's data
                            val wrapped = if (w.has("__typename") && w.has("data")) w else JSONObject().put("__typename", "PlaylistResponseWrapper").put("data", w.optJSONObject("data") ?: w)
                            SpotifyHome.itemOf(wrapped)?.takeIf { it.kind == SpotifyHome.Kind.PLAYLIST && it.uri.startsWith("spotify:playlist:") && seen.add(it.uri) }?.let(out::add)
                        }
                    } else walk(v, out)
                }
                is JSONArray -> for (i in 0 until o.length()) walk(o.opt(i), out)
            }
        }
        return ArrayList<SpotifyHome.Item>().also { walk(root, it) }
    }

    // ---- worked out here (and tried on their own: SpotifyTasteTest) ----

    /** An artist's name as compared: lowercase, the first of several, no "the". */
    fun who(a: String) = Search.fold(a.substringBefore(", ").substringBefore(" & ").trim()).removePrefix("the ")

    /**
     * Each artist's weight, 0 to 1: their liked songs counted, the newest (first) counting most (the 500th half as
     * much as the first), the square root taken (one you love isn't a hundred times another), the most liked at 1; an
     * artist on your Spotify home counts as a few liked songs more.
     */
    fun weightsOf(liked: List<String>, home: List<String>): Map<String, Double> {
        val raw = HashMap<String, Double>()
        liked.forEachIndexed { i, a -> who(a).takeIf { it.isNotEmpty() }?.let { k -> raw[k] = (raw[k] ?: 0.0) + 1.0 / (1.0 + i / LIKED.toDouble()) } }
        home.forEach { a -> who(a).takeIf { it.isNotEmpty() }?.let { k -> raw[k] = (raw[k] ?: 0.0) + 3.0 } }
        val top = raw.values.maxOfOrNull { kotlin.math.sqrt(it) } ?: return emptyMap()
        return raw.mapValues { (_, v) -> kotlin.math.sqrt(v) / top }
    }

    /** "Fans also like" on an artist's page (queryArtistOverview's answer): their names, in its order. */
    fun nearOf(root: JSONObject): List<String> {
        val items = root.optJSONObject("data")?.optJSONObject("artistUnion")?.optJSONObject("relatedContent")
            ?.optJSONObject("relatedArtists")?.optJSONArray("items") ?: return emptyList()
        return (0 until items.length()).mapNotNull { items.optJSONObject(it)?.optJSONObject("profile")?.optString("name")?.takeIf { n -> n.isNotBlank() } }
    }
}

/**
 * The web player's passes kept for the phone's player (its own process, where radio runs with the app closed): written
 * by the screens as they use them, read while within their hour. In the app's own folder, as the computer keeps those
 * the phone hands it (SpotifyHanded); gone at signing out.
 */
object SpotifyPassKept {
    private fun file(dir: File) = File(dir, "spotify-pass.json")
    fun write(dir: File, pass: SpotifyCanvas.Pass) { runCatching { file(dir).writeText(pass.json()) } }
    fun read(dir: File): SpotifyCanvas.Pass? = runCatching { SpotifyCanvas.Pass.of(file(dir).readText()) }.getOrNull()?.takeIf { it.fresh }
    fun forget(dir: File) { file(dir).delete() }
}

/** What similar asks of Spotify (both apps' radio): its fourth ear, and the lean toward your taste. */
object SpotifyRadio {
    /** How far your taste moves a pick: an artist you play most on Spotify counts as much as being named by one more ear. */
    private const val LEAN = .5

    /**
     * Spotify's "fans also like" for the artist, the first six, each their best-known two songs (Deezer's, as Last.fm's
     * artists' are), the nearer artists weighing more. Blocking.
     */
    fun ear(artist: String, pass: SpotifyCanvas.Pass): List<Similar.Track> =
        SpotifyTaste.near(artist, pass).take(6).flatMapIndexed { i, a -> Similar.deezerTop(a, 2).map { it.copy(weight = (1.0 - i * .1) * it.weight) } }

    /** What a pick by this artist gains for your Spotify taste (0 with none read). */
    fun lean(artist: String) = LEAN * SpotifyTaste.of(artist)
}
