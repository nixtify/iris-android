<div align="center">

<img src="docs/images/logo.png" width="112" alt="Iris logo"/>

# Iris

**A private, offline-first voice assistant for Android.**
Reminders, timers, lists and notes of its own. Weather, calendar, timetable and tasks from the apps you already use.
A small on-device network understands what you say; an online AI is optional and always your choice.

[![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-blue.svg)](LICENSE)
![Android 9+](https://img.shields.io/badge/Android-9%2B-3DDC84?logo=android&logoColor=white)
![Status: preview](https://img.shields.io/badge/status-preview-orange)
![Languages: English, German](https://img.shields.io/badge/languages-EN%20%7C%20DE-lightgrey)

</div>

> **Preview release.** Iris works and is used daily, but it has been tested on a small number of devices. Expect rough edges and please report them.

---

## A look at Iris

<table>
  <tr>
    <td align="center"><img src="docs/images/settings-hub.png" width="200"/><br/><sub>Settings hub</sub></td>
    <td align="center"><img src="docs/images/welcome.png" width="200"/><br/><sub>Welcome and setup</sub></td>
    <td align="center"><img src="docs/images/chat-cards.png" width="200"/><br/><sub>Chat: room and calendar cards</sub></td>
    <td align="center"><img src="docs/images/school-cards.png" width="200"/><br/><sub>Timetable, homework, exams</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/images/dark-reminder.png" width="200"/><br/><sub>Reminders</sub></td>
    <td align="center"><img src="docs/images/dark-timer.png" width="200"/><br/><sub>Timers</sub></td>
    <td align="center"><img src="docs/images/dark-list_item.png" width="200"/><br/><sub>Lists and notes</sub></td>
    <td align="center"><img src="docs/images/mic-opening.gif" width="200"/><br/><sub>Hold the microphone for shortcuts</sub></td>
  </tr>
</table>

<sub>Screenshots are rendered by the project's UI tests in the dark theme, with invented example data.</sub>

---

## What Iris does

| | |
|---|---|
| **Talk or type** | Speak to Iris or type. Built-in speech recognition (Marmalade STT, models are downloaded in the app) or any Android speech service; answers are read aloud with the Android text-to-speech engine you choose. Numbers, dates, times, room codes and abbreviations are spelled out for the voice. |
| **Understands you on the phone** | The *Iris Brain*, a 23 MB network, reads your sentence together with the state of the conversation and picks the function. Follow-ups such as "and tomorrow?" or "which room?" work. It runs offline. |
| **Your own organiser** | Reminders, timers, notes and named lists with check boxes, stored on the phone. Iris asks step by step when something is missing ("Which list?", "How long?"). Timer and reminder notifications come from Iris itself. |
| **School** | Timetable, next lesson, rooms, homework and exams from your own WebUntis account. |
| **Everyday skills** | Weather (through Breezy Weather), calendar, Tasks.org, calls, navigation, media controls, flashlight, calculator, app launching, unit conversion, song recognition through Audile. |
| **Online AI, optional** | Questions Iris cannot answer locally can go to Lumo (Proton), OpenRouter or an OpenAI-compatible server of your own, only after you agreed. Knowledge questions and follow-ups can be routed there automatically; both switches are in the settings. |
| **App icons** | Four launcher icons to choose from in Settings, Look and feel, among them *Arctic*: an outline-only icon without a background that follows the launcher's theme. An [Arcticons](https://arcticons.com)-style SVG of the logo is in [`docs/arcticons/iris.svg`](docs/arcticons/iris.svg). |
| **Material 3 Expressive** | Shape-morphing tiles, springy motion, tinted pages, a microphone with a shortcut arc. Many interface parts are adapted from [Orion Store](https://github.com/RookieEnough/Orion-Store). |

## Privacy

- Understanding, reminders, timers, notes and lists work **offline**. Nothing is sent anywhere unless you switch an online feature on.
- No account, no analytics, no ads, no tracking.
- Online features (AI, lyrics, translation, song links) are off until you give consent, and each names the service it talks to.
- Passwords and keys are kept in the Android Keystore. School and personal data stay on the phone.

## Get Iris

Preview builds are published as GitHub release assets, with checksums. They are signed with a temporary key: if the signature changes you have to back up your data and reinstall. Models and voices are downloaded inside the app and are not part of the repository.

## Build

Requirements: JDK 21, Android SDK (compileSdk 37), NDK 26.3.11579264 and CMake 3.22.1 for the speech module.

```bash
git submodule update --init --recursive      # pinned native sources of the speech module
./gradlew :app:testStableDebugUnitTest       # unit tests
./gradlew :app:assembleStablePerf            # optimised test build with full logs, debug-signed
```

UI render tests (they write the screenshots above) run with `-Piris.uiTests=true`. Build types: `debug`, `release`, `perf`.
The training pipeline of the Brain is in [`nlu/`](nlu/README.md); its architecture is described in [`docs/ARCHITECTURE_BRAIN.md`](docs/ARCHITECTURE_BRAIN.md).

## Documentation

[Architecture](docs/ARCHITECTURE.md) · [Brain](docs/ARCHITECTURE_BRAIN.md) · [Dialogue layer](docs/DIALOGUE.md) · [Native skills](docs/NATIVE_SKILLS.md) ·
[Tasks.org integration](docs/TASKS_ORG.md) · [Anime tracker interface](docs/TRACKER_CONTRACT.md) · [Orion adaptation map](docs/ORION_UI.md) ·
[Speech engines upstream](docs/UPSTREAM-MARMALADE.md) · [Contributing](docs/CONTRIBUTING.md)

## Built on the work of others

Iris is free software and exists because of these projects. Each keeps its own license and copyright; the complete list with versions, license texts and the exact parts used is in [`NOTICE.md`](NOTICE.md), [`licenses/`](licenses/) and in the app under **Settings, About**.

| Project | Used for | License |
|---|---|---|
| [AniSync](https://github.com/Marco-9456/AniSync) by Marco-9456 | App shell: Material 3 Expressive UI, theming, navigation, settings structure (modified, media features removed) | GPL-3.0 |
| [Orion Store](https://github.com/RookieEnough/Orion-Store) by RookieEnough and contributors | Adapted interface parts: settings hub, page heroes, grouped controls, motion, swipe rows, chat layout | GPL-3.0 |
| [Dicio](https://github.com/DicioTeam/dicio-android) by Stypox and the Dicio team | Assistant logic ported into Iris (chat, language helpers, alarm and clock plans) | GPL-3.0 |
| [Kvaesitso](https://github.com/MM2-0/Kvaesitso) | Reference for the Tasks.org provider interface (Iris has its own adapter) | GPL-3.0 |
| [Marmalade STT](https://github.com/maxwhipw/marmalade-stt-android) | Built-in speech recognition module | MIT |
| [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx), [Silero VAD](https://github.com/snakers4/silero-vad), [Smart Turn](https://github.com/pipecat-ai/smart-turn) and the other native parts of Marmalade | Speech engine, voice detection, end-of-turn detection | Apache-2.0, MIT, BSD-2-Clause and others, see [`licenses/`](licenses/) |
| [ONNX Runtime](https://onnxruntime.ai) | Runs the Brain on the phone | MIT |
| [paraphrase-multilingual-MiniLM-L12-v2](https://huggingface.co/sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2) | Starting point of the Brain (pruned to 6 layers, trained further) | Apache-2.0 |
| [Google Sans Flex](https://github.com/googlefonts/googlesansflex) | App typeface | OFL-1.1 |
| Jetpack Compose, Material 3, Navigation, Hilt, Coil, OkHttp, kotlinx, MaterialKolor, Reorderable, jsoup, exp4j and more | Libraries | Apache-2.0 / MIT, see **Settings, About, Open source licenses** |

**Works with (separate apps and services, not included):** [Audile](https://github.com/AudileTeam/Audile) (song recognition, GPL-3.0-or-later), [Breezy Weather](https://github.com/breezy-weather/breezy-weather) (weather, LGPL-3.0), [Tasks.org](https://github.com/tasks/tasks) (tasks, GPL-3.0), [WebUntis](https://www.webuntis.com), [Lumo by Proton](https://lumo.proton.me), [OpenRouter](https://openrouter.ai), Genius, Odesli and Lingva (online features, only after your consent).

## License

Iris is licensed under the **GNU General Public License v3.0**, see [`LICENSE`](LICENSE). It is a combined work of GPL-3.0 and GPL-compatible parts; the source of every build is this repository at the commit it was built from.

Iris is an independent project and is not affiliated with, endorsed by or sponsored by any project or company named above. Names and logos belong to their owners.
