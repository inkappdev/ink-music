# ink music

A music player for Android in ink's look: pure black, warm white type, no chrome. Album art is
the only colour.

- **Your files:** everything in the phone's music folder, filed by record and artist, the
  covers your files carry.
- **Your server:** Navidrome (and any Subsonic server), coming next.
- **YouTube Music:** search, records and songs, in the `full` build only (see below), through NewPipe Extractor.

Free and open source (GPL-3.0). From the makers of **ink**, the launcher for people who listen.

## Builds

- `full`: every source, YouTube Music included. GitHub releases, IzzyOnDroid, Obtainium.
- `play`: no YouTube Music. The only build that ever goes to Google Play.

```
./gradlew :app:assembleFullDebug
```

JDK 21, Android SDK 37. Android 12 and up.

## Not affiliated

ink music is not affiliated with, funded, authorized or endorsed by YouTube, Google LLC,
Spotify or Navidrome. Trademarks belong to their owners.

## License

GPL-3.0. See `LICENSE`. The fonts are Archivo Black and Silkscreen, both under the SIL Open
Font License.
