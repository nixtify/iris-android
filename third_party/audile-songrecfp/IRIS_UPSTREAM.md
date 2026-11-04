# Audile / SongRec fingerprint core

From AudileTeam/Audile commit ad381a1217c1fbd0af11645f92954cf114b1b3ae, core/recognition/native/songrecfp.
GPL-3.0-or-later; LICENSE.md retained. Audile derives it from marin-m/SongRec tag
0.7.3 / 5afbf7361fcd72a3edaaeed24dc0ea150fd79385 (see README).

Iris modifications: JNI class path org/stypox/dicio/iris/music/SongRecSignature;
Android-only JNI module so host fingerprint tests can run. No Audile Application,
UI, database, background/boot service or credentials are included.
Rust 1.95.0, arm64-v8a / Android API28, ELF max-page-size 16384.
The network adapter is separate Iris code: no randomized location, timezone or
device identity from upstream. The protocol is unofficial and not ShazamKit.
GPL code permission does not guarantee access to third-party network services.
