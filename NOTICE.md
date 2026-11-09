# NOTICE: based on, third-party code, licenses

**Iris is free software under the GNU General Public License v3.0** (see [`LICENSE`](LICENSE)). It is a
combined work. This file lists what it is based on and under which terms each part is used. It is
informational; the binding texts are the licenses themselves (full texts in [`licenses/`](licenses/),
per-component notes in [`docs/licenses-notes/`](docs/licenses-notes/)). It is not a legal opinion.

## Why the whole app is GPL-3.0
- The app shell (UI) is derived from AniSync, **GPL-3.0**.
- Assistant logic ported from Dicio is **GPL-3.0**.
- The TTS engine module compiles in **espeak-ng (GPL-3.0-or-later)**, so the distributed APK as a whole is
  distributed under the GPL.
- Everything else linked in is GPL-compatible (MIT, BSD, Apache-2.0, MPL-2.0, Unicode license).

**Source offer (GPL-3.0 section 6):** the complete corresponding source of every APK is this repository
(`https://github.com/madebycli/Iris`) at the tagged/branch commit it was built from, plus the pinned git
submodules listed in `.gitmodules`. Whoever receives an APK must be able to get that source. If this repository
is private, you must provide the source to recipients on request.

## Projects Iris is based on

| Project | What Iris uses | License | Where |
|---|---|---|---|
| **AniSync** (Marco-9456) https://github.com/Marco-9456/AniSync, upstream commit `0547dad` | The whole app shell: Material 3 Expressive UI components, theming, navigation and motion, settings structure, build setup. Iris is a modified version; AniList/media features were removed. | GPL-3.0 | everything outside the modules below; see `UPSTREAM.md` |
| **Dicio** (Stypox, DicioTeam) https://github.com/DicioTeam/dicio-android, commit `3d1c1543` | Assistant/skill logic ported into `org.stypox.dicio.iris.*` (chat, NLU helpers, alarm/clock plans and related), Dicio's skill framework concepts | GPL-3.0 | `app/src/main/java/org/stypox/dicio/iris/` |
| **Marmalade STT** (maxwhipw) https://github.com/maxwhipw/marmalade-stt-android, commit `c51648c0` | Speech-recognition engine code | MIT | `marmalade-stt/` (see `docs/UPSTREAM-MARMALADE.md`) |
| **Marmalade TTS** (maxwhipw) https://github.com/maxwhipw/marmalade-tts-android, commit `cac6fc73` | Text-to-speech engine code | MIT (binary GPL-3.0-or-later because of espeak-ng) | `marmalade-tts/` |
| Audile / SongRec fingerprint core https://github.com/AudileTeam/Audile commit `ad381a12` (from SongRec https://github.com/marin-m/SongRec tag 0.7.3) | Song-recognition fingerprinting (`libsongrecfp`), Rust source in `third_party/audile-songrecfp/`, prebuilt arm64 library in `app/src/main/jniLibs/` (rebuild with `tools/build-songrecfp.sh`). Only the fingerprint core, no Audile app code. The Shazam network protocol is unofficial and may be refused. | GPL-3.0-or-later | `third_party/audile-songrecfp/` |

Modifications to Marmalade code are kept small and marked `Iris:`; they are stored as patch files in
`marmalade-*/iris-patches/`. Original copyright notices and license files are retained
(`licenses/MIT-marmalade-stt.txt`, `licenses/MIT-marmalade-tts.txt`).

Tasks.org provider integration follows the public interface used by [Kvaesitso](https://github.com/MM2-0/Kvaesitso), GPL-3.0; reference commit `c4805f3f18d5bcf071c5287f81466efd79169b20`. Iris uses its own adapter, not the launcher UI. See `docs/TASKS_ORG.md`.

## Native libraries built from source (pinned git submodules)

| Component | License |
|---|---|
| sherpa-onnx v1.13.8 (k2-fsa, Xiaomi), built with TTS off, plus the patches in `marmalade-stt/third_party/patches/` | Apache-2.0 |
| kaldi-native-fbank, kaldi-decoder, kaldifst, openfst, simple-sentencepiece | Apache-2.0 |
| darts-clone (inside simple-sentencepiece) | BSD-2-Clause |
| KISS FFT | BSD-3-Clause |
| Eigen | **MPL-2.0** (file-level copyleft; source: https://gitlab.com/libeigen/eigen) |
| nlohmann/json | MIT |
| espeak-ng (commit `96f0dbfb`) + its Unicode character tables | **GPL-3.0-or-later**; Unicode-DFS-2016 |
| ONNX Runtime 1.28.0 (Maven AAR) and its bundled third-party libraries | MIT; per-entry notices in `licenses/onnxruntime-third-party-notices.txt` (incl. MPL-2.0 Eigen) |
| LLVM libc++ (Android NDK, statically linked) | Apache-2.0 WITH LLVM-exception |

## Models and data
Shipped in the app (STT module): Silero VAD (MIT), Pipecat Smart Turn v3.2 (BSD-2-Clause, fine-tuned from
OpenAI Whisper Tiny, MIT), the Marmalade Granite formatter model (MIT) and a speed-calibration clip made for
that project (MIT). Language-detection table (MIT).

**Downloaded by the user, not shipped in the APK:** speech and voice models. Their licenses apply when you
download them, and several require attribution (for example NVIDIA Parakeet and canary, Moondream Parakeet
Ultra: CC-BY-4.0; Kokoro, Kitten, Whisper, Qwen3-ASR: Apache-2.0 or MIT; some voice packs have custom
attribution terms). The full list with holders is in `docs/licenses-notes/` and in the upstream NOTICE files
of Marmalade STT/TTS. The app must show these notices to the user before a download and in an About screen;
**that About screen is not built yet** (planned, see `docs/PORT_PLAN.md`).

## Libraries (Apache-2.0 unless noted)
AndroidX (Compose, Material 3, Navigation, Lifecycle, DataStore, Room, Media), Kotlin and kotlinx
(coroutines, serialization), Dagger/Hilt, Coil, exp4j, Apache Commons Compress, jsoup (MIT), Material icons
(Apache-2.0). Fonts shipped with AniSync keep their own licenses (see their repository).

## Not shipped on purpose
Vosk, TensorFlow Lite (wake word), Open JTalk (Japanese), the baked-in 50 MB Kitten voice, Marmalade's own UI
and the Readability4J/SLF4J reader dependencies.

## Kai remote backend reference
Remote provider endpoint metadata and text API request formats in `provider/CloudCatalog.kt` and
`RemoteProtocol.kt` are adapted from Simon Schubert's Kai (Apache-2.0), snapshot
`a055ad416a41911d64cc17de6cd53a494c07765d`: https://github.com/SimonSchubert/Kai.
Full license: `licenses/Apache-2.0-Kai.txt`. Iris modifications: Android/OkHttp adapters,
provider-isolated encrypted settings and local proposal validation. No Kai UI, local inference,
LocalAI, agent, MCP, automation or background service is included.
