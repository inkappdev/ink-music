# Handoff: Android Auto, Spotify, and what's next

Notes from a cloud session (2026-12-01 to 02), to pick up on the Linux machine. Everything below is on the branch
`claude/happy-maxwell-vo4h03`. This file is a working note, not documentation: delete it before merging.

## Status at a glance

- **Done and pushed:** two Android Auto fixes, and Spotify items 8–12 (query IDs, YouTube version on the computer,
  search, home shelves, taste radio), plus faster playlist starts and length-checked matching.
- **Compiles:** both Android builds (`full`, `play`), the computer app, and `core`.
- **Tests:** 14 new Spotify unit tests pass (`core/src/jvmTest/.../Spotify*Test.kt`).
- **Not yet run:** none of it has been run on a device or against a real Spotify account. The cloud session had no
  device, and its network couldn't reach most sites.
- **Not started:** the car list, and the new review sources (both below).

## Build and test on Linux

```bash
git fetch origin claude/happy-maxwell-vo4h03 && git checkout claude/happy-maxwell-vo4h03
```

```bash
./gradlew :app:assembleFullRelease
```

```bash
./gradlew :desktop:run -PdesktopOnly
```

`assembleFullRelease` signs with the release key in `keystore.properties`, so it updates the installed app.

### Test checklist

**Android Auto (phone in the car)**
- [ ] Your own playlists appear under **lists** (after loved, before the server's); tapping a song plays the list from it.
- [ ] "Hey Google, play *artist* on ink music" plays that artist from your library.
- [ ] ink music shows in the Google app's / Gemini's music service list, so plain "play *artist*" can go to it.
- Android Auto only lists sideloaded apps with **Unknown sources** on: Android Auto settings → tap Version ~10× →
  ⋮ → Developer settings → Unknown sources.

**Spotify (signed in on the phone; the computer gets the sign-in through sync)**
- [ ] Find: a "songs on spotify" section, Spotify's titles and covers, each playing from YouTube Music.
- [ ] Listen: Spotify's home sections (daily mixes, Discover Weekly, Release Radar, jump back in…) and "new from who
  you follow". Tapping a playlist starts within a moment and the rest of the queue fills in.
- [ ] An artist tile opens ink's artist page. Long-press (phone) or right-click (computer) gives shuffle.
- [ ] Similar radio leans toward artists you play on Spotify.
- [ ] Computer: a song's right-click menu has **youtube version**; pasting a YouTube link swaps what plays for it.
- [ ] Importing a Spotify playlist still works, and picks fewer live takes and videos.
- If the Spotify shelves stay empty, check the log for `PersistedQuery`: the IDs for `home`, `queryWhatsNewFeed` and
  `getAlbum` came from Meld's code, not straight from Spotify. `SpotifyQueries` should fetch fresh ones from the web
  player's scripts on its own; if it doesn't find them, that's where to look.

## What was built (by commit)

| Commit | What |
|---|---|
| `abf3cb2` | Android Auto: your own playlists (MyLists) under **lists**. They're read fresh from `lists.json`, since the car runs in the `:player` process. |
| `32ea195` | `VoiceSearch` activity (`MEDIA_PLAY_FROM_SEARCH`), so the Assistant treats ink as a music app. |
| `e015d94` | **Item 8:** `SpotifyQueries`, one place for all of Spotify's query hashes (import, search, canvas, tours), refreshed from the web player's scripts when stale and saved to disk. **Item 10:** `SpotifySearch` + `TubeMatches` + `SpotifyFind`, Spotify search in find on both apps. **Item 9:** the computer gets the phone's `Versions` ("youtube version"). |
| `048f516` | **Item 11:** `SpotifyHome`, Spotify's home feed and new releases as listen shelves (`SpotifyShelves`), saved on disk, refreshed every 6 h, 30 min back-off after a 429. |
| `8de6e38` | **Item 12:** `SpotifyTaste` / `SpotifyRadio`. Similar radio gets Spotify's "fans also like" as a fourth source and leans toward your taste (500 newest liked songs + home artists). The phone keeps the hour-long pass in private storage (`SpotifyPassKept`) for the `:player` process. |
| `e1dc609` | Spotify playlists start after the first 2 songs are matched (the rest are queued 8 at a time). Matches prefer the song's length (`SpotifyLibrary.sameLength`); imports too. |

Not possible with ink's web-player sign-in: Spotify's top songs and top artists (the public API answers 429).
Liked songs stand in for them.

## The car list (to do on Linux, where it can be built and tried)

1. Cover style: ink's cover looks in Android Auto (covers come from `CoverProvider`).
2. Now-playing buttons: love, shuffle, ink radio (Media3 `CommandButton`s; Metrolist and BitChord both do this).
3. A "shuffle" row at the top of each record, artist and list (Metrolist's `__shuffle__` item).
4. Refresh the car when loves or lists change (`notifyChildrenChanged`).
5. More top tabs: recent, ink radio (Auto allows ~4; read `EXTRAS_KEY_ROOT_CHILDREN_LIMIT`).
6. A "recent" root for Auto's resume suggestion (`isRecent` / `EXTRA_RECENT` in `onGetLibraryRoot`).
7. Error messages with a "sign in" button (`EXTRAS_KEY_ERROR_RESOLUTION_ACTION_*`).
8. A Spotify tab: `SpotifyHome.sections` in the browse tree.
9. "Play … on ink music" falling back to Spotify search when the library has no match (`Auto.found`).

References (both GPL-3, like ink):
- Metrolist: `androidApp/.../playback/AutomotiveMediaLibrary.kt`, `MusicService.kt`
- BitChord: `app/.../playback/PlaybackService.kt` (car buttons, recents root)

Not wanted: skip silence, tempo/pitch, Discord on the phone, listen together.

## New review sources (not started)

Today `core/src/commonMain/kotlin/app/ink/music/Curation.kt` reads 14 feeds, each with its own reader.

**Already read:** Aquarium Drunkard, The Line of Best Fit, The Quietus, The Fader, NPR Music.

**New, magazines** (likely one reader each in `Curation.kt`; their feeds weren't checked, because the cloud session
couldn't reach them):
- The Guardian music
- Consequence
- Complex
- FACT
- Magnet
- Mojo
- The New Yorker culture
- Paste music
- Under the Radar
- The Wire
- The New York Times music

**New, labels** (their own releases; better as a separate "new from labels" source than mixed into the critics):
- Dead Oceans
- Sub Pop
- Warp

**New, newsletters** (essays and playlists rather than one review per post; they need a general release finder,
see Manual Play below):
- No Expectations (Josh Terry): https://www.noexpectations.fyi
- Range and Basin (Jason P. Woodbury): https://jasonpwoodbury.substack.com
- Tone Glow: https://toneglow.substack.com
- Walter Martin Radio: https://waltermartin.substack.com

Substack feeds are at `<site>/feed`.

**Open questions:**
- **Present Tense:** not found. What's its address, or who writes it?
- **POW mag:** Jeff Weiss's newsletter, or powmagazine.org (Bay Area psych and garage rock)?

## Manual Play (waiting on your impressions)

https://manualplay.com: "powered by music journalists instead of algorithms". You add any music site or Substack by
its RSS feed, it spots the releases they write about (matched to Apple Music), and you play them in one tap. It shows
credits up front, runs on iPhone, Mac, Watch and CarPlay, and is free and donation-supported.

ink already does a fixed version of this (`Curation.kt`, and the "picked by critics" and "picked for you" shelves).
What it would take for ink:
- **You choose the writers:** add any feed by address; ink's 14 critics plus the list above as suggestions.
- **A general release finder** in `core`: pull a likely artist and record out of any post, and confirm it against
  iTunes search / YouTube Music. This is the hard part, so build it first and test it on real Substack posts.
- **A "your writers" page and shelf:** the release, the writer's line, one tap to play, a link to the post.

## Environment notes

- Maven Central often answered "429 Too Many Requests" in the cloud container. Retrying with pauses got through.
  Not an issue on a normal network.
- The cloud environment `ink-music` allows `dl.google.com`, `jitpack.io` and `manualplay.com`. Adding the review sites
  was refused by the environment service, so the feeds above are untested.
