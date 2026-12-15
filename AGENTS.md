# AGENTS.md

Read `CLAUDE.md` first: it holds the setup (JDK and SDK paths, build commands, the phone and the Umbrel), and the
rules, which hold for any agent here:

- Ask before any push. origin first, then the umbrel remote. Never push `master`.
- Commit as `ink <hello@inkhome.app>` (`git -c user.name=ink -c user.email=hello@inkhome.app commit`), plain messages,
  no co-author lines. Never commit keystore.properties.
- Before installing on the S26, check it isn't playing:
  `adb shell dumpsys media_session | grep -A3 'package=app.ink.music' | grep -c 'state=3'` (0 = not playing).
- Before restarting the desktop app, check it isn't playing: `pactl list sink-inputs | grep -c 'Corked: no'` (0 = quiet).
- Release uploads, casting and the Denon are Bronson's to try.
- Stop only programs you started, by PID (`pgrep -x 'ink music'`, never `pgrep -f`, which matches your own shell).

## Where it was left (2026-12-15)

Local `main` is about 20 commits ahead of origin, none pushed yet (waiting on Bronson's yes).

Done this session, all committed:
- Phone: Loved and the list pages' buttons reworked; STYLE one row (soft / original ink / your own); library tabs'
  drop-downs share the width instead of sliding.
- Desktop: phone features ported with sync (pinned playlists, covers view, shelves pin/hide, opens on); STYLE row;
  MENU setting (sidebar or the old words menu); back button lined up; the player page in original ink (pixel
  controls, plain words); the player reworked (panels one switch, fades/preview/sleep behind "more", + beside the
  heart, keep playing similar in up next's head); pages leave the floating player's real height; Spotify playlists
  as the song table with their own album art.

Open, waiting on Bronson:
- Push main to origin, then umbrel.
- The floating player's volume: proposed shrinking it to the speaker icon alone (click mutes, scroll changes it).
- GitHub issues #33, #31, #30, #24, #10, #42 can be closed (ask first).
- Not yet tried: Mac libmpv (#37), Windows casting (#28), the desktop's right-click pin/hide menus.

## Checking desktop changes

- Build: `export JAVA_HOME=~/.local/share/jdk-21; ./gradlew -q :desktop:compileKotlin -PdesktopOnly`, then
  `tools/build-appimage.sh` (output `build/release/ink-music-3.0.0-linux.AppImage`, install to `~/Applications/ink-music.AppImage`).
- The harness: run with `JAVA_TOOL_OPTIONS="-Dink.cmd=<file>"` and append commands to the file (`go listen`,
  `open settings`, `part the look`, `scroll N`, `soft`, `square`, `spotify <name>`; see `desktop/.../Harness.kt`).
  It uses the real data folder: for a test copy beside Bronson's, set `XDG_DATA_HOME` to a copy, and send its sound
  to a null sink (`pactl load-module module-null-sink sink_name=inktest`, `PULSE_SINK=inktest`) so nothing plays aloud.
- Screenshots: `grim -g "x,y WxH"`, the window from `hyprctl clients -j`.
