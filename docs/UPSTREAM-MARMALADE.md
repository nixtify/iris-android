# Marmalade engines in Iris: how they stay updatable

Iris uses the speech engines of two upstream projects (MIT), as two small library modules:

| module | upstream | snapshot commit |
|---|---|---|
| `marmalade-stt` | https://github.com/maxwhipw/marmalade-stt-android | `c51648c0fe7cca8f92a7300809efd1c0a51261ce` |
| `marmalade-tts` | https://github.com/maxwhipw/marmalade-tts-android | `cac6fc7397543230523108609c1b3337027dd251` |

Native sources are pinned git submodules (see `.gitmodules`: sherpa-onnx and its dependencies for STT,
espeak-ng for TTS), the same commits upstream pins. They are not copied into this repo.

## What is ported, what is not
Only engine packages move (speech/recognition, model catalog + installer, TTS engines, synthesis, audio,
phonemizer, text preprocessing, settings stores, download services). **No Marmalade UI**, IME, system
recognition service, reader or onboarding is ported: Iris builds its own screens from AniSync components
on top of these modules.

Not shipped on purpose (size): the baked 50 MB default voice ("kitten-direct" seed, voices are downloaded),
the Japanese frontend (Open JTalk, `libopenjtalk-jni.so`), Vosk, TFLite (wake word).

## Keeping them near upstream (not a hard fork)
- Ported files stay byte-identical to upstream except for a few small, marked (`Iris:`) edits. Those edits
  are stored as patch files in `marmalade-<x>/iris-patches/`.
- To update: check out the new upstream commit somewhere, then
  `tools/marmalade-sync.sh pull stt /path/to/marmalade-stt-android` (and `tts`). It re-copies the engine
  packages and re-applies the Iris patches. A patch that no longer applies is reported; fix it by hand,
  then run `tools/marmalade-sync.sh diff <x> <checkout>` to regenerate the patch files.
- Then bump the commit in the table above, update the submodule pins if upstream moved them, build, and test
  speech recognition and voice output on a device (English and German) before merging.
- Files that exist only in Iris (not upstream): `marmalade-stt/.../benchmark/Wav16k.kt` (extracted from
  upstream's SpeedBench.kt), `res/values*/strings*.xml` copies, the module `build.gradle.kts`, the trimmed
  `cpp/CMakeLists.txt`. `pull` does not touch them.

## Not verified yet
Kotlin of both modules compiles. The native libraries and the engines have not been run on a device in this
rebuild; nothing is wired into the app yet.

## Iris patch: StartPolicy (short replies)

`marmalade-tts/.../playback/StartPolicy.kt`: replies up to 20 s of played audio are rendered completely before playback
starts (avoids silent gaps / half words when a middle sentence renders slowly). Regenerate `iris-patches/` with
`tools/marmalade-sync.sh diff tts <checkout>` after the next upstream pull. Not yet confirmed on a device.
