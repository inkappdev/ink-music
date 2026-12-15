#!/usr/bin/env bash
# Windows' msi, built on a Windows 11 kept on this PC (Omarchy, since 2026-12-15; the Umbrel's "ink-windows-build"
# before it, too slow: ~10 min a build, and it starved the Umbrel): dockur/windows in rootless podman, the container
# "ink-windows", its disk in ~/.local/share/ink-windows/storage (copy-on-write off: btrfs). No sudo anywhere.
#
#     tools/windows-vm.sh build    the code at HEAD built there: build/release/ink-music-<version>-windows.msi
#     tools/windows-vm.sh shell    a PowerShell on it (started if it isn't)
#     tools/windows-vm.sh start | stop
#
# A build starts the machine and stops it when it ends, pass or fail: it's never left on. Reached by SSH on
# 127.0.0.1:2222 (this PC's key only); its screen at http://127.0.0.1:8007, its password in
# ~/.config/ink-music/windows-local.txt. Set up by itself at first boot from ~/.local/share/ink-windows/oem (setup.ps1:
# OpenSSH, portable Git, Temurin 21 and JBR 21 in C:\b\{git,jdk,jbr}, Gradle's cache in C:\b\gradle; no automatic
# updates, indexing or sleep; Defender skips C:\b). Last.fm's key (keystore.properties) goes over for each build and
# is deleted after it. The app carries JBR (INK_RUNTIME) for ink's own title bar; without it, Windows' own.
set -euo pipefail
cd "$(dirname "$0")/.."
CT=ink-windows
opts=(-o BatchMode=yes -o StrictHostKeyChecking=accept-new -o UserKnownHostsFile="$HOME/.config/ink-music/windows-local.known_hosts"
      -o LogLevel=ERROR -o ConnectTimeout=10 -o Port=2222)
win() { ssh "${opts[@]}" ink@127.0.0.1 "$@"; }
put() { scp -q "${opts[@]}" "$1" "ink@127.0.0.1:$2"; }
get() { scp -q "${opts[@]}" "ink@127.0.0.1:$1" "$2"; }
# started if it isn't, then waited on till SSH answers (a cold boot: about a minute)
up() {
  podman container exists "$CT" || { echo "no container $CT: see the top of this file"; exit 1; }
  [ "$(podman inspect -f '{{.State.Running}}' "$CT")" = true ] || { echo "starting Windows"; podman start "$CT" >/dev/null; }
  for _ in $(seq 60); do win 'echo ok' >/dev/null 2>&1 && return; sleep 5; done
  echo "Windows doesn't answer on 2222 after 5 minutes: look at http://127.0.0.1:8007"; exit 1
}
# Windows shut down properly (dockur passes the stop on as the power button), never pulled
down() { podman stop -t 120 "$CT" >/dev/null 2>&1 || true; }

case "${1:-}" in
  shell) up; exec ssh -t "${opts[@]}" ink@127.0.0.1 ;;
  start) up; echo "Windows is up"; exit ;;
  stop) down; echo "Windows is off"; exit ;;
  build) ;;
  *) echo "tools/windows-vm.sh build | shell | start | stop"; exit 1 ;;
esac

version=$(sed -n 's/.*versionName = "\(.*\)".*/\1/p' app/build.gradle.kts)
sha=$(git rev-parse --short HEAD)
[ -f keystore.properties ] || { echo "no keystore.properties: without it, no Last.fm"; exit 1; }
up
trap down EXIT

zip=$(mktemp --suffix=.zip)
git archive --format=zip -o "$zip" HEAD
put "$zip" C:/b/src.zip
put keystore.properties C:/b/keystore.properties
rm -f "$zip"
trap 'win "Remove-Item -Force C:\b\keystore.properties, C:\b\src\keystore.properties -ErrorAction SilentlyContinue" || true; down' EXIT   # also powers the machine off: it never stays on after a build

echo "building $sha on Windows"
win '$ProgressPreference="SilentlyContinue"; $ErrorActionPreference="Stop"
if (Test-Path C:\b\src) { Remove-Item -Recurse -Force C:\b\src }
Expand-Archive C:\b\src.zip -DestinationPath C:\b\src; Remove-Item C:\b\src.zip
Copy-Item C:\b\keystore.properties C:\b\src\
$env:JAVA_HOME="C:\b\jdk"; $env:GRADLE_USER_HOME="C:\b\gradle"
if (Test-Path C:\b\jbr\release) { $env:INK_RUNTIME="C:\b\jbr" } else { Write-Host "no C:\b\jbr: Windows title bar back (see the top)" }
& C:\b\git\bin\bash.exe -lc "cd /c/b/src && GITHUB_SHA='"$sha"' tools/build-windows.sh 2>&1 | grep -v ^w: | tail -15"'

mkdir -p build/release
get "C:/b/src/build/release/ink-music-$version-windows.msi" "build/release/ink-music-$version-windows.msi"
# scp brings Windows' permissions with it (-rw----r-x): made an ordinary file's again, as the other builds are
chmod 644 "build/release/ink-music-$version-windows.msi"
ls -la "build/release/ink-music-$version-windows.msi"
