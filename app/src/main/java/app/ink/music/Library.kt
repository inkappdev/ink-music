package app.ink.music

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** A song on the phone, as Android's media index knows it. */
data class Song(
    val id: Long,
    val uri: Uri,
    val title: String,
    val artist: String,        // as said: "air, beth hirsch"
    val album: String,
    val albumId: Long,
    val albumArtist: String,   // whose record it is: the album artist, else the first artist
    val duration: Long,        // ms; 0 when the index couldn't read it (some FLACs): the player says once it plays
    val disc: Int,
    val track: Int,
    val year: Int,
)

/** A record: its songs in disc and track order. */
data class Album(val id: Long, val title: String, val artist: String, val year: Int, val songs: List<Song>) {
    val length get() = songs.sumOf { it.duration }
}

/**
 * Every song Android's media index has (the phone's own music, not ringtones or recordings),
 * read once and again whenever the index changes. Records are grouped by the index's album id;
 * the record's artist is its album artist, so a compilation stays one record.
 */
object Library {
    private val _songs = MutableStateFlow<List<Song>>(emptyList())
    val songs: StateFlow<List<Song>> = _songs
    private val _albums = MutableStateFlow<List<Album>>(emptyList())
    val albums: StateFlow<List<Album>> = _albums
    /** Read at least once (an empty library is then really empty). */
    val read = MutableStateFlow(false)
    private var byId: Map<Long, Song> = emptyMap()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var started = false
    private var again: Job? = null

    fun allowed(ctx: Context) =
        ctx.checkSelfPermission(Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun song(id: Long): Song? = byId[id]

    fun start(ctx: Context) {
        if (started || !allowed(ctx)) return
        started = true
        val app = ctx.applicationContext
        scope.launch { read(app) }
        // a file added or tagged anew: read again, once the index has settled (it changes in bursts)
        app.contentResolver.registerContentObserver(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, true,
            object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(self: Boolean) {
                    again?.cancel()
                    again = scope.launch { delay(1_500); read(app) }
                }
            })
    }

    private fun read(ctx: Context) {
        val cols = arrayOf(
            MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.ALBUM_ID, MediaStore.Audio.Media.ALBUM_ARTIST,
            MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.TRACK, MediaStore.Audio.Media.YEAR,
            MediaStore.Audio.Media.DISC_NUMBER,
        )
        val out = ArrayList<Song>()
        try {
            ctx.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, cols, "${MediaStore.Audio.Media.IS_MUSIC} != 0", null, null,
            )?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    val artist = said(c.getString(2))
                    // the index packs the disc into the track (1009: disc 1, track 9), or keeps it apart
                    val packed = c.getInt(7)
                    val disc = c.getString(9)?.substringBefore('/')?.trim()?.toIntOrNull() ?: (packed / 1000)
                    out += Song(
                        id = id,
                        uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id),
                        title = c.getString(1)?.trim().orEmpty().ifEmpty { "untitled" },
                        artist = artist,
                        album = c.getString(3)?.trim().orEmpty(),
                        albumId = c.getLong(4),
                        albumArtist = c.getString(5)?.trim()?.takeIf { it.isNotEmpty() && it != "<unknown>" }?.let(::said)
                            ?: artist.substringBefore(", "),
                        duration = c.getLong(6).coerceAtLeast(0),
                        disc = disc.coerceAtLeast(1),
                        track = packed % 1000,
                        year = c.getInt(8),
                    )
                }
            }
        } catch (e: Exception) { return }   // the index unreadable this once: what's shown stays
        val albums = out.groupBy { it.albumId }.map { (id, songs) ->
            val first = songs.first()
            Album(
                id, first.album.ifEmpty { first.title }, songs.groupingBy { it.albumArtist }.eachCount().maxBy { it.value }.key,
                songs.maxOf { it.year }, songs.sortedWith(compareBy({ it.disc }, { it.track }, { it.title.lowercase() })),
            )
        }.sortedWith(compareBy({ sortName(it.artist) }, { it.year }, { it.title.lowercase() }))
        byId = out.associateBy { it.id }
        _songs.value = out.sortedBy { sortName(it.title) }
        _albums.value = albums
        read.value = true
    }

    /** "Air; Beth Hirsch" as said: "Air, Beth Hirsch". "<unknown>" is no one. */
    private fun said(s: String?) = s?.trim()?.takeIf { it.isNotEmpty() && it != "<unknown>" }
        ?.split(';').orEmpty().map { it.trim() }.filter { it.isNotEmpty() }.joinToString(", ").ifEmpty { "unknown" }

    /** Filed as a shop files it: "The" and "A" set aside, case ignored. */
    fun sortName(s: String) = s.lowercase().removePrefix("the ").removePrefix("a ").trim()
}
