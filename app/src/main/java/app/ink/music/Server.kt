package app.ink.music

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Your own server: Navidrome, or any Subsonic one, over the Subsonic API. Signing in keeps the
 * address, the name and a salted token (md5 of the password and a random salt, as the API asks),
 * never the password. Every song comes down once (a few thousand in seconds) and is kept on disk,
 * so the library opens at once and catches up behind; songs stream, covers come by size.
 */
object Server {
    /** Who's signed in, where. `base` has no trailing slash. */
    data class Account(val base: String, val user: String, val salt: String, val token: String, val name: String)

    enum class SignIn { OK, WRONG, UNREACHABLE, NOT_A_SERVER }

    /** Android 17 asks before an app talks to the local network (a server at home); before it, INTERNET was enough. */
    val local: String? = if (android.os.Build.VERSION.SDK_INT >= 37) "android.permission.ACCESS_LOCAL_NETWORK" else null

    fun localAllowed(c: Context) = local == null || c.checkSelfPermission(local) == android.content.pm.PackageManager.PERMISSION_GRANTED

    private val _account = MutableStateFlow<Account?>(null)
    val account: StateFlow<Account?> = _account
    /** Songs on the server, last read; and whether a read is under way. */
    val count = MutableStateFlow(0)
    val syncing = MutableStateFlow(false)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var app: Context? = null

    // kept as a file, not prefs: the player's process reads it too (scrobbles), and prefs each
    // process caches would miss a sign-in made in the other
    private fun accountFile(c: Context) = File(c.filesDir, "server-account.json")
    private fun songsFile(c: Context) = File(c.filesDir, "server-songs.json")

    fun read(c: Context): Account? = runCatching {
        val o = JSONObject(accountFile(c).readText())
        Account(o.getString("base"), o.getString("user"), o.getString("salt"), o.getString("token"), o.optString("name", "server"))
    }.getOrNull()

    /** The screens' process: the account and the songs kept, then a fresh read behind. */
    fun start(c: Context) {
        if (app != null) return
        app = c.applicationContext
        val a = read(c) ?: return
        _account.value = a
        scope.launch {
            kept(c)?.let { Library.putServer(it); count.value = it.size }
            Loved.putServer(c.getSharedPreferences("loved", Context.MODE_PRIVATE).getStringSet("server", emptySet())!!.toSet())
            sync()
        }
    }

    suspend fun signIn(c: Context, address: String, user: String, password: String): SignIn = withContext(Dispatchers.IO) {
        val base = address.trim().trimEnd('/').let { if ("://" in it) it else "http://$it" }
        val salt = ByteArray(8).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        val a = Account(base, user.trim(), salt, md5(password + salt), "server")
        val answer = try { call(a, "ping") } catch (e: Exception) { return@withContext SignIn.UNREACHABLE }
            ?: return@withContext SignIn.NOT_A_SERVER
        if (answer.optString("status") != "ok") {
            // 40: wrong name or password; 41: token sign-in not allowed (LDAP servers)
            return@withContext if (answer.optJSONObject("error")?.optInt("code") in listOf(40, 41)) SignIn.WRONG else SignIn.NOT_A_SERVER
        }
        val named = a.copy(name = answer.optString("type").ifEmpty { "server" })
        accountFile(c).writeText(JSONObject().put("base", named.base).put("user", named.user).put("salt", named.salt)
            .put("token", named.token).put("name", named.name).toString())
        app = c.applicationContext
        _account.value = named
        scope.launch { sync() }
        SignIn.OK
    }

    fun signOut(c: Context) {
        accountFile(c).delete()
        songsFile(c).delete()
        _account.value = null
        count.value = 0
        Loved.putServer(emptySet())
        Library.putServer(emptyList())
    }

    /** Every song on the server, read anew: the records first (for their artists), then the songs. */
    fun sync() {
        val a = _account.value ?: return
        val c = app ?: return
        if (syncing.value) return
        syncing.value = true
        scope.launch {
            try {
                // whose each record is (a song says only who sings it)
                val recordArtist = HashMap<String, String>()
                var offset = 0
                while (true) {
                    val list = call(a, "getAlbumList2", "type" to "alphabeticalByName", "size" to 500, "offset" to offset)
                        ?.optJSONObject("albumList2")?.optJSONArray("album") ?: break
                    for (i in 0 until list.length()) list.optJSONObject(i)?.let { recordArtist[it.optString("id")] = it.optString("artist") }
                    if (list.length() < 500) break
                    offset += 500
                }
                val songs = ArrayList<Song>()
                val starred = HashSet<String>()
                offset = 0
                while (true) {
                    val list = call(a, "search3", "query" to "", "songCount" to 500, "songOffset" to offset, "artistCount" to 0, "albumCount" to 0)
                        ?.optJSONObject("searchResult3")?.optJSONArray("song") ?: break
                    for (i in 0 until list.length()) list.optJSONObject(i)?.let {
                        songs += song(a, it, recordArtist)
                        if (it.optString("starred").isNotEmpty()) starred += "n" + it.optString("id")
                    }
                    if (list.length() < 500) break
                    offset += 500
                }
                if (songs.isNotEmpty() || offset == 0) {
                    Library.putServer(songs)
                    Loved.putServer(starred)
                    readPlaylists()
                    c.getSharedPreferences("loved", Context.MODE_PRIVATE).edit().putStringSet("server", starred).apply()
                    count.value = songs.size
                    keep(c, songs)
                }
            } catch (e: Exception) {
                // unreachable this time (away from home, say): what's kept stays
            } finally {
                syncing.value = false
            }
        }
    }

    private fun song(a: Account, o: JSONObject, recordArtist: Map<String, String>): Song {
        val id = o.optString("id")
        val album = o.optString("albumId")
        val artist = o.optString("displayArtist").ifEmpty { o.optString("artist") }.ifEmpty { "unknown" }
        return Song(
            id = "n$id",
            uri = Uri.parse(url(a, "stream", "id" to id)),
            title = o.optString("title").ifEmpty { "untitled" },
            artist = artist.replace("; ", ", ").replace(" • ", ", "),
            album = o.optString("album"),
            albumId = "na$album",
            albumArtist = (recordArtist[album] ?: o.optString("displayAlbumArtist").ifEmpty { artist.substringBefore(", ") })
                .ifEmpty { "unknown" },
            duration = o.optLong("duration") * 1000,
            disc = o.optInt("discNumber", 1).coerceAtLeast(1),
            track = o.optInt("track"),
            year = o.optInt("year"),
            art = o.optString("coverArt").ifEmpty { null },
            bits = o.optInt("bitDepth"),
            rate = o.optInt("samplingRate"),
            format = o.optString("suffix").lowercase(),
            mime = o.optString("contentType"),
        )
    }

    /** A record's cover from the server, at about `px` a side; null if there's none. */
    fun cover(art: String, px: Int): Bitmap? {
        val a = _account.value ?: app?.let(::read) ?: return null
        val c = URL(url(a, "getCoverArt", "id" to art, "size" to px)).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000; c.readTimeout = 15_000
        return try {
            if (c.responseCode != 200 || c.contentType?.startsWith("image") != true) null
            else c.inputStream.use { BitmapFactory.decodeStream(it) }
        } finally { c.disconnect() }
    }

    /**
     * Tells the server a song was heard (`done`: played enough to count, else "playing now"),
     * from the player's process. Nothing comes back that matters; a miss is let go.
     */
    /** A playlist on the server: its name and how many songs. */
    data class Playlist(val id: String, val name: String, val count: Int)

    private val _playlists = MutableStateFlow<List<Playlist>>(emptyList())
    val playlists: StateFlow<List<Playlist>> = _playlists

    /** The server's playlists, read anew. */
    fun readPlaylists() {
        val a = _account.value ?: return
        scope.launch {
            val list = runCatching { call(a, "getPlaylists")?.optJSONObject("playlists")?.optJSONArray("playlist") }.getOrNull() ?: return@launch
            _playlists.value = (0 until list.length()).mapNotNull { list.optJSONObject(it) }
                .map { Playlist(it.optString("id"), it.optString("name").ifEmpty { "untitled" }, it.optInt("songCount")) }
                .sortedBy { Library.sortName(it.name) }
        }
    }

    /** A playlist's songs, in its order (as the library has them; one the library hasn't read yet, made from the answer). */
    suspend fun playlist(id: String): List<Song> = withContext(Dispatchers.IO) {
        val a = _account.value ?: return@withContext emptyList()
        val entries = runCatching { call(a, "getPlaylist", "id" to id)?.optJSONObject("playlist")?.optJSONArray("entry") }.getOrNull()
            ?: return@withContext emptyList()
        (0 until entries.length()).mapNotNull { entries.optJSONObject(it) }.map { o ->
            Library.song("n" + o.optString("id")) ?: song(a, o, emptyMap())
        }
    }

    /** Stars (or unstars) a server song: your love, as the server keeps it. */
    fun star(songId: String, on: Boolean) {
        val a = _account.value ?: return
        runCatching { call(a, if (on) "star" else "unstar", "id" to songId.removePrefix("n")) }
    }

    fun scrobble(c: Context, songId: String, done: Boolean) {
        val a = read(c) ?: return
        runCatching { call(a, "scrobble", "id" to songId.removePrefix("n"), "submission" to done) }
    }

    fun url(a: Account, method: String, vararg params: Pair<String, Any>): String {
        val q = (listOf("u" to a.user, "t" to a.token, "s" to a.salt, "v" to "1.16.1", "c" to "inkmusic", "f" to "json") + params)
            .joinToString("&") { (k, v) -> k + "=" + URLEncoder.encode(v.toString(), "UTF-8") }
        return "${a.base}/rest/$method?$q"
    }

    /** The answer's `subsonic-response`, or null when what came back isn't a Subsonic answer. Throws when unreachable. */
    private fun call(a: Account, method: String, vararg params: Pair<String, Any>): JSONObject? {
        val c = URL(url(a, method, *params)).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000; c.readTimeout = 30_000
        c.setRequestProperty("User-Agent", AGENT)
        return try {
            val body = (if (c.responseCode in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: return null
            runCatching { JSONObject(body).optJSONObject("subsonic-response") }.getOrNull()
        } finally { c.disconnect() }
    }

    private fun keep(c: Context, songs: List<Song>) = runCatching {
        val arr = JSONArray()
        songs.forEach { s ->
            arr.put(JSONObject().put("id", s.id).put("uri", s.uri.toString()).put("title", s.title).put("artist", s.artist)
                .put("album", s.album).put("albumId", s.albumId).put("albumArtist", s.albumArtist).put("duration", s.duration)
                .put("disc", s.disc).put("track", s.track).put("year", s.year).put("art", s.art ?: "")
                .put("bits", s.bits).put("rate", s.rate).put("format", s.format).put("mime", s.mime))
        }
        songsFile(c).writeText(arr.toString())
    }

    private fun kept(c: Context): List<Song>? = runCatching {
        val arr = JSONArray(songsFile(c).readText())
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Song(o.getString("id"), Uri.parse(o.getString("uri")), o.getString("title"), o.getString("artist"), o.getString("album"),
                o.getString("albumId"), o.getString("albumArtist"), o.getLong("duration"), o.getInt("disc"), o.getInt("track"),
                o.getInt("year"), o.optString("art").ifEmpty { null },
                o.optInt("bits"), o.optInt("rate"), o.optString("format"), o.optString("mime"))
        }
    }.getOrNull()

    private fun md5(s: String) = MessageDigest.getInstance("MD5").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
}
