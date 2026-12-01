package app.ink.music

/** The play build has no YouTube Music: nothing found, nothing played. */
object YouTubeMusic {
    const val available = false
    val loudness = java.util.concurrent.ConcurrentHashMap<String, Float>()
    fun attach(c: android.content.Context) {}
    fun known(id: String): Song? = null
    fun remember(s: Song) {}
    suspend fun search(q: String, all: Boolean = false) = TubeFound()
    suspend fun videos(q: String): List<Song> = emptyList()
    suspend fun album(a: TubeAlbum): List<Song> = emptyList()
    fun lyrics(id: String, title: String, artist: String): List<Line>? = emptyList()
    fun stream(id: String, forSpeaker: Boolean, small: Boolean = false): Pair<String, String>? = null
    fun kbps(id: String, small: Boolean): Int = 0
    fun refused(id: String) {}
    fun warmUp(c: android.content.Context) {}
    fun related(id: String): List<Song> = emptyList()
    fun find(title: String, artist: String, ms: Long = 0): Song? = null
    fun moods(): List<TubeMood> = emptyList()
    fun mood(params: String): List<Pair<String, List<TubeList>>> = emptyList()
    fun moodStation(params: String): List<Song> = emptyList()
    suspend fun findRecord(title: String, artist: String): TubeAlbum? = null
    fun chartLists(country: String): List<Pair<String, String>> = emptyList()
    fun newReleases(): List<TubeAlbum> = emptyList()
    suspend fun editorsNew(near: (String) -> Double): Pair<List<String>, List<TubeAlbum>> = emptyList<String>() to emptyList()
    fun byId(vid: String): Song? = null
    fun artist(name: String): TubeArtist? = null
    fun hit(name: String): Song? = null
    fun records(name: String): List<TubeAlbum> = emptyList()
}
