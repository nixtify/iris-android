# NOTICE: based on, third-party code, licenses

**Iris is free software under the GNU General Public License v3.0** (see [`LICENSE`](LICENSE)). It is a
combined work. This file lists what it is based on and under which terms each part is used. It is
informational; the binding texts are the licenses themselves (full texts in [`licenses/`](licenses/),
per-component notes in [`docs/licenses-notes/`](docs/licenses-notes/)). It is not a legal opinion.

## Why the whole app is GPL-3.0
- The app shell (UI) is derived from AniSync, **GPL-3.0**.
- Assistant logic ported from Dicio is **GPL-3.0**.
- Everything else linked in is GPL-compatible (MIT, BSD, Apache-2.0, MPL-2.0, Unicode license).

**Source offer (GPL-3.0 section 6):** the complete corresponding source of every APK is this repository
(`https://github.com/madebycli/iris-android`) at the tagged/branch commit it was built from. Whoever receives an APK must be able to get that source. If this repository
is private, you must provide the source to recipients on request.

## Projects Iris is based on

| Project | What Iris uses | License | Where |
|---|---|---|---|
| **AniSync** (Marco-9456) https://github.com/Marco-9456/AniSync, upstream commit `0547dad` | The whole app shell: Material 3 Expressive UI components, theming, navigation and motion, settings structure, build setup. Iris is a modified version; AniList/media features were removed. | GPL-3.0 | everything under `app/`; see `UPSTREAM.md` |
| **Orion Store** (RookieEnough and contributors) https://github.com/RookieEnough/Orion-Store, commit `e561e91e9409d9d9b437ab7acf919cd115769d7e` | Adapted grouped controls, press/focus, staged entrance, Material polygon morphing, swipe rows and chat layout/motion. Modified for Iris settings, haptics, persistence and accessibility. | GPL-3.0; complete original license at `app/src/main/assets/licenses/Orion-Store-GPL-3.0.txt` | `presentation/components/orion/`, chat adaptations; see `docs/ORION_UI.md` |
| **Dicio** (Stypox, DicioTeam) https://github.com/DicioTeam/dicio-android, commit `3d1c1543` | Assistant/skill logic ported into `org.stypox.dicio.iris.*` (chat, language helpers, alarm/clock plans and related) | GPL-3.0 | `app/src/main/java/org/stypox/dicio/iris/` |
| paraphrase-multilingual-MiniLM-L12-v2 (sentence-transformers) https://huggingface.co/sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2 | Starting point of the Iris Brain (pruned to 6 layers and trained further, `nlu/brain/`) | Apache-2.0 | `app/src/main/assets/brain/` |
| ONNX Runtime 1.28.0 (Maven AAR) https://onnxruntime.ai | Runs the Iris Brain on the phone | MIT; third-party notices in the AAR | Gradle dependency |
| **iris-core** https://github.com/madebycli/iris-core | The Rust core: understanding, dialogue, timers, reminders, lists, notes, alarms, clock (`libiris_ffi.so`) | GPL-3.0-or-later (same author as Iris) | git submodule `core/` |
| JNA 5.17.0 https://github.com/java-native-access/jna | Loads the Rust core from Kotlin (used by the UniFFI bindings) | Apache-2.0 (dual-licensed Apache-2.0 / LGPL-2.1+; used under Apache-2.0) | Gradle dependency |
| UniFFI https://github.com/mozilla/uniffi-rs | Generates the Kotlin bindings of the Rust core and its runtime glue | MPL-2.0 | Rust crates in `libiris_ffi.so`, generated code |
| SQLite 3.46.0 https://sqlite.org | The file of the notes and lists that the core keeps (`workspace.db`); built from source into the core, independent of the SQLite of Android | public domain | `libiris_ffi.so` |
| Rust crates around it: rusqlite, libsqlite3-sys, unicode-normalization, uuid | Access to SQLite, comparing names, ids | MIT; (MIT OR Apache-2.0) AND Unicode-3.0 (unicode-normalization); Apache-2.0 OR MIT (uuid) | `libiris_ffi.so` |
| Rust crates of the core: serde, serde_json, regex (+ regex-automata, regex-syntax, aho-corasick, memchr), jiff, toml, once_cell, log and their dependencies | Data formats, patterns, time zones | MIT OR Apache-2.0, Unlicense OR MIT (aho-corasick, memchr, jiff), MIT, Unicode-3.0 (unicode-ident); the exact list is `core/Cargo.lock` | `libiris_ffi.so` |
| similar 3.3.0 (Armin Ronacher and contributors) https://github.com/mitsuhiko/similar | Compares two versions of a text (drafts, notes), with bstr (MIT OR Apache-2.0) | Apache-2.0 | crate `iris-store` of the core; not linked into `libiris_ffi.so` yet |

Tasks.org provider integration follows the public interface used by [Kvaesitso](https://github.com/MM2-0/Kvaesitso), GPL-3.0; reference commit `c4805f3f18d5bcf071c5287f81466efd79169b20`. Iris uses its own adapter, not the launcher UI. See `docs/TASKS_ORG.md`.

## Song recognition is NOT part of Iris
Iris recognises no songs itself (earlier builds embedded the SongRec/Audile fingerprint core, GPL-3.0-or-later, and a Shazam client; both were removed in build #89). The question "what song is this" starts the external
app Audile (https://github.com/AudileTeam/Audile, GPL-3.0-or-later), which does the listening. Its license and privacy terms belong to that app.

## Speech recognition and voice output
Iris includes no speech recogniser of its own. It uses Android's `SpeechRecognizer` API with the system
default or a specifically selected installed service (another app). Earlier builds embedded the Marmalade
STT module (MIT) with sherpa-onnx, Silero VAD and Smart Turn; it was removed, together with its models
and downloads.

Voice output uses Android's `TextToSpeech` API with the system default or a specifically selected
installed engine. Iris does not include its own TTS engine. External engines and their voice data
retain their own licenses and attribution requirements.

## Libraries (Apache-2.0 unless noted)
AndroidX (Compose, Material 3 and adaptive, Navigation, Lifecycle, WebKit, Security Crypto, Biometric), Kotlin and kotlinx
(serialization, collections-immutable), Dagger/Hilt, Coil, OkHttp, exp4j, MaterialKolor, Reorderable, KSP, jsoup (MIT), JetBrains Markdown,
ONNX Runtime (MIT), Material icons (Apache-2.0). LeakCanary is a debug-only dependency and is not part of release builds.
The complete list with versions is in the app under **Settings, About, Open source licenses**.

## Fonts
The app typeface is **Google Sans Flex** (`app/src/main/res/font/google_sans_flex.ttf`), licensed under the
SIL Open Font License 1.1 (full text: [`licenses/OFL-1.1.txt`](licenses/OFL-1.1.txt)). The font keeps its own license; it does not
extend to the app's code. See [`docs/licenses-notes/fonts.md`](docs/licenses-notes/fonts.md).

## Online services (optional, only after your consent)
Iris can talk to **Lumo** (Proton AG) through its web page, to **OpenRouter** with your own key, to **Venice AI** with your own API key and encrypted text requests, to an OpenAI-compatible server of your own,
to **WebUntis** (your own school account), to **Genius**, **Odesli** and **Lingva** (lyrics, song links, translation). These are services
with their own terms and privacy policies; Iris does not include or redistribute them, and nothing leaves the phone without your consent.

## Trademarks and independence
Iris is an independent project. It is not affiliated with, endorsed by or sponsored by Proton, WebUntis, OpenRouter, Genius, Odesli, Tasks.org,
AniList or any other project or company named here. Names and logos belong to their owners and are used only to say what Iris works with.

The optional Venice integration uses RustCrypto and Phala Network's `dcap-qvl`
(MIT) through the Rust core. Its dependencies and licenses are recorded in
`core/Cargo.lock` and `core/NOTICE.md`. No Venice SDK source is embedded.

## Copyright
Iris © 2026 madebycli and contributors, GPL-3.0. Code taken from the projects above keeps its original copyright and license headers.

## Not shipped on purpose
Vosk, TensorFlow Lite (wake word), Open JTalk (Japanese), the baked-in 50 MB Kitten voice, the Marmalade STT
module and its speech models, and the Readability4J/SLF4J reader dependencies.

## Ari (design reference for the Rust core)

The skill contract of `core/` — one trait per skill, a manifest with patterns and declared
capabilities, replies as data the frontend renders, one language file per skill — follows the
design of [Ari](https://github.com/ari-digital-assistant) by Keith Vassallo
(`ari-engine` and `ari-android`: GPL-3.0; `ari-skills`: Apache-2.0, skills MIT).
No Ari source code is included in Iris.
