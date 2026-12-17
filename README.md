<div align="center">

<img src="docs/images/logo.png" width="112" alt="Iris logo"/>

# Iris

**A private, offline-first voice assistant for Android.**
Reminders, timers, lists and notes of its own. Weather, calendar, timetable and tasks from the apps you already use.
A small on-device network understands what you say; an online AI is optional and always your choice.

[![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-blue.svg)](LICENSE)
![Android 9+](https://img.shields.io/badge/Android-9%2B-3DDC84?logo=android&logoColor=white)
![Version 1.0.0](https://img.shields.io/badge/version-1.0.0-brightgreen)
![Languages: English, German](https://img.shields.io/badge/languages-EN%20%7C%20DE-lightgrey)

</div>

> **Version 1.0.0.** Iris is used daily, but it has been tested on a small number of devices. Please report what goes wrong, with the sentence you said.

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
| **A Rust core** | Timers, reminders, lists, notes, alarms and the clock are understood and carried out by [iris-core](https://github.com/madebycli/iris-core), written in Rust and tested with hundreds of conversations. Undo, "say that again" and cancelling in any words work everywhere. |
| **Understands you on the phone** | The *Iris Brain*, a 23 MB network, reads your sentence together with the state of the conversation and picks the function. Follow-ups such as "and tomorrow?" or "which room?" work. It runs offline. |
| **Your own organiser** | Reminders, timers, notes and named lists with check boxes, stored on the phone. Iris asks step by step when something is missing ("Which list?", "How long?"). Timer and reminder notifications come from Iris itself. |
| **School** | Timetable, next lesson, rooms, homework and exams from your own WebUntis account. |
| **Everyday skills** | Weather (through Breezy Weather), calendar, Tasks.org, calls, navigation, media controls, flashlight, calculator, app launching, unit conversion, song recognition through Audile. |
| **Online AI, optional** | Questions Iris cannot answer locally can go to Lumo (Proton), OpenRouter, [Venice AI](docs/VENICE_E2EE.md) (client-side E2EE, or private and anonymized models with a choice of thinking level), or an OpenAI-compatible server of your own, only after you agreed. Knowledge questions and follow-ups can be routed there automatically; both switches are in the settings. |
| **App icons** | Four launcher icons to choose from in Settings, Look and feel, among them *Arctic*: an outline-only icon without a background that follows the launcher's theme. An [Arcticons](https://arcticons.com)-style SVG of the logo is in [`docs/arcticons/iris.svg`](docs/arcticons/iris.svg). |
| **Material 3 Expressive** | Shape-morphing tiles, springy motion, tinted pages, a microphone with a shortcut arc. Many interface parts are adapted from [Orion Store](https://github.com/RookieEnough/Orion-Store). |

## Privacy

- Understanding, reminders, timers, notes and lists work **offline**. Nothing is sent anywhere unless you switch an online feature on.
- No account, no analytics, no ads, no tracking.
- Online features (AI, lyrics, translation, song links) are off until you give consent, and each names the service it talks to.
- Passwords and keys are kept in the Android Keystore. School and personal data stay on the phone.

## Get Iris

Download the APK from the [latest release](https://github.com/madebycli/iris-android/releases/latest) and check it against `SHA256SUMS.txt`. Releases are built by GitHub Actions from the tagged commit, one APK per ABI plus a universal APK. Speech models and voices are downloaded inside the app.

## Build

Requirements: JDK 21, Android SDK (compileSdk 37), NDK 26.3.11579264 and CMake 3.22.1, and Rust with the Android target and cargo-ndk for the core.

```bash
git submodule update --init --recursive      # the Rust core (core/) and the speech module's native sources
rustup target add aarch64-linux-android
cargo install cargo-ndk --version '^4'
./gradlew :app:testStableDebugUnitTest       # unit tests
./gradlew :app:assembleStablePerf -Piris.abis=arm64-v8a   # optimised test build, debug-signed
```

Gradle builds the core before the app. `cd core && cargo test` runs the core's own tests without Android.
UI and end-to-end tests run with `-Piris.uiTests=true`; they go through the core, which answers every sentence first. Build types: `debug`, `release`, `perf`.
Releases are started by hand: the workflow `release.yml` builds signed APKs (arm64-v8a, armeabi-v7a, x86_64, x86, universal) and publishes them as a pre-release (`channel=preview`) or a release (`channel=stable`). Pull requests run `ci.yml` (unit tests). The Pixel test APK workflow (`iris-test.yml`) is manual too.
The training pipeline of the Brain is in [`nlu/`](nlu/README.md); its architecture is described in [`docs/ARCHITECTURE_BRAIN.md`](docs/ARCHITECTURE_BRAIN.md).

## Documentation

[Rust core](docs/ARCHITECTURE_CORE.md) · [Direction: tools, modules, skills](https://github.com/madebycli/iris-core/blob/main/docs/adr/0007-tools-modules-skills.md) · [Brain](docs/ARCHITECTURE_BRAIN.md) · [Dialogue layer](docs/DIALOGUE.md) · [Native skills](docs/NATIVE_SKILLS.md) ·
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
| [UniFFI](https://github.com/mozilla/uniffi-rs), [JNA](https://github.com/java-native-access/jna) and the Rust crates of the core (serde, regex, jiff, toml) | Linking the Rust core into the app | MPL-2.0, Apache-2.0, MIT / Apache-2.0 |
| [Ari](https://github.com/ari-digital-assistant) by Keith Vassallo | Design reference for the core's skill contract (no code taken) | GPL-3.0 / Apache-2.0 |
| [paraphrase-multilingual-MiniLM-L12-v2](https://huggingface.co/sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2) | Starting point of the Brain (pruned to 6 layers, trained further) | Apache-2.0 |
| [Google Sans Flex](https://github.com/googlefonts/googlesans-flex) | App typeface | OFL-1.1 |
| Jetpack Compose, Material 3, Navigation, Hilt, Coil, OkHttp, kotlinx, MaterialKolor, Reorderable, jsoup, exp4j and more | Libraries | Apache-2.0 / MIT, see **Settings, About, Open source licenses** |

**Works with (separate apps and services, not included):** [Audile](https://github.com/AudileTeam/Audile) (song recognition, GPL-3.0-or-later), [Breezy Weather](https://github.com/breezy-weather/breezy-weather) (weather, LGPL-3.0), [Tasks.org](https://github.com/tasks/tasks) (tasks, GPL-3.0), [WebUntis](https://www.webuntis.com), [Lumo by Proton](https://lumo.proton.me), [OpenRouter](https://openrouter.ai), Genius, Odesli and Lingva (online features, only after your consent).

## License

Iris is licensed under the **GNU General Public License v3.0**, see [`LICENSE`](LICENSE). It is a combined work of GPL-3.0 and GPL-compatible parts; the source of every build is this repository at the commit it was built from.

Iris is an independent project and is not affiliated with, endorsed by or sponsored by any project or company named above. Names and logos belong to their owners.
