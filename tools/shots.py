#!/usr/bin/env python3
"""Screenshot every page of the desktop app, headless, at a few window sizes.

Runs the app (gradle :desktop:run) on a private Xvfb display with a sanitized copy of this machine's data (the caches
and lists, no passwords, tokens or cookies: youtube.json and server-account.json are replaced by stand-ins, sync,
listenbrainz, lastfm and spotify files left out), and drives it through -Dink.cmd (Harness.kt). Nothing on the real
screen is touched or captured, and nothing signed in can reach its service.

  python3 tools/shots.py [out_dir] [WxH ...]      default: /tmp/ink-shots 1000x700 1440x900 2560x1440
  ONLY=listen,playing python3 tools/shots.py ...   only those pages
  WHITE=1 python3 tools/shots.py ...               in the white look
"""
import json, os, shutil, signal, subprocess, sys, tempfile, time
from pathlib import Path

REPO = Path(__file__).resolve().parent.parent
OUT = Path(sys.argv[1] if len(sys.argv) > 1 else "/tmp/ink-shots")
SIZES = sys.argv[2:] or ["1000x700", "1440x900", "2560x1440"]
REAL = Path.home() / ".local/share/ink-music"
CACHE = Path.home() / ".cache/ink-music"
LEFT_OUT = {"sync.json", "listenbrainz.json", "lastfm.json", "spotify-pass.json", "update.json", "ink.log", "ink.log.1",
            "crash.log", "offline", "youtube.json", "server-account.json", "window.json", "now-tucked"}
PAGES = [
    ("listen", ["go listen"]), ("ink", ["go ink"]), ("ink2", ["go ink", "scroll 3"]), ("ink3", ["go ink", "scroll 14"]), ("fest", ["festival Coachella"]), ("festshelf", ["go ink", "scroll 7"]), ("albums", ["go albums"]), ("artists", ["go artists"]),
    ("songs", ["go songs"]), ("radio", ["go radio"]), ("radiozoom", ["go radio", "mapzoom 5 49 8"]), ("radiozoomfar", ["go radio", "mapzoom 11 40 -90"]), ("podcasts", ["go podcasts"]), ("playlists", ["go lists"]),
    ("loved", ["go lists", "list loved"]), ("tube0", ["go lists", "tube 0"]), ("tube1", ["go lists", "tube 1"]),
    ("tube-panel", ["go lists", "tube 0", "play 0", "panel up next"]),
    ("tube-panel-scroll", ["go lists", "tube 0", "play 0", "panel up next", "scroll 4"]),
    ("record", ["go albums", "record 0"]), ("artist", ["go artists", "artist 0"]),
    ("settings", ["go listen", "open settings"]), ("shelves", ["go listen", "open shelves"]), ("year", ["go listen", "open year"]), ("find", ["go listen", "open find"]),
    ("charts", ["go ink", "open charts"]), ("new", ["go ink", "open new"]), ("moods", ["go ink", "open moods"]),
    ("queue", ["go listen", "open queue"]), ("playon", ["go listen", "open playon"]),
    ("empty", ["go listen", "find qqzxwvjk"]), ("mix", ["go listen", "scroll 5"]), ("mix2", ["go listen", "scroll 7"]), ("mix3", ["go listen", "scroll 10"]), ("mix4", ["go listen", "scroll 13"]), ("mix5", ["go listen", "scroll 17"]), ("mix6", ["go listen", "scroll 22"]), ("folder", ["go albums", "folder weekly"]), ("playlist", ["list loved"]), ("playlist2", ["list loved", "scroll 4"]), ("panel", ["go listen", "play 0", "panel up next"]), ("panellyrics", ["go listen", "play 0", "panel lyrics"]),
    ("folded", ["go listen", "fold"]), ("speakers", ["go listen", "play 0", "speakers", "open playing"]),
    ("playing", ["go listen", "play 0", "open playing"]),
    *[(f"playing-{w}", ["go listen", "play 0", f"sleeve {w}", "open playing"]) for w in ("record", "lyrics", "notes")],
]


def sanitized(size):
    root = Path(tempfile.mkdtemp(prefix="ink-shots-home-"))
    data = root / "data/ink-music"
    data.mkdir(parents=True)
    for f in REAL.iterdir():
        if f.name in LEFT_OUT:
            continue
        (shutil.copytree if f.is_dir() else shutil.copy2)(f, data / f.name)
    yt = json.load(open(REAL / "youtube.json")) if (REAL / "youtube.json").exists() else None
    if yt:  # signed in as far as the app can tell; the cookie is a stand-in
        yt.update(cookie="SAPISID=standin", visitor="standin", sync="standin")
        json.dump(yt, open(data / "youtube.json", "w"))
    if (REAL / "server-account.json").exists():  # a server that can't be reached
        sv = json.load(open(REAL / "server-account.json"))
        sv.update(base="http://127.0.0.1:9", token="standin", salt="standin")
        json.dump(sv, open(data / "server-account.json", "w"))
    w, h = size.split("x")
    json.dump({"x": 0, "y": 0, "w": int(w), "h": int(h), "zoomed": False}, open(data / "window.json", "w"))
    cache = root / "cache/ink-music"
    cache.parent.mkdir(parents=True)
    if CACHE.exists():
        subprocess.run(["cp", "-r", "--reflink=auto", str(CACHE), str(cache)])  # the live app may be writing in it: a file or two lost is fine
    return root


def wait(cond, secs, what):
    end = time.time() + secs
    while time.time() < end:
        if cond():
            return
        time.sleep(0.5)
    raise SystemExit(f"timed out: {what}")


def run(size, n):
    w, h = size.split("x")
    if not shutil.which("Xvfb"):
        raise SystemExit("Install xorg-server-xvfb or put Xvfb on PATH before taking screenshots.")
    root = sanitized(size)
    fb = root / "fb"
    fb.mkdir()
    disp = f":{97 + n}"
    xvfb = subprocess.Popen(["Xvfb", disp, "-screen", "0", f"{w}x{h}x24", "-fbdir", str(fb)], stderr=subprocess.DEVNULL)
    cmd = root / "cmd"
    cmd.write_text("")
    env = {k: v for k, v in os.environ.items() if k not in ("DBUS_SESSION_BUS_ADDRESS", "WAYLAND_DISPLAY", "XDG_SESSION_TYPE")}
    env.update(DISPLAY=disp, XDG_DATA_HOME=str(root / "data"), XDG_CACHE_HOME=str(root / "cache"), JAVA_HOME=str(Path.home() / ".local/share/jdk-21"),
               ANDROID_HOME=os.environ.get("ANDROID_HOME", str(Path.home() / "Android/Sdk")),
               JAVA_TOOL_OPTIONS=f"-Dink.cmd={cmd} -Dink.ao=null")
    app = subprocess.Popen(["./gradlew", "-q", "-PdesktopOnly", ":desktop:run"], cwd=REPO, env=env, start_new_session=True,
                           stdout=open(root / "app.log", "w"), stderr=subprocess.STDOUT)
    seq = 0
    failed = []

    def send(lines):
        nonlocal seq
        with open(cmd, "a") as f:
            for l in lines:
                f.write(l + "\n")
                seq += 1
        wait(lambda: app.poll() is not None or ((root / "cmd.ack").exists() and
             int((root / "cmd.ack").read_text() or 0) >= seq), 60, f"ack {lines}")
        if app.poll() is not None:
            raise RuntimeError("app exited before " + str(lines) + ": " + (root / "app.log").read_text()[-600:])

    def shot(name):
        out = OUT / size
        out.mkdir(parents=True, exist_ok=True)
        subprocess.run(["magick" if shutil.which("magick") else "convert", f"xwd:{fb / 'Xvfb_screen0'}", str(out / f"{name}.png")], check=True)

    try:
        wait(lambda: (fb / "Xvfb_screen0").exists(), 20, "Xvfb")
        cmd.write_text("go listen\n")
        seq = 1
        wait(lambda: (root / "cmd.ack").exists() or app.poll() is not None, 300, "app up")
        if app.poll() is not None:
            raise SystemExit("the app exited: " + (root / "app.log").read_text()[-600:])
        time.sleep(6)
        if os.environ.get("WHITE"): send(["paper"])  # the white look
        if os.environ.get("SQUARE"): send(["square"])  # the original look
        for name, lines in PAGES:
            if os.environ.get("ONLY") and name not in os.environ["ONLY"].split(","):
                continue
            try:
                send(lines)
            except SystemExit as e:
                failed.append(name)
                print(size, name, e)
                continue
            time.sleep(40 if name == "ink3" else 3 if name not in ("tube0", "tube1", "artist", "record") else 6)
            shot(name)
            print(size, name, "ok", flush=True)
            if name.startswith("tube-panel"):
                send(["panel"])
            if name.startswith("playing"):
                send(["close"])
    finally:
        # Keep the display and data alive while the app closes its player and window.
        if app.poll() is None:
            with cmd.open("a") as f:
                f.write("quit\n")
            try:
                if app.wait(timeout=15) != 0:
                    failed.append("app exit")
            except subprocess.TimeoutExpired:
                failed.append("quit timeout")
                print("app did not quit, stopping the test process group", file=sys.stderr)
                try:
                    os.killpg(app.pid, signal.SIGTERM)
                except ProcessLookupError:
                    pass
        xvfb.terminate()
        xvfb.wait()
        if not os.environ.get("KEEP"): shutil.rmtree(root, ignore_errors=True)
        else: print("kept:", root)
    if failed:
        raise SystemExit(f"{size} failed: {', '.join(failed)}")


if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    for i, s in enumerate(SIZES):
        run(s, i)
    print("done:", OUT)
