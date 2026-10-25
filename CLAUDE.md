# ink music

A free, open-source (GPL-3.0) music player in ink's look, package `app.ink.music`. Its job is to be
the best-looking free player on Android and bring people to **ink** (the paid launcher,
`~/src/ink`, private): no paywall here, ever; a quiet "made by ink" is the funnel, never a nag.
Sources: the phone's files (now), Navidrome / Subsonic (next), YouTube Music (`full` flavor only,
adapted from Metrolist, GPL-3.0, credited; never in the `play` build, which alone may go near the
Play Console). Spotify can't be a source (its terms; its API is closed to small apps).

## The look

ink's rules, all of them (`~/src/ink/CLAUDE.md`, "The look"): black, `Ink.ink`, 12% hairlines,
no gradients, shadows, rounded corners or icons where a word works; album art the only colour,
its accent on the progress line; the line touches the cover (along its top edge, the times over
it); two fonts, Archivo Black (`headline()`, UPPERCASE) and Silkscreen (`pixel()`, lowercase);
selection is brightness (ink, 55%, 17%); every press felt (`felt`); one curve, ease-out-expo,
enter 220-280 ms, exit 140-150; a track change is the iPod push; clear of every cutout.
`Theme.kt` and `Pieces.kt` (the marquee, `Word`, `NameCover`) are copies of ink's: change
them in both, or neither.

## Code

Kotlin, Compose (foundation only), AGP 9, Media3 1.11.1. JDK 21 (`JAVA_HOME=~/.local/share/jdk-21`).
- `PlayerService.kt`: ExoPlayer behind a MediaSession in its own process (`:player`), so the
  screens can be rebuilt without a skip. Items cross over without their uri (Media3's rule): it
  rides in `requestMetadata.mediaUri`, put back in `onAddMediaItems`.
- `Playback.kt`: the screens' MediaController, held while a screen is up; `Now` is what plays.
- `Library.kt`: MediaStore's music (IS_MUSIC), records by album id with their album artist,
  "a; b" artists said "a, b", disc packed in TRACK (1009) or DISC_NUMBER; read again on change.
  Some FLACs have no duration in the index: 0, and the player says once it plays.
- `Covers.kt`: the file's own picture (`loadThumbnail`), off the main thread, accent by Palette.
- `Main.kt`: the library (records as covers, songs as words), a record's page, the mini player.
- `PlayerPage.kt`: the player whole-screen, the artist's marquee along the foot.

Test music: `/sdcard/Music` on the S26 holds 56 songs from Bronson's Navidrome library (the
Umbrel, `/External/ZIMA_8TB/Media/music`, over `ssh umbrel@umbrel.local`); after an adb push,
`adb shell content call --uri content://media --method scan_volume --arg external_primary`.
