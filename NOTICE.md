# NOTICE: based on, third-party code, licenses

**Iris is free software under the GNU General Public License v3.0** (see [`LICENSE`](LICENSE)). It is a
combined work. This file lists what it is based on and under which terms each part is used. It is
informational; the binding texts are the licenses themselves (full texts in [`licenses/`](licenses/),
per-component notes in [`docs/licenses-notes/`](docs/licenses-notes/)). It is not a legal opinion.

## Why the whole app is GPL-3.0
- The app shell (UI) is derived from AniSync, **GPL-3.0**.
- Assistant logic ported from Dicio is **GPL-3.0**.
- The song-recognition fingerprint core (SongRec/Audile) is **GPL-3.0-or-later**.
- Everything else linked in is GPL-compatible (MIT, BSD, Apache-2.0, MPL-2.0, Unicode license).

**Source offer (GPL-3.0 section 6):** the complete corresponding source of every APK is this repository
(`https://github.com/madebycli/Iris`) at the tagged/branch commit it was built from.. Whoever receives an APK must be able to get that source. If this repository
is private, you must provide the source to recipients on request.

## Projects Iris is based on

| Project | What Iris uses | License | Where |
|---|---|---|---|
| **AniSync** (Marco-9456) https://github.com/Marco-9456/AniSync, upstream commit `0547dad` | The whole app shell: Material 3 Expressive UI components, theming, navigation and motion, settings structure, build setup. Iris is a modified version; AniList/media features were removed. | GPL-3.0 | everything under `app/`; see `UPSTREAM.md` |
| **Dicio** (Stypox, DicioTeam) https://github.com/DicioTeam/dicio-android, commit `3d1c1543` | Assistant/skill logic ported into `org.stypox.dicio.iris.*` (chat, language helpers, alarm/clock plans and related) | GPL-3.0 | `app/src/main/java/org/stypox/dicio/iris/` |
| Audile / SongRec fingerprint core https://github.com/AudileTeam/Audile commit `ad381a12` (from SongRec https://github.com/marin-m/SongRec tag 0.7.3) | Song-recognition fingerprinting (`libsongrecfp`), Rust source in `third_party/audile-songrecfp/`, prebuilt arm64 library in `app/src/main/jniLibs/` (rebuild with `tools/build-songrecfp.sh`). Only the fingerprint core, no Audile app code. | GPL-3.0-or-later | `third_party/audile-songrecfp/` |
| paraphrase-multilingual-MiniLM-L12-v2 (sentence-transformers) https://huggingface.co/sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2 | Starting point of the Iris Brain (pruned to 6 layers and trained further, `nlu/brain/`) | Apache-2.0 | `app/src/main/assets/brain/` |
| ONNX Runtime 1.28.0 (Maven AAR) https://onnxruntime.ai | Runs the Iris Brain on the phone | MIT; third-party notices in the AAR | Gradle dependency |

Tasks.org provider integration follows the public interface used by [Kvaesitso](https://github.com/MM2-0/Kvaesitso), GPL-3.0; reference commit `c4805f3f18d5bcf071c5287f81466efd79169b20`. Iris uses its own adapter, not the launcher UI. See `docs/TASKS_ORG.md`.

## Speech recognition and voice output are NOT part of Iris
Iris contains no speech engine. Recognition goes through Android's `SpeechRecognizer` API and voice output through Android's `TextToSpeech` API, to whatever services are installed on the phone and chosen in Settings
(for example Marmalade STT/TTS, https://github.com/maxwhipw/marmalade-stt-android and https://github.com/maxwhipw/marmalade-tts-android, MIT; or the phone's own). Their models, licenses and attribution
requirements belong to those apps. (Earlier builds up to #85 embedded Marmalade's engine modules; they were removed in build #86 to shrink the APK and to avoid maintaining them.)

## Libraries (Apache-2.0 unless noted)
AndroidX (Compose, Material 3, Navigation, Lifecycle, DataStore, Room, Media), Kotlin and kotlinx
(coroutines, serialization), Dagger/Hilt, Coil, exp4j, Apache Commons Compress, jsoup (MIT), Material icons
(Apache-2.0). Fonts shipped with AniSync keep their own licenses (see their repository).

## Not shipped on purpose
Vosk, TensorFlow Lite (wake word), Open JTalk (Japanese), the baked-in 50 MB Kitten voice, Marmalade's own UI
and the Readability4J/SLF4J reader dependencies.
