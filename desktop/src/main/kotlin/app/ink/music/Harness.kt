package app.ink.music

import java.io.File

/**
 * The screenshot harness's ear (tools/shots): with -Dink.cmd=<file> set, the lines appended to that file are carried out one
 * by one (go listen, open settings, tube 3...) and the number of the last one done is written to <file>.ack, so a script
 * running the app on a virtual display can visit every page, then take its picture. Inert without the property.
 */
object Harness {
    fun start() {
        val file = System.getProperty("ink.cmd")?.let(::File) ?: return
        val ack = File(file.path + ".ack")
        Thread({
            var done = 0
            while (true) {
                val lines = runCatching { file.readLines() }.getOrDefault(emptyList())
                while (done < lines.size) {
                    val line = lines[done].trim()
                    javax.swing.SwingUtilities.invokeLater { runCatching { run(line) }.onFailure { Log.d("harness: $line: $it") } }
                    done++
                    Thread.sleep(150)
                    runCatching { ack.writeText(done.toString()) }
                }
                Thread.sleep(200)
            }
        }, "ink-harness").apply { isDaemon = true }.start()
    }

    /** `scroll N`: the page's list taken to its Nth item (0 leaves it). */
    val scroll = androidx.compose.runtime.mutableStateOf(0)

    private fun run(line: String) {
        val w = line.split(" ", limit = 2)
        val arg = w.getOrNull(1).orEmpty()
        val n = arg.toIntOrNull() ?: 0
        when (w[0]) {
            "go" -> { scroll.value = 0; Nav.go(arg) }
            "back" -> Nav.back()
            "quit" -> quit()
            "close" -> Nav.close()
            "open" -> Nav.open(when (arg) {
                "shelves" -> Page.Shelves; "settings" -> Page.Settings; "year" -> Page.Year; "find" -> Page.Find; "charts" -> Page.ChartsAll
                "new" -> Page.NewReleases; "moods" -> Page.AllMoods; "queue" -> Page.Queue; "playon" -> Page.PlayOn
                else -> Page.Playing
            })
            "list" -> Nav.open(Page.List(if (arg == "loved") LOVED else arg, arg))
            "tube" -> TubeAccount.playlists.value.getOrNull(n)?.let { Nav.open(Page.Tube(it)) }
            "record" -> Library.albums.value.getOrNull(n)?.let { Nav.open(Page.Record(it.id, it.songs.first())) }
            "artist" -> Library.albums.value.getOrNull(n)?.let { Nav.open(Page.Artist(it.artist)) }
            "play" -> Player.play(Library.songs.value, n)
            "pause" -> Player.toggle()
            "mapzoom" -> arg.split(" ").let { World.start.value = Triple(it[0].toFloat(), it[1].toDouble(), it[2].toDouble()) }
            // a folder of the lists whose names hold this word, opened (the sidebar's nesting, for a screenshot)
            "folder" -> { val k = HereLists.all.value.filter { it.name.contains(arg, true) }.map { "here:" + it.id } + Server.playlists.value.filter { it.name.contains(arg, true) }.map { "srv:" + it.id } + TubeAccount.playlists.value.filter { it.title.contains(arg, true) }.map { "yt:" + it.url }
                k.forEach { RailFolders.put(it, arg) } }
            "festival" -> Nav.open(Page.Festival(arg))
            "find" -> { Finding.query = arg; Nav.open(Page.Find) }
            "scroll" -> scroll.value = n
            "panel" -> SidePanel.which.value = arg.ifEmpty { null }
            // the panel the player opens on (record, lyrics, notes), said before "open playing"
            "sleeve" -> PlayerPanel.want = arg
            "fold" -> RailFold.set(true)
            // the part of settings it opens on (the look, sound...), said before "open settings"
            "part" -> Settings.last = arg
            // the first of Spotify's playlists on listen whose name holds this word, opened
            "spotify" -> SpotifyHome.sections.value.flatMap { it.items }.firstOrNull { it.kind == SpotifyHome.Kind.PLAYLIST && it.name.contains(arg, true) }?.let { Nav.open(Page.SpotifyList(it)) }
            "speakers" -> PlayerPanel.speakers = true
            // the white look, for a screenshot (not kept: the run's copy of the data is thrown away)
            "paper" -> Ink.paper = true
            // the original look, for a screenshot (not kept either)
            "square" -> { Ink.square = true; DotMatrix.on.value = false; DotMatrix.apply() }
            // the soft look, for a screenshot (not kept either)
            "soft" -> { Ink.square = false; DotMatrix.on.value = true; DotMatrix.apply() }
        }
    }
}
