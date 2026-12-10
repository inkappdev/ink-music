package app.ink.music

import kotlinx.datetime.LocalDate

/**
 * What people pick, read from their own public feeds (2026-10-28): critics' records (Pitchfork's reviews, Stereogum's
 * album of the week, Bandcamp Daily's album of the
 * day, NME's and the Quietus's reviews, Aquarium Drunkard), songs (Pitchfork's track reviews, Gorilla vs. Bear), and
 * what DJs are playing this minute on the stations ink radio keeps. Each a name and who picked it, with the line they
 * said where there is one; the apps find it on YouTube Music to play and its cover on iTunes. Plain Java, shared.
 */
object Curation {
    /** A record or a song someone picked: what, by whom, who picked it and when, what they said. */
    data class Pick(
        val record: Boolean, val title: String, val artist: String, val from: String,
        val said: String, val link: String, val at: Long, val art: String?,
    )

    /** A song on the air now: the station's key (ink radio's id), its name, the song and its cover. */
    data class Aired(val station: String, val name: String, val title: String, val artist: String, val art: String?)

    // ---- the critics' feeds ----

    private class Item(val title: String, val link: String, val at: Long, val text: String, val raw: String, val tags: List<String>, val thumb: String?)

    private fun items(url: String): List<Item> = runCatching {
        Regex("<item>(.*?)</item>", RegexOption.DOT_MATCHES_ALL).findAll(get(url)).map { m ->
            val it = m.groupValues[1]
            fun tag(t: String) = Regex("<$t[^>]*>(.*?)</$t>", RegexOption.DOT_MATCHES_ALL).find(it)?.groupValues?.get(1)?.let(::cdata).orEmpty()
            val raw = tag("description")
            Item(
                title = plain(tag("title")), link = plain(tag("link")),
                at = rfc1123(plain(tag("pubDate"))) ?: 0L,
                text = sentence(plain(raw)), raw = raw,
                tags = Regex("<category[^>]*>(.*?)</category>", RegexOption.DOT_MATCHES_ALL).findAll(it).map { c -> plain(cdata(c.groupValues[1])) }.toList(),
                thumb = Regex("""<media:thumbnail url="([^"]+)"""").find(it)?.groupValues?.get(1),
            )
        }.toList()
    }.getOrDefault(emptyList())

    private val QUOTES = "\"“”‘’'"

    /** Every pick from every feed, the newest first (a feed that won't answer is passed over). */
    fun picks(): List<Pick> = listOf(::pitchforkRecords, ::pitchforkSongs, ::stereogum, ::bandcamp, ::nme, ::quietus, ::aquarium, ::gorilla, ::npr, ::dusted, ::stereofox, ::fader,
        ::bestFit, ::diy, ::wire, ::deadOceans)
        .flatMap { f -> runCatching { f() }.getOrDefault(emptyList()) }
        .filter { it.title.isNotBlank() && it.artist.isNotBlank() }
        .sortedByDescending { it.at }

    /**
     * A new song said in a headline (2026-11-07, The Line of Best Fit's and DIY's news): "ELIO signs to FADER Label, shares
     * new single “PRIMADONNA”": the artist before the first doing word, the song in its quotes. Headlines without a
     * quoted song (tours, lineups, EPs) are passed over.
     */
    private val HEADLINE = Regex("""^(.{1,60}?)\s+(?:signs?|shares?|releases?|drops?|unveils?|returns?|announces?|is|are|teams?|reunites?|debuts?|offers?|previews?|delivers?|channels?|gets?|goes|go|celebrates?|makes?|marks?)\b.*?[“"‘]([^”"’]{1,80})[”"’]""")

    private fun headlineSongs(url: String, from: String) = items(url).mapNotNull { i ->
        val m = HEADLINE.find(i.title) ?: return@mapNotNull null
        val artist = m.groupValues[1].trim().trimEnd(',')
        if (artist.split(' ').size > 6) return@mapNotNull null
        Pick(false, m.groupValues[2].trim(), artist, from, i.text, i.link, i.at, i.thumb)
    }

    /** The Line of Best Fit: songs from its news, and its album reviews ("Shygirl's SWALLOW! is brutally romantic..."). */
    private fun bestFit(): List<Pick> {
        val all = items("https://www.thelineofbestfit.com/feed")
        val records = all.filter { i -> i.tags.any { it.equals("Albums", true) } }.mapNotNull { i ->
            val m = Regex("""^(.{1,50}?)[’']s?\s+(.{1,80}?)\s+(?:is|are|was|finds?|sees?|offers?|marks?|proves?|shows?|feels?)\b""").find(i.title) ?: return@mapNotNull null
            Pick(true, m.groupValues[2].trim(), m.groupValues[1].trim(), "the line of best fit", i.text, i.link, i.at, i.thumb)
        }
        return records + headlineSongs("https://www.thelineofbestfit.com/feed", "the line of best fit")
    }

    /**
     * The Wire's reviews: "“A weathered and productive artist refining his craft”: Mike Ladd reviewed", the record in its
     * blurb (artist in bold, record in italics, then the label); what the critic said is the quote.
     */
    private fun wire() = items("https://www.thewire.co.uk/rss").filter { it.title.endsWith(" reviewed") }.mapNotNull { i ->
        val m = Regex("""<strong>\s*(.+?)\s*<br>\s*</strong>\s*<em>\s*(.+?)\s*<br>\s*</em>""", RegexOption.DOT_MATCHES_ALL)
            .find(i.raw.replace("&lt;", "<").replace("&gt;", ">")) ?: return@mapNotNull null
        val said = Regex("""^[“"](.+)[”"]:""").find(i.title)?.groupValues?.get(1).orEmpty()
        Pick(true, plain(m.groupValues[2]), plain(m.groupValues[1]), "the wire", said, i.link, i.at, i.thumb)
    }

    /** Dead Oceans' own news: its new songs ("Phoebe Bridgers Releases Holiday Track “Anything”") and albums ("CLAUD RELEASES NEW ALBUM ‘ME AND THE MUSIC’"). */
    private fun deadOceans(): List<Pick> {
        val all = items("https://deadoceans.com/feed/")
        val records = all.mapNotNull { i ->
            val m = Regex("""^(.{1,50}?)\s+releases?\s+(?:a\s+)?(?:new\s+)?album\s+[‘'“"](.{1,80}?)[’'”"](?:\s|$)""", RegexOption.IGNORE_CASE).find(i.title) ?: return@mapNotNull null
            Pick(true, m.groupValues[2].trim(), m.groupValues[1].trim(), "dead oceans", "", i.link, i.at, i.thumb)
        }
        // its headlines are in capitals ("Releases"), which HEADLINE's doing words don't match; a song is in double quotes,
        // a record or EP in single ones; its blurbs only repeat the headline
        val headline = Regex("""^(.{1,60}?)\s+(?:releases?|shares?|signs?|announces?|premieres?)\b.*?[“"]([^”"]{1,80})[”"]""", RegexOption.IGNORE_CASE)
        val songs = all.mapNotNull { i ->
            val m = headline.find(i.title) ?: return@mapNotNull null
            val artist = m.groupValues[1].trim().trimEnd(',')
            if (artist.split(' ').size > 6) return@mapNotNull null
            Pick(false, m.groupValues[2].trim(), artist, "dead oceans", "", i.link, i.at, i.thumb)
        }
        return records + songs
    }

    /** DIY: the new songs its news says (its own new bands, Neu, among them). */
    private fun diy() = headlineSongs("https://diymag.com/feed", "diy")

    /** The artist from Pitchfork's link (".../reviews/albums/the-olivia-tremor-control-the-same-place/"), the title's slug taken off its end. */
    private fun slugArtist(link: String, title: String): String {
        val slug = link.trimEnd('/').substringAfterLast('/')
        // as Pitchfork makes its slugs: apostrophes gone ("It’s" its), "&" and; what's in brackets sometimes left off,
        // sometimes kept as words (2026-11-08: "untitled (halo)" by "untitled halo untitled halo", "Drukqs (25th
        // Anniversary Edition)" by "aphex twin drukqs 25th anniversary edition": the record's name read as the artist's)
        fun slugOf(t: String) = t.lowercase().replace(Regex("[’']"), "").replace("&", "and").replace(Regex("[^a-z0-9]+"), "-").trim('-')
        val names = listOf(slugOf(title), slugOf(title.replace(Regex("\\s*[(\\[].*?[)\\]]"), ""))).filter { it.isNotEmpty() }.distinct()
        val artist = names.firstNotNullOfOrNull { t -> slug.takeIf { it.endsWith("-$t") }?.removeSuffix("-$t") }
            ?: names.firstNotNullOfOrNull { t -> slug.takeIf { it.contains("-$t-") }?.substringBefore("-$t-") }
            ?: slug.removeSuffix(names.last())
        return artist.trim('-').split('-').joinToString(" ")
    }

    private fun pitchforkRecords() = items("https://pitchfork.com/feed/feed-album-reviews/rss").map { i ->
        // the cover's own file name says it best: "The Olivia Tremor Control The Same Place.jpg"
        val file = i.thumb?.let { urlDecode(it.substringAfterLast('/')).substringBeforeLast('.') }.orEmpty()
        val artist = file.takeIf { it.endsWith(i.title, true) }?.dropLast(i.title.length)?.trim(' ', '-', '–')?.ifEmpty { null } ?: slugArtist(i.link, i.title)
        Pick(true, i.title, artist, "pitchfork", i.text, i.link, i.at, i.thumb?.takeIf { file.isNotEmpty() })
    }

    private fun pitchforkSongs() = items("https://pitchfork.com/feed/feed-track-reviews/rss").map { i ->
        val title = i.title.substringBefore(" [").trim(*QUOTES.toCharArray())
        Pick(false, title, slugArtist(i.link, title), "pitchfork", i.text, i.link, i.at, null)
    }

    /** "Album Of The Week: DIIV ZIRP!", the record in italics in its description. */
    private fun stereogum() = items("https://www.stereogum.com/category/album-of-the-week/feed/").mapNotNull { i ->
        val m = Regex("Album Of The Week:\\s*(.+?)\\s*<em>(.+?)</em>").find(i.raw.replace("&lt;", "<").replace("&gt;", ">")) ?: return@mapNotNull null
        Pick(true, plain(m.groupValues[2]), plain(m.groupValues[1]), "stereogum", "", i.link, i.at, null)
    }

    /** Bandcamp Daily's album of the day: "Josh Johnson, “Animative”". */
    private fun bandcamp() = items("https://daily.bandcamp.com/feed").filter { "Album of the Day" in it.tags }.mapNotNull { i ->
        val m = Regex("^(.+),\\s*[“\"](.+)[”\"]$").find(i.title) ?: return@mapNotNull null
        Pick(true, m.groupValues[2], m.groupValues[1], "bandcamp daily", i.text.removeSuffix("Read full story on the Bandcamp Daily.").trim(), i.link, i.at, null)
    }

    /** NME's reviews: "DIIV – ‘ZIRP!’ review: pop meets politics on their most adventurous record yet". */
    private fun nme() = items("https://www.nme.com/reviews/album/feed").mapNotNull { i ->
        val m = Regex("^(.+?)\\s+[–-]\\s+[‘'\"“](.+?)[’'\"”]\\s+review:?\\s*(.*)$").find(i.title) ?: return@mapNotNull null
        Pick(true, m.groupValues[2], m.groupValues[1], "nme", m.groupValues[3], i.link, i.at, null)
    }

    /** The Quietus's reviews: "Dis Fig – What To Make Of These Mortal Hands". */
    private fun quietus() = items("https://www.thequietus.com/feed").filter { "Reviews" in it.tags }.mapNotNull { i ->
        val (a, t) = i.title.split(" – ", " - ").takeIf { it.size == 2 } ?: return@mapNotNull null
        // its blurb begins with the artist and record again
        Pick(true, t, a, "the quietus", i.text.removePrefix("$a $t").trim(), i.link, i.at, null)
    }

    /** Aquarium Drunkard: "Surprise Chef :: Frogs In A Pond" (its shows, interviews and podcasts aside). */
    private fun aquarium() = items("https://aquariumdrunkard.com/feed/").filter { "Podcast" !in it.tags }.mapNotNull { i ->
        val (a, t) = i.title.split(" :: ").takeIf { it.size == 2 } ?: return@mapNotNull null
        // its columns (films, interviews, shows) aren't records
        if (a.startsWith("Transmissions") || a == "Videodrome" || t.startsWith("(") || t.contains("Interview", true) || a.contains("Aquarium Drunkard")) return@mapNotNull null
        Pick(true, t, a, "aquarium drunkard", i.text, i.link, i.at, null)
    }

    /** Gorilla vs. Bear: "Helena Deland – Tip of My Tongue" a song; "listen to Boyhood’s <i>I’ll Dream InStead</i>" a record. */
    private fun gorilla() = items("https://www.gorillavsbear.net/feed/").mapNotNull { i ->
        val record = Regex("^listen to (.+?)[’']s (.+)$", RegexOption.IGNORE_CASE).find(i.title)
        when {
            record != null -> Pick(true, record.groupValues[2], record.groupValues[1], "gorilla vs. bear", "", i.link, i.at, null)
            i.title.startsWith("photos", true) || i.title.startsWith("video", true) -> null
            else -> i.title.split(" – ").takeIf { it.size == 2 }?.let { (a, t) -> Pick(false, t.substringBefore(" / "), a, "gorilla vs. bear", "", i.link, i.at, null) }
        }
    }

    /**
     * NPR Music's New Music Friday: each week public radio's DJs (KCRW, Radio Milwaukee, KUTX...) and NPR's critics on
     * the week's best records, listed in the episode's notes: "Album No. 1 - Michael Kiwanuka, 'Fudge'", then the
     * lightning round's "- Josh Johnson, 'Animative'". Added 2026-10-29 (the picks were Pitchfork heavy).
     */
    private fun npr() = items("https://feeds.npr.org/510019/podcast.xml").filter { it.title.startsWith("New Music Friday") }.take(4).flatMap { i ->
        val notes = plain(i.raw.replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")).replace('\u00A0', ' ').replace(Regex("\\s+"), " ")
        // a title can hold an apostrophe ('It's a Style Sport'): it ends at the quote before the next pick, a time or the end
        val title = "'(.+?)'(?=\\s*(?:\\(|-\\s|•|Sample|Credits|$))"
        val top = Regex("Album No\\.?\\s*\\d+\\s*-\\s*(.+?),\\s*$title").findAll(notes).map { it.groupValues[1] to it.groupValues[2] }.toList()
        val quick = notes.substringAfter("Lightning Round", "").let { r -> Regex("(?:-|•)\\s*(.+?),\\s*$title").findAll(r).map { it.groupValues[1] to it.groupValues[2] }.toList() }
        // the starting five first: a little newer than the lightning round, so they lead when the week's are shown
        (top.mapIndexed { n, (a, t) -> Pick(true, t, a.trim(), "npr music", "", i.link, i.at + 60_000L * (10 - n), null) } +
            quick.map { (a, t) -> Pick(true, t, a.trim(), "npr music", "", i.link, i.at, null) })
    }

    /** Stereofox's songs, a few a day (electronic, r&b, dream pop, uk garage...): "Logic1000 – The Girl (feat. yunè pinku)". */
    private fun stereofox() = items("https://www.stereofox.com/feed/").filter { "Songs" in it.tags }.mapNotNull { i ->
        val (a, t) = i.title.split(" – ").takeIf { it.size == 2 } ?: return@mapNotNull null
        Pick(false, t.replace(Regex("\\s*\\((ft|feat)\\.?[^)]*\\)", RegexOption.IGNORE_CASE), "").trim(), a.trim(), "stereofox", i.text, i.link, i.at, null)
    }

    /** The FADER's songs you need right now, each Wednesday: the list is on its page ("Lambrini Girls, “Spilt”"), the feed says only that it's up. */
    private fun fader() = items("https://www.thefader.com/feed/").filter { it.title.contains("songs you need", true) }.take(2).flatMap { i ->
        // each song its own headline: <h5 class="headline">Dead Man's Bones, “Lost In The Night”</h5>
        Regex("""<h5 class="headline"[^>]*>(.*?)</h5>""", RegexOption.DOT_MATCHES_ALL).findAll(get(i.link))
            .mapNotNull { m -> Regex("^(.{1,80}?),\\s*[“\"](.{1,100})[”\"]$").find(plain(m.groupValues[1])) }
            .mapIndexed { n, m -> Pick(false, m.groupValues[2], m.groupValues[1], "the fader", "", i.link, i.at - 60_000L * n, null) }.toList()
    }

    /** Dusted, the independent and experimental reviews: "Imperial Teen — All Over You (Merge)", a review a day. */
    private fun dusted() = items("https://dustedmagazine.tumblr.com/rss").mapNotNull { i ->
        // its titles come escaped twice ("&amp;mdash;")
        val m = Regex("^(.+?)\\s+[—–]\\s+(.+?)(?:\\s+\\(([^()]*)\\))?$").find(plain(i.title)) ?: return@mapNotNull null
        Pick(true, m.groupValues[2], m.groupValues[1], "dusted", i.text, i.link, i.at, null)
    }

    // ---- electronic ----

    /**
     * Electronic music, picked by its own writers (2026-10-29, whose picks have no feed): Bandcamp Daily's monthly
     * electronic and ambient columns, A Closer
     * Listen, Igloo and Headphone Commute's reviews (records); Inverted Audio's and Headphone Commute's premieres
     * (club tracks). Apart from the critics' picks, so those aren't made all ambient. The newest first.
     */
    fun electronic(): List<Pick> = listOf({ bandcampColumn("best-electronic") }, { bandcampColumn("best-ambient") }, ::closerListen, ::igloo, ::headphone, ::inverted)
        .flatMap { f -> runCatching { f() }.getOrDefault(emptyList()) }
        .filter { it.title.isNotBlank() && it.artist.isNotBlank() }
        .sortedByDescending { it.at }

    /**
     * A Bandcamp Daily column's newest month: each record its heading, the artist and the record's own page (so its
     * cover is the page's).
     */
    private fun bandcampColumn(slug: String): List<Pick> {
        val post = Regex("""href="(/$slug/[^"]+)"""").find(get("https://daily.bandcamp.com/$slug"))?.groupValues?.get(1) ?: return emptyList()
        val link = "https://daily.bandcamp.com$post"
        val page = get(link)
        val at = Regex(""""datePublished"\s*:\s*"([^"]+)"""").find(page)?.groupValues?.get(1)
            ?.let { iso8601(it) } ?: (nowMs() - 14L * 86_400_000)
        // each record a heading: the artist, then its link with its name ("<h3>claire rousay & Martyna Basta<br><a
        // href=...><em>hotel room</em></a></h3>"; the player beside it names the label's page, not the artist)
        val records = Regex("""<h3>\s*([^<]+?)<br\s*/?>\s*<a href="([^"]+)"[^>]*>(.*?)</a>\s*</h3>""", RegexOption.DOT_MATCHES_ALL).findAll(page).map { m ->
            Pick(true, plain(m.groupValues[3]), plain(m.groupValues[1]), "bandcamp daily", "", m.groupValues[2], 0, null) to m.range.first
        }
        // a track: the artist, then its name in quotes ("<h3>Yazmin Lacey<a href=...>“Sweetest Season (Karen Nyame KG Remix)”</a>")
        val tracks = Regex("""<h3>\s*([^<]+?)\s*<a href="([^"]+)"[^>]*>\s*[“"]([^”“"<]+)[”“"]""").findAll(page).map { m ->
            Pick(false, plain(m.groupValues[3]), plain(m.groupValues[1]), "bandcamp daily", "", m.groupValues[2], 0, null) to m.range.first
        }
        // in the column's order
        return (records + tracks).sortedBy { it.second }.mapIndexed { n, (p, _) -> p.copy(at = at - 60_000L * n) }.filter { it.artist.isNotBlank() }.toList()
    }

    /** A Closer Listen, ambient to modern composition, a review a day: "Carmen Villain ~ Memoria". */
    private fun closerListen() = items("https://acloserlisten.com/feed/").mapNotNull { i ->
        val (a, t) = i.title.split(" ~ ").takeIf { it.size == 2 } ?: return@mapNotNull null
        Pick(true, t.trim(), a.trim(), "a closer listen", i.text, i.link, i.at, null)
    }

    /** Igloo's reviews: "Vigilant :: Thread of Memories (Glacial Movements)", the label left off; its splits ("[2View]") passed over. */
    private fun igloo() = items("https://igloomag.com/feed").filter { "Reviews" in it.tags && "[2View]" !in it.title }.mapNotNull { i ->
        val (a, t) = i.title.split(" :: ").takeIf { it.size == 2 } ?: return@mapNotNull null
        Pick(true, t.replace(Regex("\\s*\\([^()]*\\)\\s*$"), "").trim(), a.trim(), "igloo", i.text, i.link, i.at, null)
    }

    /** Headphone Commute: its reviews of records ("Benoît Pioulard – Stanza IV") and its track premieres. */
    private fun headphone() = items("https://headphonecommute.com/feed/").mapNotNull { i ->
        val record = i.tags.any { it in setOf("Albums", "EPs", "Reviews") }
        val song = "Track Premiere" in i.tags
        if (!record && !song) return@mapNotNull null
        val (a, t) = i.title.split(" – ").takeIf { it.size == 2 } ?: return@mapNotNull null
        Pick(record, t.trim(), a.trim(), "headphone commute", i.text, i.link, i.at, null)
    }

    /** Inverted Audio's premieres, house and techno and the edges of both: "Premiere: Masaka Masaka – Say". */
    private fun inverted() = items("https://inverted-audio.com/feed/").filter { it.title.startsWith("Premiere:") }.mapNotNull { i ->
        val (a, t) = i.title.removePrefix("Premiere:").split(" – ").takeIf { it.size == 2 } ?: return@mapNotNull null
        Pick(false, t.trim(), a.trim(), "inverted audio", i.text, i.link, i.at, null)
    }

    // ---- new from your artists ----

    /** A pick by an artist you know: the pick, the artist as you know them, how often you've played them (0: only kept). */
    data class Yours(val pick: Pick, val artist: String, val plays: Int)

    /** An artist's name as compared: lower case, "the" off its front, letters and digits only. */
    private fun bare(name: String) = name.lowercase().removePrefix("the ").filter { it.isLetterOrDigit() }

    /**
     * New from your artists (2026-10-29, listen's top): the picks (out this Friday, the critics', electronic's)
     * by an artist you've played or keep, the most played first. `known` is every artist of yours (lower case) and how
     * often you've played them; a pick's artists are split where several share it ("Axel Boman & Superpitcher") and
     * matched whole, so "Air" isn't "Air Supply". One a record.
     */
    fun yours(picks: List<Pick>, known: Map<String, Int>): List<Yours> {
        val byBare = HashMap<String, Pair<String, Int>>()
        known.forEach { (name, n) -> bare(name).takeIf { it.length >= 2 }?.let { k -> if ((byBare[k]?.second ?: -1) < n) byBare[k] = name to n } }
        val split = Regex("""\s*(?:,|&|/|\+|\bx\b|\band\b|\bwith\b|\bfeat\.?|\bft\.?|\bvs\.?)\s*""", RegexOption.IGNORE_CASE)
        return picks.mapNotNull { p ->
            (listOf(p.artist) + p.artist.split(split)).map { it.trim() }.filter { it.isNotEmpty() }
                .mapNotNull { a -> byBare[bare(a)] }.maxByOrNull { it.second }?.let { (name, n) -> Yours(p, name, n) }
        }.distinctBy { key(it.pick) }.sortedByDescending { it.plays }.let { l -> apart(l) { it.artist.lowercase() } }
    }

    /**
     * In its order, but never two by one artist side by side (2026-11-10: new from your artists showed an artist's two
     * releases next to each other): each place takes the first not by the one before it; where only theirs are left,
     * they come last.
     */
    fun <T> apart(list: List<T>, who: (T) -> String): List<T> {
        val left = list.toMutableList()
        val out = ArrayList<T>(list.size)
        while (left.isNotEmpty()) {
            val before = out.lastOrNull()?.let(who)
            val i = left.indexOfFirst { who(it) != before }.takeIf { it >= 0 } ?: 0
            out += left.removeAt(i)
        }
        return out
    }

    // ---- out this friday ----

    /** A record out this week: who, what, its label and genres, where it's heard (Bandcamp, Apple Music), the thread's mark. */
    data class Release(val title: String, val artist: String, val label: String, val genres: List<String>, val link: String, val mark: String)

    /** This week's releases: the week's day ("october 23rd"), the thread, the records; null when Reddit won't say. */
    data class Week(val day: String, val thread: String, val releases: List<Release>)

    /**
     * Every record out this week, from r/indieheads' New Music Friday thread (2026-10-29): its newest one,
     * read from Reddit's search feed (its JSON turns apps away), each record "<strong>Artist - <a>Title</a></strong>",
     * then "Label: ..." and "Genre: ...". One person types it by hand each Friday, so a record that strays from that
     * shape is passed over; Reddit may close the feed to apps, and then the shelf isn't shown.
     */
    fun outThisFriday(): Week? = runCatching {
        val feed = get("https://www.reddit.com/r/indieheads/search.rss?q=title%3A%22new+music+friday%22&restrict_sr=1&sort=new")
        val entry = Regex("<entry>(.*?)</entry>", RegexOption.DOT_MATCHES_ALL).findAll(feed).map { it.groupValues[1] }
            .firstOrNull { Regex("<title>New Music Friday", RegexOption.IGNORE_CASE).containsMatchIn(it) } ?: return null
        val title = plain(Regex("<title>(.*?)</title>").find(entry)?.groupValues?.get(1).orEmpty())
        val thread = Regex("<link href=\"([^\"]+)\"").find(entry)?.groupValues?.get(1).orEmpty()
        val body = Regex("<content[^>]*>(.*?)</content>", RegexOption.DOT_MATCHES_ALL).find(entry)?.groupValues?.get(1).orEmpty()
            .replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'").replace("&amp;", "&")
        val one = Regex("""<p>\s*([^<]*?)\s*<strong>(.+?)\s+[-–]\s+(?:<a href="([^"]*)">)?(.+?)(?:</a>)?\s*</strong>\s*</p>\s*<p>\s*Label:\s*(.*?)</p>\s*<p>\s*Genres?:\s*(.*?)</p>""",
            RegexOption.DOT_MATCHES_ALL)
        val releases = one.findAll(body).map { m ->
            val g = m.groupValues
            Release(plain(g[4]), plain(g[2]), plain(g[5]).takeUnless { it.equals("n/a", true) }.orEmpty(),
                plain(g[6]).split(",").map { it.trim() }.filter { it.isNotEmpty() }, g[3], plain(g[1]))
        }.filter { it.title.isNotBlank() && it.artist.isNotBlank() }.distinctBy { key(Pick(true, it.title, it.artist, "", "", "", 0, null)) }.toList()
        if (releases.isEmpty()) null
        else Week(title.substringAfter(":").substringBefore(",").substringBefore("(").trim().lowercase(), thread, releases)
    }.getOrNull()

    /** The kinds a week's records are filtered by: a broad name, and the words in their genres that put a record in it. */
    private val KINDS = listOf(
        "indie and rock" to listOf("indie", "rock", "punk", "shoegaze", "post-", "slowcore", "emo", "grunge", "power pop", "dream pop", "jangle"),
        "folk and songwriters" to listOf("folk", "singer-songwriter", "singer/songwriter", "country", "americana", "bluegrass"),
        "pop" to listOf("pop"),
        "hip hop and r&b" to listOf("hip hop", "hip-hop", "rap", "r&b", "soul", "funk", "trap"),
        "electronic" to listOf("electronic", "house", "techno", "idm", "electro", "dance", "synth", "club", "uk garage", "breakbeat"),
        "ambient and out there" to listOf("ambient", "experimental", "drone", "minimal", "classical", "industrial", "noise", "musique"),
        "jazz" to listOf("jazz"),
        "metal and heavy" to listOf("metal", "hardcore", "doom", "sludge", "grind"),
    )

    /**
     * The cover a record's link shows: a Bandcamp page's own (its og:image, made 700 across), an Apple Music link's
     * (iTunes looked up by its id); null for anything else.
     */
    fun coverAt(link: String): String? = runCatching {
        when {
            "bandcamp.com" in link -> Regex("""<meta property="og:image" content="([^"]+)"""").find(get(link))?.groupValues?.get(1)
                ?.replace(Regex("_\\d+\\.jpg$"), "_16.jpg")
            "music.apple.com" in link -> Regex("/(\\d{6,})").findAll(link.substringBefore("?")).lastOrNull()?.groupValues?.get(1)?.let { id ->
                JSONObject(get("https://itunes.apple.com/lookup?id=$id")).optJSONArray("results")?.optJSONObject(0)
                    ?.optString("artworkUrl100")?.takeIf { it.isNotEmpty() }?.replace(Regex("/\\d+x\\d+[a-z-]*\\.(jpg|png)$"), "/1200x1200bb.$1")
            }
            else -> null
        }
    }.getOrNull()

    /**
     * A review page's own picture of the record, when nothing else has one (2026-10-30: A Closer Listen's Serene Din,
     * Inverted Audio's premiere of Masaka Masaka's "Say"): its link preview (og:image), only when it says it's square,
     * as a sleeve is (a press photo is wider, and would be taken for the cover).
     */
    fun squareImageAt(link: String): String? = runCatching {
        if (!link.startsWith("http")) return null
        val html = get(link)
        fun meta(name: String) = Regex("""<meta[^>]+property="$name"[^>]+content="([^"]+)"""").find(html)?.groupValues?.get(1)
        val w = meta("og:image:width")?.toIntOrNull(); val h = meta("og:image:height")?.toIntOrNull()
        if (w == null || w != h || w < 300) return null
        meta("og:image")?.replace("&#038;", "&")?.replace("&amp;", "&")
    }.getOrNull()

    /** A week's records by kind (a record can be in several), the kinds with three or more, the most first. */
    fun kinds(releases: List<Release>): List<Pair<String, List<Release>>> = KINDS.map { (name, words) ->
        name to releases.filter { r -> r.genres.any { g -> words.any { w -> w in g.lowercase() } } }
    }.filter { it.second.size >= 3 }.sortedByDescending { it.second.size }

    /**
     * Picks shown fairly: the publications taking turns, each one's newest first, so one that reviews five records a day
     * (Pitchfork) doesn't fill the shelf; `from` is a pick's publication.
     */
    fun <T> fair(items: List<T>, from: (T) -> String): List<T> {
        // ink's own lists (INK) every third, not one turn among fifteen (2026-11-23: they keep the shelves fresh)
        val (ours, theirs) = items.partition { from(it) == INK }
        val each = theirs.groupBy(from).values.toList()
        val turns = (0 until (each.maxOfOrNull { it.size } ?: 0)).flatMap { n -> each.mapNotNull { it.getOrNull(n) } }
        if (ours.isEmpty()) return turns
        val out = ArrayList<T>(items.size)
        var o = 0; var t = 0
        while (o < ours.size || t < turns.size) {
            if (out.size % 3 == 2 && o < ours.size) out += ours[o++]
            else if (t < turns.size) out += turns[t++]
            else out += ours[o++]
        }
        return out
    }

    /** INK's own picks, from the lists ink follows and passes on: shown as "ink curated", never by whose. */
    const val INK = "ink curated"

    /**
     * The record of the day: one picked by people, from the last four weeks, the same all day; one more than one critic
     * named first. Null with none.
     */
    fun recordOfTheDay(picks: List<Pick>, day: LocalDate = today()): Pick? = recordsOfTheDay(picks, day).firstOrNull()

    /**
     * The day's record and the ones to fall back on, in turn: a turn a day through the month's most named (every one
     * more than one critic named, and twenty-one at the least, widened from seven 2026-12-10, "always feels stale": with one far ahead it stayed two weeks, 2026-10-30:
     * "it feels stale"), then the rest by how many named them, the newest first. The apps show the first
     * that YouTube Music has (a record's often reviewed before it's on streaming, or sold only on Bandcamp: Josh
     * Johnson's Animative, 2026-10-29).
     */
    fun recordsOfTheDay(picks: List<Pick>, day: LocalDate = today()): List<Pick> {
        val since = nowMs() - 28L * 86_400_000
        val records = picks.filter { it.record && it.at >= since }.ifEmpty { picks.filter { it.record } }
        if (records.isEmpty()) return emptyList()
        val named = records.groupBy { key(it) }.values.sortedWith(compareByDescending<List<Pick>> { it.size }.thenByDescending { g -> g.maxOf { it.at } })
        val best = named.take(maxOf(21, named.count { it.size > 1 }))
        val turn = (day.toEpochDays().toLong() % best.size).toInt()
        // the first who picked each, with what was said (the line said, where any did)
        return (best.drop(turn) + best.take(turn) + named.drop(best.size)).map { g -> g.firstOrNull { it.said.isNotBlank() } ?: g.first() }
    }

    /** Whether picks read at `at` want reading again: half a day old, or read before today. */
    fun stale(at: Long): Boolean = nowMs() - at > 12 * 3_600_000L || localDay(at) != today()

    /** Who else named the same record ("pitchfork, nme"). */
    fun namedBy(p: Pick, picks: List<Pick>): List<String> = picks.filter { key(it) == key(p) }.map { it.from }.distinct()

    /**
     * What critics said of a record, for its page (2026-11-09: "reviews from critics?"): each publication that picked it,
     * its first sentence, newest first. Matched loosely: the name without what's in brackets ("(Deluxe)"), letters and
     * digits only; the first of several artists ("A, B").
     */
    fun saidOf(picks: List<Pick>, title: String, artist: String): List<Pick> {
        fun plainName(s: String) = folded(s).replace(Regex("\\s*[(\\[].*?[)\\]]"), "").filter { it.isLetterOrDigit() }
        val t = plainName(title)
        val a = plainName(artist.substringBefore(", "))
        if (t.isEmpty() || a.isEmpty()) return emptyList()
        return picks.filter { p ->
            p.record && p.said.isNotBlank() && plainName(p.title) == t && plainName(p.artist.substringBefore(", ")).let { it == a || it.startsWith(a) || a.startsWith(it) }
        }.sortedByDescending { it.at }.distinctBy { it.from.lowercase() }
            .map { it.copy(said = quoted(it)) }.filter { it.said.length >= 30 }
    }

    /**
     * A pick's sentence as a quote: without the heading some feeds run into it ("Harmless by Carmen QuillThe bass...",
     * "Artist — Record (Label)the record..."), Dusted's above all.
     */
    private fun quoted(p: Pick): String {
        var s = p.said.trim()
        // "Record by Artist" run into the text
        val by = (p.title + " by " + p.artist)
        if (s.lowercase().startsWith(by.lowercase())) s = s.drop(by.length)
        // Dusted's heading, "Artist — Record (Label)", run into the text: by its shape, not the names (a name can be spelled
        // apart, and a sentence can rightly begin with the artist: "Josh Johnson plays the saxophone like an orchestra")
        else Regex("^[^—–]{1,100}\\s[—–]\\s[^(]{1,160}\\([^)]{1,80}\\)").find(s)?.let { s = s.drop(it.value.length) }
        // the Quietus's, run on at the end: "...a thrilling call to action Devagar Que A Vida É Curta by Ana Lua Caiano"
        // (its name in another script in brackets between, sometimes: "Ma Waraa Al-Shaabi (ما وراء الشعبي) by Rizan Said")
        val tail = Regex(Regex.escape(p.title) + "(\\s*\\([^)]*\\))?\\s+by\\s", RegexOption.IGNORE_CASE).find(s)?.range?.first ?: -1
        if (tail > 20) s = s.substring(0, tail).trimEnd(' ', ',', ':', '—', '–', '-')
        // or cut for length before its "by": the record's name left trailing at the end, with the dots
        else Regex("\\s" + Regex.escape(p.title) + "(\\s*\\([^)]*\\))?…?$", RegexOption.IGNORE_CASE).find(s)?.takeIf { it.range.first > 20 }
            ?.let { s = s.substring(0, it.range.first).trimEnd(' ', ',', ':', '—', '–', '-') }
        return s.trim()
    }

    fun key(p: Pick) = (p.artist + "/" + p.title).lowercase().filter { it.isLetterOrDigit() || it == '/' }

    // ---- on the air now ----

    /** What the stations ink keeps are playing this minute (each a few seconds' ask, in turn; a quiet one passed over). */
    fun onAir(): List<Aired> = listOf(
        Triple("skexp", "kexp", ::kexp), Triple("skcrw-e24", "kcrw eclectic24", ::kcrw), Triple("sthe-current", "the current", ::current),
        Triple("swxpn", "wxpn", ::xpn), Triple("sfip", "fip", ::fip), Triple("swfuv", "wfuv", ::wfuv),
        // music nearly always (2026-11-10: a minute of DJs talking and a feed down left two on the shelf)
        Triple("sradio-paradise", "radio paradise", ::paradise),
    ).mapNotNull { (key, name, f) -> runCatching { f() }.getOrNull()?.let { (t, a, art) -> Aired(key, name, t.trim(), a.trim(), art) } }
        // a show, not a song ("|Echoes|", "[station id]")
        .filter { it.title.isNotBlank() && it.artist.isNotBlank() && !it.artist.startsWith("|") && !it.artist.startsWith("[") }

    private fun recent(at: Long) = nowMs() - at < 12 * 60_000L

    private fun kexp(): Triple<String, String, String?>? = JSONObject(get("https://api.kexp.org/v2/plays/?limit=1")).getJSONArray("results").optJSONObject(0)
        ?.takeIf { it.optString("play_type") == "trackplay" && recent(iso8601(it.getString("airdate")) ?: 0L) }
        ?.let { Triple(it.optString("song"), it.optString("artist"), it.optString("image_uri").ifEmpty { it.optString("thumbnail_uri") }.ifEmpty { null }) }

    private fun kcrw(): Triple<String, String, String?>? = JSONArray(get("https://tracklist-api.kcrw.com/Music/all/1")).optJSONObject(0)
        ?.takeIf { recent(iso8601(it.getString("datetime")) ?: 0L) }
        ?.let { Triple(it.optString("title"), it.optString("artist"), it.optString("albumImageLarge").replace("100x100bb", "600x600bb").ifEmpty { null }) }

    /**
     * The Current's latest play, from its own playlist page (2026-11-10: its old feed, nowplaying.publicradio.org, no
     * longer answers): the page carries its plays as escaped JSON, the latest first, each its time, title, artist, art.
     */
    fun current(): Triple<String, String, String?>? {
        val page = get("https://www.thecurrent.org/playlist/the-current").replace("\\\"", "\"")
        val at = page.indexOf("\"plays\":[{").takeIf { it >= 0 } ?: return null
        val play = page.substring(at, minOf(page.length, at + 2_000)).substringBefore("}},{")
        fun field(k: String) = Regex("\"$k\":\"([^\"]*)\"").find(play)?.groupValues?.get(1)
        if (!recent(iso8601(field("played_at") ?: return null) ?: 0L)) return null
        return Triple(field("title") ?: return null, field("artist") ?: return null, field("art_url"))
    }

    private fun xpn(): Triple<String, String, String?>? {
        return JSONArray(get("https://origin.xpn.org/utils/playlist/json/${todayIn("America/New_York")}.json")).optJSONObject(0)
            ?.takeIf { o -> Regex("""(\d{4})-(\d{2})-(\d{2}) (\d{2}):(\d{2}):(\d{2})""").find(o.getString("timeslice"))?.groupValues?.map { it.toIntOrNull() ?: 0 }
                ?.let { g -> recent(zoned("America/New_York", g[1], g[2], g[3], g[4], g[5], g[6])) } == true }
            ?.let { Triple(it.optString("song"), it.optString("artist"), it.optString("image").ifEmpty { null }) }
    }

    private fun fip(): Triple<String, String, String?>? {
        val now = nowMs() / 1000
        val steps = JSONObject(get("https://api.radiofrance.fr/livemeta/pull/7")).getJSONObject("steps")
        return steps.keys().asSequence().map { steps.getJSONObject(it) }
            .firstOrNull { it.optString("embedType") == "song" && it.optLong("start") <= now + 30 && now < it.optLong("end") }
            ?.let { st ->
                val by = st.optJSONArray("highlightedArtists")?.let { a -> (0 until a.length()).joinToString(", ") { a.getString(it) } }
                Triple(st.optString("title"), by?.ifEmpty { null } ?: st.optString("authors"), st.optString("visual").ifEmpty { null })
            }
    }

    /** Radio Paradise's main mix: what's on now, its cover large (it says only what's playing, so always recent). */
    private fun paradise(): Triple<String, String, String?>? = JSONObject(get("https://api.radioparadise.com/api/now_playing?chan=0"))
        .let { Triple(it.optString("title"), it.optString("artist"), it.optString("cover").ifEmpty { null }) }

    private fun wfuv(): Triple<String, String, String?>? {
        return JSONObject(get("https://wfuv.org/sites/default/files/player/playlist/now_playing.json")).optJSONObject("live")
            ?.takeIf { o -> o.optString("event_type") == "MUSIC" && Regex("""(\d{2})(\d{2})(\d{4})-(\d{2})(\d{2})(\d{2})""").find(o.getString("timestamp"))?.groupValues?.map { it.toIntOrNull() ?: 0 }
                ?.let { g -> recent(zoned("America/New_York", g[3], g[1], g[2], g[4], g[5], g[6])) } == true }
            ?.let { Triple(it.optString("title"), it.optString("artist"), null) }
    }

    // ---- covers ----

    /**
     * A record's or song's cover, from the catalogs in turn: iTunes, then Deezer (2026-10-29: covers missing
     * on the new shelves; iTunes knows little that's small or brand new, and turns a crowd of asks away).
     */
    fun cover(title: String, artist: String, record: Boolean): String? = runCatching { coverOrThrow(title, artist, record) }.getOrNull()

    /**
     * The names a record or song is looked for by, in turn (2026-11-08, Bronson: "if albums have parentheses or odd
     * characters it breaks them. Make sure an album always has art"): as it's written; without what's in brackets
     * and who's featured, by its first artist alone ("Be Still (The Beach Boys)", "Drukqs (25th Anniversary
     * Edition)"); a self-titled record by the artist's name ("S/T"); its Latin words alone ("Yutori ゆとり(Medusa)").
     */
    private fun namesOf(title: String, artist: String): List<Pair<String, String>> {
        val who = artist.substringBefore(",").substringBefore(" & ").replace(Regex("\\s+(feat\\.?|ft\\.?|with)\\s.*$", RegexOption.IGNORE_CASE), "").trim()
        val plain = title.replace(Regex("\\s*[(\\[][^)\\]]*[)\\]]"), "").replace(Regex("\\s+(feat\\.?|ft\\.?|with)\\s.*$", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+-\\s+.*(edition|remaster|deluxe|version|anniversary).*$", RegexOption.IGNORE_CASE), "").trim()
        val self = title.trim().lowercase().replace(".", "") in setOf("s/t", "st", "self-titled", "self titled")
        val latin = plain.map { if (it.code < 0x250 || it == '’') it else ' ' }.joinToString("").replace(Regex("\\s+"), " ").trim()
        // each other artist credited too: a record is often filed under the one whose it is, not the first named
        // (2026-11-10: "Skepta, fakemink - Chiltern Firehouse ." is fakemink's, so none was found under Skepta)
        val others = credited(artist).drop(1)
        return (listOfNotNull(
            if (self) who to who else null,
            title to artist,
            (plain to who).takeIf { plain.isNotEmpty() },
            (latin to who).takeIf { latin.length >= 2 },
        ) + others.map { (plain.ifEmpty { title }) to it }).distinct()
    }

    /** Every artist credited ("Skepta, fakemink", "A & B", "A feat. B", "A x B"), the first first. */
    fun credited(artist: String): List<String> =
        artist.split(Regex("""\s*(?:,|&|\+|\bx\b|\band\b|\bwith\b|\bfeat\.?|\bft\.?|\bvs\.?)\s*""", RegexOption.IGNORE_CASE))
            .map { it.trim() }.filter { it.isNotEmpty() }.distinct()

    /** Whether a catalog's artist is one of those credited (or the credit as a whole). */
    private fun creditMatches(found: String, artist: String, plainName: (String) -> String): Boolean {
        val a = plainName(found).ifEmpty { return false }
        return (credited(artist) + artist.substringBefore(",")).map(plainName).filter { it.isNotEmpty() }.any { w -> a.contains(w) || w.contains(a) }
    }

    /**
     * As [cover], but throws when neither iTunes nor Deezer could be asked (offline, or turned away for asking too
     * much), so a cover not found is told apart from one not looked for (#1, 2026-10-30: INK's covers gray, a refusal
     * kept as "none").
     */
    fun coverOrThrow(title: String, artist: String, record: Boolean): String? {
        var asked = 0; var failed: Throwable? = null; var fails = 0
        for ((t, a) in namesOf(title, artist)) for (ask in listOf(::itunesOrThrow, ::deezerOrThrow)) {
            asked++
            val r = runCatching { ask(t, a, record) }
            r.getOrNull()?.let { return it }
            r.exceptionOrNull()?.let { failed = failed ?: it; fails++ }
        }
        if (asked > 0 && fails == asked) throw failed!!
        return null
    }

    /** Deezer's cover for a record or song (its open search, no key): the same artist and name, at its largest. */
    fun deezer(title: String, artist: String, record: Boolean): String? = runCatching { deezerOrThrow(title, artist, record) }.getOrNull()

    private fun deezerOrThrow(title: String, artist: String, record: Boolean): String? {
        fun plainName(s: String) = folded(s).replace(Regex("\\s*[(\\[].*?[)\\]]"), "").filter { it.isLetterOrDigit() }
            .ifEmpty { folded(s).filter { it.isLetterOrDigit() } }
        val q = urlEncode("artist:\"${artist.substringBefore(",").trim().replace("\"", "")}\" ${if (record) "album" else "track"}:\"${title.replace("\"", "")}\"")
        val o = JSONObject(get("https://api.deezer.com/search/${if (record) "album" else "track"}?q=$q&limit=8"))
        val results = o.optJSONArray("data") ?: return null
        val wt = plainName(title)
        return (0 until results.length()).map { results.getJSONObject(it) }.firstOrNull { r ->
            val t = plainName(r.optString("title"))
            creditMatches(r.optJSONObject("artist")?.optString("name").orEmpty(), artist, ::plainName) && wt.isNotEmpty() && (t.startsWith(wt) || wt.startsWith(t))
        }?.let { r -> (if (record) r else r.optJSONObject("album"))?.optString("cover_xl")?.takeIf { it.isNotEmpty() } }
    }

    /**
     * Whether a YouTube Music playlist is YouTube's own (shown in the dither, its lettering made ink's): its mixes
     * ("RD..."), its charts ("PL4fGSI1pDJn..."), its editors' lists, anything it signs as YouTube Music or a chart, and its
     * auto playlists, liked music ("LM", a thumbs up on a gradient) and episodes for later ("SE"): no YouTube Music
     * branding anywhere in ink, ever (2026-11-09: liked music's thumbs up showed on the computer's for-you shelf).
     */
    fun tubeBranded(url: String, by: String): Boolean =
        Regex("[?&]list=(RD|PL4fGSI1pDJn)").containsMatchIn(url) ||
            Regex("[?&]list=(LM|SE)(&|$)").containsMatchIn(url) || Regex("(^|/)VL(LM|SE)$").containsMatchIn(url) ||
            by.trim().lowercase() in setOf("youtube music", "youtube", "chart", "charts", "auto playlist")

    /** A record's (or song's) cover from Apple's iTunes search (no key), artist and name matched, at its largest. */
    fun itunes(title: String, artist: String, record: Boolean): String? = runCatching { itunesOrThrow(title, artist, record) }.getOrNull()

    private fun itunesOrThrow(title: String, artist: String, record: Boolean): String? {
        fun plainName(s: String) = folded(s).replace(Regex("\\s*[(\\[].*?[)\\]]"), "").filter { it.isLetterOrDigit() }
            .ifEmpty { folded(s).filter { it.isLetterOrDigit() } }
        val term = urlEncode("$artist $title")
        val o = JSONObject(get("https://itunes.apple.com/search?term=$term&entity=${if (record) "album" else "song"}&limit=8"))
        val results = o.optJSONArray("results") ?: return null
        return (0 until results.length()).map { results.getJSONObject(it) }.firstOrNull { r ->
            val t = plainName(r.optString(if (record) "collectionName" else "trackName")); val wt = plainName(title)
            creditMatches(r.optString("artistName"), artist, ::plainName) && wt.isNotEmpty() && (t.startsWith(wt) || wt.startsWith(t))
        }?.optString("artworkUrl100")?.takeIf { it.isNotEmpty() }?.replace(Regex("/\\d+x\\d+[a-z-]*\\.(jpg|png)$"), "/1200x1200bb.$1")
    }

    // ---- text ----

    /** Lower case, accents off ("Lila Iké" is "lila ike": a station writes it one way, iTunes the other). */
    fun folded(s: String): String = fold(s)

    private fun cdata(s: String) = s.replace("<![CDATA[", "").replace("]]>", "")

    /** Tags gone, entities read, spaces made one. */
    private fun plain(s: String): String = s.replace(Regex("<[^>]+>"), "")
        .replace("&amp;", "&").replace("&#8217;", "’").replace("&#8216;", "‘").replace("&#8220;", "“").replace("&#8221;", "”")
        .replace("&#8211;", "–").replace("&#8212;", "—").replace("&#038;", "&").replace("&quot;", "\"").replace("&#039;", "'").replace("&#39;", "'")
        .replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ").replace(Regex("&#(\\d+);")) { it.groupValues[1].toInt().toChar().toString() }
        // the named ones (Dusted's "&mdash;")
        .replace(Regex("&([a-z]+);")) { NAMED[it.groupValues[1]] ?: it.value }
        // a feed that escaped its tags ("&lt;i&gt;"), read: the tags it then shows, gone too
        .replace(Regex("<[^>]+>"), "")
        .replace(Regex("\\s+"), " ").trim()

    private val NAMED = mapOf("mdash" to "—", "ndash" to "–", "rsquo" to "’", "lsquo" to "‘", "rdquo" to "”", "ldquo" to "“", "hellip" to "…",
        "eacute" to "é", "egrave" to "è", "aacute" to "á", "iacute" to "í", "oacute" to "ó", "uacute" to "ú", "ntilde" to "ñ", "ouml" to "ö",
        "uuml" to "ü", "auml" to "ä", "ccedil" to "ç", "apos" to "'", "amp" to "&")

    /** A blurb's first sentence (what's said, short). */
    private fun sentence(s: String): String {
        val t = s.removeSuffix("…").trim()
        // a sentence's end, not an initial or an abbreviation's dot: "teams with producer A. G. Cook", "A.G. Cook",
        // "the U.S. tour", "Mr. Lloyd" (2026-11-09: Pitchfork's DIIV quote ended at "producer A.")
        val end = Regex("[.!?](\\s|$)").findAll(t).map { it.range.first }.firstOrNull { i ->
            val word = t.substring(0, i).substringAfterLast(' ').trimStart('(', '"', '“', '‘')
            val initial = word.length == 1 && word[0].isUpperCase()
            val dotted = '.' in word
            !initial && !dotted && word.lowercase() !in setOf("mr", "mrs", "ms", "dr", "st", "vs", "jr", "sr", "feat", "ft", "vol", "no", "pt", "vs")
        }
        val one = if (end != null && end > 20) t.substring(0, end + 1) else t
        // too long for a quote: to the last whole word, said to go on (it was cut at 220 letters, a word in half)
        return if (one.length <= 220) one else one.take(220).substringBeforeLast(' ').trimEnd(',', ';', ':', '—', '–', '-', ' ') + "…"
    }

    /** A quote kept before the sentences were found well: one ending on an initial ("…producer A."), read again. */
    fun cutShort(said: String): Boolean = Regex("(^|\\s)[A-Z]\\.$").containsMatchIn(said.trim())

    /** A page's text, its redirects followed (Stereogum answers 308, which Java's connection leaves be). */
    fun get(url: String): String {
        val r = http(url, headers = mapOf("User-Agent" to "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) $AGENT"), connectMs = 8_000, readMs = 15_000, follow = 4)
        if (r.code in 300..399) error("too many redirects: $url")
        if (r.code >= 400) throw IOException("${r.code} $url")
        return r.text
    }
}
