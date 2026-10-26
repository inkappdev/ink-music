# ink music

A free music player for Android in ink's look: pure black, warm white type, no chrome. The album
art is the only colour on screen.

<p>
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" width="16%" />
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" width="16%" />
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" width="16%" />
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.png" width="16%" />
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5.png" width="16%" />
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/6.png" width="16%" />
</p>

## Your music, from wherever it lives

- **The phone's files**: everything in its music folder, filed by record and artist, with the
  covers your files carry.
- **Your own server**: Navidrome, or any Subsonic server. Your whole library streams from home.
  Loves are the server's stars and playlists are its playlists, so every app you use agrees.
- **YouTube Music**: search songs and records and play them, through
  [NewPipe Extractor](https://github.com/TeamNewPipe/NewPipeExtractor). No account. The `full`
  build only (see below).

## What it does

- **Listen**, the first page: pick a few artists you love and it fills with their mixes and records,
  the songs indie radio played most this week (KEXP, KCRW and WXPN, counted), what you played lately,
  and **ink radio**: independent, listener-powered stations chosen by hand (KEXP, NTS, dublab, WFMU,
  FIP, Radio alHara and more), each saying what it's playing,
  with thousands more by genre from [radio-browser.info](https://www.radio-browser.info). Something
  to play the moment it opens, even with nothing on the phone.

- The player fills the screen over the cover, in one of five looks: blur, fluted glass, pixels,
  dither, plain. Circle a thumb round the cover to scrub, as on an iPod.
- Synced lyrics from [lrclib](https://lrclib.net), with the cover small beside them.
- **Even volume** (ReplayGain): every song as loud as the next, from the files' own tags or the
  server's. A record played through keeps its own quiet and loud.
- **Radio**: when the queue runs out, more like it. From your server first (Navidrome's similar
  songs), then YouTube Music's mix.
- **Playlists** made and changed here, kept on your server.
- **Your year**, any day of it: the minutes, and the songs, artists and records you played most.
- **Share** a song or your year as a poster sized for a story.
- **Play on** Chromecast speakers and TVs, speaker groups, and DLNA receivers (Denon HEOS and
  others), sending the original hi-res file where the speaker can take it. No Google Play
  services needed.
- **Android Auto**: records, artists, lists, search, "play ... on ink music". And a home-screen
  widget, the mini player in ink's look.
- A sleep timer that eases the music out, shuffle and repeat, an up next you can reorder, and
  the library shuffled anew each time you open it if you like.

## Free, and yours

No ads, no accounts, no tracking. Nothing of yours leaves the phone except to your own server.
A song's artist and title go to lrclib.net for its lyrics; what you search for and the artists you
pick go to YouTube Music (the `full` build); the radio list comes from radio-browser.info, the
indie chart and what a station is playing from the stations' own playlists. What you've played is
kept on the phone only.

## Get it

Signed APKs come with each GitHub release, for Obtainium. IzzyOnDroid is next.

## Builds

- `full`: every source, YouTube Music included. GitHub releases, IzzyOnDroid, Obtainium.
- `play`: no YouTube Music (no NewPipe code in it at all). The only build that may ever go to
  Google Play.

```
./gradlew :app:assembleFullDebug      # a debug build
./gradlew :app:assembleFullRelease    # a release build (R8), signed if keystore.properties is there
```

JDK 21, Android SDK 37. Android 12 and up.

A release is signed with the key named in `keystore.properties` beside `settings.gradle.kts`
(`storeFile`, `storePassword`, `keyAlias`, `keyPassword`; never committed). Without it, release
builds are signed with the debug key. Each release raises `versionCode` and `versionName` in
`app/build.gradle.kts` and adds `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`.

The icon and the store graphics come from the bundled fonts: `python3 tools/make-icon.py`
(needs fontTools and Pillow).

## Thanks

- [NewPipe Extractor](https://github.com/TeamNewPipe/NewPipeExtractor) (GPL-3.0), and the poToken
  provider from [NewPipe](https://github.com/TeamNewPipe/NewPipe) (GPL-3.0), ported.
- [Metrolist](https://github.com/mostafaalagamy/Metrolist) (GPL-3.0), for showing how YouTube Music
  can be done well on Android.
- [Media3](https://github.com/androidx/media) (Apache-2.0), [Haze](https://github.com/chrisbanes/haze)
  (Apache-2.0).
- The fonts: Archivo Black and Silkscreen, both under the SIL Open Font License.
- Lyrics from [lrclib.net](https://lrclib.net).

## Not affiliated

ink music is not affiliated with, funded, authorized or endorsed by YouTube, Google LLC, Spotify
or Navidrome. Trademarks belong to their owners.

## License

GPL-3.0. See `LICENSE`.

From the makers of **ink**, the launcher for people who listen.
