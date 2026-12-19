# Mornye extension compatibility

On December 18, 2026, the Kotlin inspector read all 14 packages listed in the [Mornye registry snapshot](https://github.com/mornyeapp/Mornye-Extension/tree/2f37feb8c77e4a5955a40a3ebe0c2de390deb6d4). All SHA-256 digests, names and versions matched. This establishes consistency with that local registry. A hash supplied alongside a package cannot establish who published it.

## Reproduce the inspection

Use a local checkout of Mornye-Extension containing registry.json and extensions/. Run from the Ink Music repository with JDK 21 and a populated Gradle cache.

```sh
./gradlew --offline -q :core:inspectMornye -PdesktopOnly -PmornyeRegistry=/absolute/path/to/Mornye-Extension
```

Each line reports the manifest and likely host calls for one package. The tool runs in the JVM test source set. It never evaluates scripts, extracts files or contacts providers. Static call detection can miss indirect calls or match comments. It cannot establish availability, permission to download, actual audio format or runtime safety.

## Results

| Packages | Observed dependency | Implication |
| --- | --- | --- |
| Amazon, Apple Music, Deezer, Qobuz, TIDAL, Beatport | All six reference session.signedFetch and session.completeGrant | Confirm a supported third-party session integration with the maintainers before planning direct compatibility. |
| SoundCloud, JioSaavn, YouTube Music | The first two advertise AAC options. YouTube Music specifies best. | No demonstrated FLAC path from these declarations. |
| Jellyfin | Original quality, user-supplied address and login, wildcard network permission | Useful for an existing personal library. Requires a server. |
| Spotify Web, Bugs, Melon, Genie | Metadata only | Possible search enrichment, no audio delivery. |

All ten download packages request file access. Mornye runs [QuickJS](https://github.com/mornyeapp/Mornye/blob/main/rust_backend/crates/extensions/src/runtime/vm.rs) with native host services including [signed sessions](https://github.com/mornyeapp/Mornye/blob/main/rust_backend/crates/extensions/src/session_host.rs). Ink Music currently runs reviewed Kotlin adapters from a signed data directory. Keep those trust boundaries separate.

## Suggested on-device experiment

On Android full, offer a manual Send to Mornye action for public YouTube Music links using ACTION_SEND, text/plain and package com.zarz.mornye. Pass only a public track link. Never share a signed server URL. Verify the receiving screen on a device before claiming download success. Test missing app, cold start, foreground app and cancellation. Mornye handles its own providers. This requires the second app and cannot confirm that a file returned to Ink Music.

The [Android manifest](https://github.com/mornyeapp/Mornye/blob/main/android/app/src/main/AndroidManifest.xml) declares text sharing. The [desktop link handler](https://github.com/mornyeapp/Mornye/blob/main/lib/services/desktop_deep_links.dart) handles extension callbacks. No desktop track handoff was verified.

## Native runtime experiment, December 18

Tested [Mornye v5.5.5 source at a0de389](https://github.com/mornyeapp/Mornye/tree/a0de3896a30b6d31729a07b7ba999464bedd0ea9/rust_backend) on x86-64 Linux, Rust 1.100.1, JDK 21, Kotlin compiler 2.4.21 and JNA 5.19.1. The mobile crate exports a [UniFFI extension manager](https://github.com/mornyeapp/Mornye/blob/a0de3896a30b6d31729a07b7ba999464bedd0ea9/rust_backend/crates/mobile/src/manager.rs) to Kotlin. The native library in this experiment was a Linux debug build, about 88 MiB. Measure a stripped Android build separately before estimating APK impact.

The two probes use a self-authored package containing one second of generated silence and a temporary output directory. Both passed. The Rust integration test exercises install, download, a libFLAC decode and disable. The Kotlin probe additionally crosses the generated binding and calls Ink's actual FlacDownload pipeline. Neither signs in, uses a commercial provider or requires a running server. No Mornye dependency or script execution was added to the shipping apps.

### Reproduce in a disposable checkout

Use a local Mornye checkout at the revision above and set INK to the absolute Ink Music checkout. Use a machine with libclang, flac, Rust, JDK 21 and Kotlin installed. From Mornye's rust_backend directory run

```sh
mkdir -p crates/mobile/tests
cp "$INK/tools/ink_mornye_probe.rs" crates/mobile/tests/
cargo test --locked -p mornye-mobile --test ink_mornye_probe
cargo build --locked -p mornye-bindgen -p mornye-mobile
target/debug/mornye-bindgen generate --library target/debug/libmornye_mobile.so \
  --language kotlin --out-dir generated --no-format --metadata-no-deps
```

Build Ink's core with `./gradlew -PdesktopOnly :core:jvmMainClasses` from the Ink checkout. Back in rust_backend, set JNA_JAR and JSON_JAR to the local paths for JNA 5.19.1 and org.json 20240303.

```sh
CP="$INK/core/build/classes/kotlin/jvm/main:$JNA_JAR:$JSON_JAR"
kotlinc -jvm-target 11 -classpath "$CP" generated/com/mornye/backend/mornye_mobile.kt \
  "$INK/tools/MornyeProbe.kt" -d probe.jar
kotlin -J-Djna.library.path="$PWD/target/debug" -classpath "probe.jar:$CP" MornyeProbeKt
```

### Decision

For a same-device Android prototype, isolate a debug-only build and repeat this exact fixture on ARM64. Keep the provider runtime out of the playback process, disable private network access and give the worker only a staging directory. Test cancellation, cleanup, memory, package size, and loss of connectivity before testing an external extension. Only use a provider whose operator permits the intended downloads.

The public [extension author documentation](https://mornye.com/docs) describes the author-facing interface. It does not establish support for independent clients of the gateway. Before committing to a signed-session provider, ask the maintainers whether a separately branded host can register its own app identity, callback and quotas, and which services permit permanent FLAC downloads. No outreach has been sent.

## Independent implementations and scope of permission (2026-12-18)

- [Harmony's engine notes](https://github.com/R4duQ/HarmonyApp/blob/main/docs/MORNYE-DOWNLOAD-ENGINE.md) describe an Android variant pinned to Mornye 5.5.0, alongside the older Go runtime. Its [Kotlin adapter](https://github.com/R4duQ/HarmonyApp/blob/main/feature/downloads/src/main/kotlin/com/harmony/feature/downloads/MornyeSpotiFlacBackend.kt) imports ExtensionManager and handles session grants. Treat this as a design reference only. The [third-party notices](https://github.com/R4duQ/HarmonyApp/blob/main/THIRD_PARTY_NOTICES.md) disagree with the LGPL licenses on the pinned [runtime](https://github.com/mornyeapp/Mornye/blob/80b0232ee36a709fcf6a1e8ca4d8182321f319ee/LICENSE) and [registry](https://github.com/mornyeapp/Mornye-Extension/blob/93d55eee1cc52f088c311459e015b168c4798aa5/LICENSE).
- [Navidrome Hyperstream](https://github.com/victoralvelais/navidrome-hyperstream/blob/main/apps/client/packages/mornye_host/UPSTREAM.md) describes a pinned Rust host with reviewed packages, a private staging directory, signed-session support and instructions for replacing the library. Its [host code](https://github.com/victoralvelais/navidrome-hyperstream/blob/main/apps/client/packages/mornye_host/rust/src/host.rs) implements session preflight and grants. This is a useful independent reference for isolating providers from the user's library.
- [MindinguFlac](https://github.com/mindingulove/MindinguFlac) describes embedding Mornye Python locally and using its REST API. This is a different architecture.

The Mornye [runtime notice](https://github.com/mornyeapp/Mornye/blob/main/NOTICE) and [extension notice](https://github.com/mornyeapp/Mornye-Extension/blob/main/NOTICE) specify LGPL-3.0-only. Review [section 4](https://spdx.org/licenses/LGPL-3.0-only.html) before distribution, including notices, license texts and a working replacement or relinking path. Check each package's own dependencies and notices. These app examples are source observations. No live provider access or approval was verified.

Suggested maintainer inquiry (unsent)

> We maintain Ink Music, a GPLv3 Android and desktop music player. We tested your Rust extension manager with a local synthetic FLAC. Do you support independent clients using the hosted signed-session gateway under their own identity? If so, how should we register callbacks, what quotas and terms apply, and which providers explicitly allow permanent downloads through a third-party client? We can keep those services disabled unless supported.

## Local native preview

Run `tools/build-mornye-local.sh /path/to/Mornye` on Linux x86-64 with the pinned checkout, Rust targets for all three Android architectures and Android NDK 29. Then run `./gradlew -PmornyeNative :core:jvmTest :desktop:createDistributable :app:assembleFullDebug`. Generated bindings and libraries stay under `build/mornye`. Omit the flag for ordinary builds, including Play.

The preview uses an Ink-authored Archive.org transfer package. It does not enable the hosted gateway or install community packages. The Android debug APK shares the normal app ID. Test on a separate device or emulator to preserve an existing installation.

Run the optional network check from the repository root with JDK 21 and the flac CLI installed. It enables Netlabels in a temporary directory, downloads a public recording, checks the saved audio and deletes the copy. A native run logs `native transfer saved`. The standard client can also complete this check.

```sh
java -cp 'desktop/build/compose/binaries/main/app/ink music/lib/app/*' tools/FlacPreviewCheck.java
```

Pass BLOC, COMMONS or COMMUNITY after the Java filename to check the additional Directory v2 adapters. Only Internet Archive transfers use the optional native runtime. Each check uses its own temporary provider selection.
