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
selection is brightness (ink, 55%, 17%; small words are read: Silkscreen 12 sp at the least, via `pixel()`, and
a hint, label, count or duration at 55%, 17% only for what's off or not chosen); what goes behind a bar softens (`softEdge` in `Frost.kt`, Bronson's call 2026-10-25: the bars stay
black; a 16 dp strip beside each, the content in it going from sharp to 4 dp out of focus where it meets the
bar, through Haze 2.0.1; no tint, never a fade to black or a frosted panel, both tried and turned down); every press felt (`felt`); one curve, ease-out-expo,
enter 220-280 ms, exit 140-150; a track change is the iPod push; clear of every cutout.
`Theme.kt` and `Pieces.kt` (the marquee, `Word`, `NameCover`) are copies of ink's: change
them in both, or neither.

## Code

Kotlin, Compose (foundation only), AGP 9, Media3 1.11.1. JDK 21 (`JAVA_HOME=~/.local/share/jdk-21`).
- `PlayerService.kt`: ExoPlayer behind a MediaLibrarySession in its own process (`:player`), so the
  screens can be rebuilt without a skip (and Android Auto can browse it, `Auto.kt`). Items cross over without their uri (Media3's rule): it
  rides in `requestMetadata.mediaUri`, put back in `onAddMediaItems`.
- `Playback.kt`: the screens' MediaController, held while a screen is up; `Now` is what plays.
- `Library.kt`: MediaStore's music (IS_MUSIC), records by album id with their album artist,
  "a; b" artists said "a, b", disc packed in TRACK (1009) or DISC_NUMBER; read again on change.
  Some FLACs have no duration in the index: 0, and the player says once it plays.
- `Covers.kt`: the file's own picture (`loadThumbnail`), off the main thread, accent by Palette.
- `Main.kt`: the library (albums as covers, artists and songs as words, "find" at the tab row's
  end), the pages over it (`Pages`: a record, an artist, find; pushed in from the right, back to
  the right; the library stays built under them), the mini player (the line on its cover's top; the cover 72 dp, the title 20 sp, the same block as the player's with lyrics up: smaller, Bronson 2026-10-25).
  A song held: play next, add to queue, its record, its artist. The library's order (settings, "order", Bronson's
  ask 2026-10-25): a to z, or shuffled (`Order`): records, artists and songs anew each time the app is opened (a cold
  start, or back after 10 minutes away), still till then (each item placed by a hash of its id and the run's seed). An artist's songs: the ones they
  sing and the ones on their records (a label filed as album artist sings none).
- `PlayerPage.kt`: the player whole-screen over the cover in its look (`Look.kt`, ink's desk
  clock looks, plus "plain"; the word in the top row cycles them), the clickwheel on the cover
  (ink's), synced lyrics from lrclib (`Lyrics.kt`, ink's) taking the cover's place with the cover
  small under the line, sized by the room both ways; the artist's marquee along the foot.
  Dither's dots make the small pixel words hard to read (as on ink's desk clock).
  Under the controls a second, smaller row (`Modes`): shuffle and repeat (lit is on; repeat steps off, all,
  one; both kept by the service, prefs `queue`), up next (the queue), and sleep (15m, 30m, 1h, the song's end,
  off; while set its minutes left). Sleep is the service's (a custom session command `SLEEP`, its end told
  back through the session's extras), so it holds with the app closed: the music eases out over 6 s, pauses,
  and its volume is put back. The artist and record names under the title open their pages.
- `Loved.kt`: love, as the desktop bar's heart (`waybar/heart/make-hearts.py`: 7 x 6 pixels): 17% off;
  loving, red (#e8302a) with a soft red glow for 2 s, then ink (red the one colour that isn't the art,
  only that moment). Beside the player's title; "love" in a held song's options; a "loved" tab once any.
  A server song's love is its star on Navidrome (`star` / `unstar`; stars made elsewhere come in with a
  sync); a file's is kept on the phone (prefs `loved`).
- Playlists (`Server.playlists`, `PlaylistPage`): the server's, read after each sync; a "lists" tab (always: loved, then
  your year, then the playlists; "loved" was a tab of its own till 2026-10-25, when the row couldn't hold five) ("playlists" didn't fit the row with "find" and the cog; the tabs slide sideways, softening toward
  "find", if they ever don't fit) ("new >" at its top), a page each in its own order (no keys: a song can be in one twice). Made and
  changed on Navidrome (`createPlaylist`, `updatePlaylist`, `deletePlaylist`), so they show everywhere: a held
  song's "add to playlist" (a song the server has; a phone song goes in as its server twin) opens `AddToPage`
  ("new >" or one of yours); in your own playlist a held song's "remove" (by place), and "delete" asks once more.
  Someone else's (owner not you) can be played, not changed. A playlist song the phone has plays from the phone.
- "play on" (the player's top row; "on dining room speaker" lit while casting) opens `PlayOnPage`, ink's own picker:
  this phone (the Bluetooth / wired device it plays through, by name), then every speaker, TV and group on the wifi
  (`Casting`: mDNS `_googlecast._tcp`, a group on a port other than 8009), the one playing lit; "bluetooth" opens
  Android's switcher (apps may not choose the route). `Casting.kt` speaks Cast by hand (ink's Cast.kt: no Play
  services, so the open build stays clean): LAUNCH Google's Default Media Receiver (CC1AD845), QUEUE_LOAD the queue
  from the song playing on (100 at most, each item's `customData.id` our song id), so the speaker moves through it on
  its own with the phone asleep; PLAY / PAUSE / SEEK / QUEUE_UPDATE jump from the player; `Playback` shows and steers
  the speaker while it plays (`showCast`, `casting`), and a new list played while one is chosen goes to it. Server
  songs reach the speaker as Navidrome mp3 at 320 (a Nest can't play every hi-res FLAC); the phone's own files from
  `Serve.kt` (a tiny HTTP server on the wifi under a random path a run, ranges answered, covers too). "this phone"
  brings it back at the same song and second and stops the receiver (only ours). Another app taking the speaker over
  ends it. Hi-res (2026-10-25): server songs carry bit depth, rate and format (OpenSubsonic: `bitDepth`,
  `samplingRate`, `suffix`; hi-res is past 16 bits or 48 kHz). A speaker gets the original (`format=raw`) unless
  it refused one; a song it can't play (IDLE / ERROR) turns the rest to mp3 320 from that song, and a hi-res one
  refused marks the speaker (prefs `cast` `refused`); a hi-res original playing marks it `proven`. "hi-res" under a
  speaker in the picker only for a model whose maker says so (the Chromecast Audio, 24/96) or one proven; the
  player says what reaches it ("flac 24/96 on dining room speaker", "mp3 320").
  DLNA receivers too (`Dlna.kt`, 2026-10-25): SSDP for MediaRenderers, each description's friendlyName, maker,
  model and AVTransport control; SOAP SetAVTransportURI (with DIDL-Lite: title, artist, album, cover) + Play,
  SetNextAVTransportURI for the one after, Pause / Seek / Stop, GetTransportInfo + GetPositionInfo every second on
  a thread of its own (commands on another, never waiting behind it). It holds only the song and the next, so ink
  music hands it each next one; stopped at a song's end without taking it, the next is started. Originals only where
  the maker says (HEOS: Denon, Marantz, lossless to 24/192), else mp3 320. A TV answering both ways is listed once,
  by Cast. Bronson's Denon AVR-S970H (192.168.1.192, HEOS; no Cast; also AirPlay 2 and Spotify Connect) shows as
  "a receiver  hi-res"; played on it by Bronson, 2026-10-25: "works great".
  Seen on the S26: the picker found 6 (55" OLED, bedroom TV, dining room and kitchen speakers, google tv,
  Everywhere); a real cast not yet tried (it plays in the house).
- YouTube Music (2026-10-25, the `full` build only): `src/full/.../YouTubeMusic.kt` through NewPipe Extractor
  v0.26.5 (JitPack, GPL-3.0; `fullImplementation`), `src/play/.../YouTubeMusic.kt` a stub of the same shape (the
  play apk has no NewPipe in it: checked in the dex). Find searches it once typing rests 450 ms (`MUSIC_SONGS`,
  `MUSIC_ALBUMS`): "on youtube music" with its records (a page each, `TubeAlbumPage`) and songs. Songs are
  `y<videoId>`, played from `ytm://<videoId>`: the player resolves the stream as each starts (a `ResolvingDataSource`
  in PlayerService; streams kept 4 h; a speaker gets the m4a). PoToken (2026-10-25): `src/full/.../PoToken.kt`, NewPipe's app's provider ported (GPL-3.0, credited; its
  `po_token.html` in `src/full/assets`): a no-network WebView runs YouTube's BotGuard (Create / GenerateIT fetched over
  HTTP), the integrity token signs the visitor data once (streaming pot) then each video id; made again on expiry
  or a failure; RxJava swapped for CompletableFuture, nanojson / okio for org.json / java.util.Base64. Logged as
  `ink-potoken` (minted / none). Dormant for now (tried 2026-10-25): NewPipe v0.26.5 takes streams from YouTube's
  Android, iOS and visionOS clients (`onFetchPage`), the web client only for details, so `getWebClientPoToken` is
  never asked; it starts if a NewPipe update moves streams back to the web client. Phoebe Bridgers played without one. The player process sets `WebView.setDataDirectorySuffix("player")` first thing
  (two processes on one WebView data folder crash). Before it, NewPipe's best effort:
  tested on the S26, Japanese Breakfast's Be Sweet played with lrclib's synced lyrics. No sign-in (your YouTube
  Music library) yet. A YouTube song's heart is kept on the phone, but the loved tab lists only the library's songs.
- `Levelling.kt` (2026-10-25): even volume (ReplayGain), in the player's process, on unless turned off (settings,
  "even volume"; a custom session command `LEVEL`, kept in both processes' prefs). The gain: the file's own tags
  (FLAC / Ogg comments, MP3 TXXX, Opus R128 + 5 dB; an M4A's iTunes `----` atoms read by hand, `Mp4Gain`, as Media3
  drops them), else the server's (OpenSubsonic `replayGain`, carried in the item's extras), else -7 dB (where most
  of a library sits). Album gain when the song beside it in the queue is off the same record, else track gain
  (Navidrome has track gains for nearly all of Bronson's, album gains for few). Down by the player's volume, up by
  a `LoudnessEnhancer` (its limiter); sleep's fade works down from the level. Logged as `ink-level`. Not on a
  speaker (Cast and DLNA play the file as it is).
- `Radio.kt` (2026-10-25): when the queue runs down to its last song (repeat off), ten more like the last, in the
  player's process (`PlayerService.topUp`, once per seed), so it goes on with the app closed. Your server's first
  (`Server.similar`: Navidrome's `getSimilarSongs2`, Last.fm's idea from what you have; a phone song found there by
  title and artist), else YouTube Music's radio for it (its mix, `RDAMVM<id>`, through NewPipe; YouTube's plain
  "related" is video recommendations, so only "- Topic" uploads of it are a fallback). None already queued (by id,
  or title and first artist), at most 3 by one artist a batch. On by default: "radio" on the up-next page (a
  custom session command `RADIO`, told back in the session's extras), and "radio" in a held song's options plays
  it with radio on. Logged as `ink-radio`. Not while casting (the speaker holds its own queue).
- `ShareCard.kt` (2026-10-25): "share" under the player's heart (and beside the artist with lyrics up): the song as
  a 1080 x 1920 poster, drawn by hand on a Canvas (no buttons, nothing but the song): the cover in the player's look
  behind, the times and the line on the cover's top filled to where it is, the title, artist and record, the artist
  big along the foot, "ink music" small at the top (below a story's own bar: the funnel, said once). A PNG in
  `cache/shared`, handed over through a FileProvider (`${applicationId}.shared`) with "title, artist" as text.
- `Auto.kt` (2026-10-25): Android Auto. The session grants `DEFAULT_SESSION_AND_LIBRARY_COMMANDS` (with only the
  session ones the car is refused). The library is read in the player's process too (`Shelf`: the phone's files,
  the server's kept songs with no sync, loves), so the car has it with the app closed. Root: records (a grid of
  covers), artists, lists (only once there's a love or a playlist: an empty folder looks broken). A song is listed
  with where it was found ("r:<record>|<song>", "a:", "p:", "l:loved", "s:<query>"), so tapped it plays that list
  from there (`onSetMediaItems`); search and "play ... on ink music" (a named artist: their songs; a record: it;
  else songs found). Covers through `CoverProvider` (`content://app.ink.music.covers/<song id>`, exported: Auto
  reads it; a JPEG a record kept in the cache, covers only), also every queue item's artwork (notification, lock
  screen). Checked 2026-10-25 with a MediaBrowser in the app (the tree, search, covers, a tap playing the record);
  not yet on a car screen: the Desktop Head Unit (`~/.local/share/android-sdk/extras/google/auto`) needs
  `libcxx libcxxabi` (`sudo dnf install`), and the phone's Android Auto developer mode (tap its version 10 times)
  with "Unknown sources" on, then "Start head unit server", `adb forward tcp:5277 tcp:5277`.
- `History.kt`, `Year.kt` (2026-10-25): your year. The player writes a line a song to `files/heard.jsonl` once it
  played 30 s or more (when, what, its record, how long it actually played; not while casting). "your year" in the
  lists tab: pages swiped up (the minutes, top songs, top artists, top records, and the server's records played
  most ever, Navidrome's `getAlbumList2 frequent`, every app's plays, so it's never empty), "share" a poster of it
  (`ShareCard.shareYear`). Kept on the phone only.
- `Welcome.kt`, `Listen.kt`, `Seeds.kt`, `Stations.kt` (2026-10-25, Bronson: "the onboarding and fresh home page
  really impressive", for people with no files and no server). The first open (`Seeds.welcomed`; a phone that
  already had ink music, files allowed or signed in, isn't welcomed again): INK / MUSIC over a drift of real records
  (the well-loved artists' best-known songs' covers, found six at a time; the play build: the genres drifting as
  huge faint words), BEGIN; "where's your music?" (this phone: asks for the files only if chosen; your server: the
  sign-in in place, `SignIn` shared with settings; YouTube Music and radio, always lit), NEXT; then "pick a few
  artists you love" (faces from YouTube Music's artist search; the library's own most-heard first, then
  `Seeds.offered`; "find >" for anyone; the grid holds still as you pick; picked lit, the rest at 45%) or, in the
  play build, the kinds of radio you like; then notifications are asked. Settings: "your artists" (`Page.Pick`).
  The listen tab (first; with nothing on the phone or a server the tabs are just listen and lists; the cog moved
  to its greeting): jump back in (history), mixes for you (each artist's hit, then YouTube's radio mix of it), ink
  radio, the week on indie radio (`IndieChart.kt`, 2026-10-26: the songs KEXP, KCRW and WXPN played
  most the past 7 days, from their own playlist feeds, ranked by how many of the three played it, then how often; 25,
  each the library's if there, else YouTube Music's; counted once a day, kept in `files/indie-chart.json`; Leon
  Bridges' Talk It Over the first week; it took the place of YouTube Charts' "top songs this week in the united
  states", Bronson's call 2026-10-26), from artists you love (their records), new on your server, from your records, the genres you
  like as shelves of stations, then radio (each genre a tile: its word in the pixel face in a hairline frame, a
  pixel equaliser moving while it plays). YouTube titles tidied ("X - Song (Official Video)"); a playlist's songs
  each keep their own cover (only an `OLAK5uy_` record shares one). Stations: radio-browser.info, most played for
  a tag, 96 kbps+, no HLS; "s<uuid>", ink's name sleeve as the cover; not in history, no radio top-up, a speaker
  gets the stream itself. Tried on fresh installs of both builds beside the debug one, 2026-10-25.
  The welcome's covers are drawn in dither (the player's dither at the size shown, `Looks.develop`: each
  cover 1-bit in its own colour; pixels was tried, too coarse at that size; Bronson: "dither is amazing").
  Coming in smoothly (2026-10-26): the drift starts at the first cover, they come one at a time (`Motion.STAGGER`)
  into slots spread over the three rows (`SLOTS`), and each develops from black, the brightest dots first, over
  `Motion.ENTER` on ink's curve (12 frames drawn beforehand).
- ink radio (2026-10-25): the stations Bronson's radio idea gathered (`~/src/radio/stations.json`, 2026-10-22:
  KEXP, KUTX, KCRW, The Current, WFMU, dublab, NTS, Worldwide FM, Cashmere, Radio alHara, ... with a city, a line
  and notes on their terms), bundled as `assets/ink-radio.json` (57: the main and backup pools; SomaFM left out,
  its terms refuse third-party apps). Five say "personal, non-commercial use" (88Nine, KXT, Worldwide FM, FIP,
  Radio Meuh): a free player is that, but they're the ones to write to before anything commercial. On listen
  after the mixes (the starred, as tiles with their city), "all" opens `InkRadioPage` (each station's name, its
  line, its city and kind). A station's city stands where an artist would (the player's marquee says SEATTLE).
  What it's playing (`OnAir.kt`, 2026-10-26): the playing item takes the song's title and artist, the station's
  name as its record (so the notification, lock screen, widget and car say it too; Media3 swaps the words without
  a skip), its own back at a break. From the stream's ICY title ("artist - title", WFMU's "\"title\" by artist on
  show", a show's name over the city) or, where the stream says nothing, the station's playlist every 30 s: KEXP,
  KCRW, The Current, WXPN. Still nothing from KUTX, WFUV, WNXP, WFPK, Jazz88, KALX, FIP, Operator. A new song
  pushes in; no lyrics or artist / record pages for a station's song. The queue keeps the station's own words.
  Logged as `ink-onair`. The song's cover where the station gives one (the four playlists do, mostly; Radio
  Paradise and dandelion in the stream's link), through `CoverProvider`'s "art?u=" (only a link a station gave)
  so the notification and lock screen have it; no searching for one (YouTube's first hit is often the wrong
  record). Else the station's sleeve (`StationSleeve.kt`, Bronson's ask 2026-10-26): its name as ink's sleeve
  says a record's, with rings widening from just above it, 1-bit Bayer dither in ink at 55% on black, 3 dp
  dots and 56 across at the least; moving outward a step every 220 ms on the player while it plays; drawn
  for the notification too.
- `Widget.kt` (2026-10-25): the mini player on the home screen (RemoteViews: `layout/widget.xml`, the cover
  through `CoverProvider`, the title in Archivo Black, the artist and "play / pause", "next" in Silkscreen; a tap
  elsewhere opens ink music). Its receiver lives in the player's process, which tells it what plays
  (`Widget.show`, kept in prefs `widget`); its words are media buttons to `PlayerService` (Media3 takes them,
  starting the service). ink, Bronson's home, hosts no widgets: checked by drawing its RemoteViews in the app and
  firing its play button (it played); not yet seen on a launcher that hosts widgets.
- `QueuePage.kt`: up next as words (played dim, playing lit); tap jumps, hold lifts and carries
  (fixed 58 dp rows, a tick a place), held still shows "remove". No keys: a song can be queued twice.
- The queue, song and place are kept by the service (prefs `queue`: on every change, every pause,
  every 15 s playing) and put back paused when it starts; `onPlaybackResumption` for a headset's
  play or the system's resume card after a restart.

## Releasing (2026-10-25)

- Version in `app/build.gradle.kts` (`versionCode` 30, `versionName` "1.0": 30 because the early builds
  counted commits and the S26 had 25), raised by hand each release with a changelog,
  `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`. The store text, icon, feature graphic and
  screenshots are fastlane's (IzzyOnDroid and F-Droid read them).
- The release key: `~/.config/ink-music/ink-music-release.jks` (alias `ink-music`, SHA-256 92:EB:2C:4E:...:E6:63),
  its passwords in the gitignored `keystore.properties` (a copy beside the key). Lose it and no update will
  install over a release: Bronson keeps a backup apart.
- `tools/release.sh`: both builds R8'd and signed, named by version, with SHA256SUMS, in `build/release/`; it
  refuses the play build if NewPipe is in it. Uploading (a GitHub release) is a separate step, Bronson's call.
- `-PbesideDebug`: a release build with its own id (`app.ink.music.check`) to try R8's build next to the debug
  one (`proguard-rules.pro` keeps NewPipe, Rhino and jsoup whole; tried 2026-10-25: library, YouTube search and
  a YouTube song playing).
- `tools/make-icon.py`: the icon (INK with MUSIC in Silkscreen under it, as ink tv's), store icon and feature
  graphic, from the fonts (fontTools, Pillow).
- GitHub: Bronson made a new ink account, hello@inkhome.app (signed in in Firefox, 2026-10-25; commits here are authored with the same address, so GitHub links them to it); `gh` has bronsonsnelling and
  Bronson-Hat, not it yet (`gh auth login`). The repo isn't public yet: Bronson says when.

Test music: `/sdcard/Music` on the S26 holds 56 songs from Bronson's Navidrome library (the
Umbrel, `/External/ZIMA_8TB/Media/music`, over `ssh umbrel@umbrel.local`); after an adb push,
`adb shell content call --uri content://media --method scan_volume --arg external_primary`.

## Next (as of 2026-10-25)

1. Try on the S26 / in the car: playlists made here; Android Auto on a car screen (see `Auto.kt`); levelling's
   boost upward (a song with a positive gain). Your year fills as it's played (recorded from 2026-10-25).
2. ListenBrainz / Last.fm scrobbles; now playing for the ink radio stations still silent (KUTX, WFUV, FIP...).
3. YouTube Music sign-in (your library, likes, history): cookie sign-in, as Metrolist does.
4. The release: a real icon, screenshots and the README, the public GitHub repo (Bronson asks
   first), IzzyOnDroid / Obtainium for the full build, a signing key; then the funnel works.
Later: the phone's own files on a speaker after ink music is closed (Serve lives with the
app), Last.fm scrobbles.

Testing on the S26: check `dumpsys media_session` for app.ink.music PLAYING before an install
(an install stops the music); casting and the Denon play out loud in the house, so Bronson tries
those; mute with `cmd media_session volume --stream 3 --set 0` for a playback test and put it back.
