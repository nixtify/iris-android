# Quellherkunft und Lizenzen

Die Ordner enthalten vendorte Quellsnapshots; dies sind keine auf GitHub separat erzeugten Fork-Repositories. Upstream-Lizenzdateien, Copyrights, Notices und Testwerkzeuge bleiben in den jeweiligen Bäumen erhalten.

| Projekt | Commit | Verwendung |
| --- | --- | --- |
| https://github.com/DicioTeam/dicio-android | 3d1c15434f1cae94670dead51cfb127bb4f16705 | Dicio-Basis plus Integrationsänderungen in dicio/ |
| https://github.com/maxwhipw/marmalade-stt-android | c51648c0fe7cca8f92a7300809efd1c0a51261ce | Ausgangsquellen in marmalade-stt/, modifizierter Kotlin-Snapshot in dicio/marmalade-stt/ |
| https://github.com/maxwhipw/marmalade-tts-android | cac6fc7397543230523108609c1b3337027dd251 | Ausgangsquellen in marmalade-tts/, modifizierter Kotlin-Snapshot in dicio/marmalade-tts/ |

Dicio ist GPL-3.0-lizenziert. Marmalade-Quellcode ist MIT; die TTS-APK wird durch eingebautes espeak-ng als GPL-3.0-or-later-Gesamtwerk vertrieben. Das kombinierte Werk muss entsprechend GPL-konform bereitgestellt werden. Modell-/Stimmenlizenzen sind separat zu beachten. MediaPipe/ONNX/native Abhängigkeiten besitzen weitere eigene Lizenzen. Siehe die LICENSE/NOTICE/NOTICE.md/LICENSES-Dateien der Quellbäume. Dies ersetzt keine vollständige abschließende Lizenzprüfung.

Die STT-Submodule wurden vor dem Snapshot auf ihre gepinnten Versionen ausgecheckt; die Quellen sind als Dateien enthalten. Die folgende Datei dokumentiert ihre tatsächlich verwendeten Commits: SUBMODULE_COMMITS.txt.

## Audile / SongRec fingerprint core

Only `third_party/audile-songrecfp` is reused from AudileTeam/Audile
ad381a1217c1fbd0af11645f92954cf114b1b3ae (GPL-3.0-or-later). It derives from SongRec
5afbf7361fcd72a3edaaeed24dc0ea150fd79385. Source, license, Cargo.lock and Iris patch note
are retained. Source-built arm64 library; no separate app/boot service or proprietary
Shazam SDK is bundled. License is also shipped as an offline app asset.
See `docs/MUSIC_RECOGNITION.md` for third-party service conditions and data flow.

Iris bundles the Rust runtime and license notices for all36 Cargo.lock registry dependencies,
including Unicode-3.0 data. Archives checked against lockfile SHA-256; source attribution and original
license texts are in `assets/iris_licenses/rust-dependencies.txt`, offline under About. Reproduce with
`python3 tools/dev/collect-rust-notices.py`. For workspace crates omitting packaged license files,
immutable upstream VCS commits are used. Audited RealFFT3.5.0 declares MIT without a license file;
its Cargo authors and the standard SPDX-MIT text are retained explicitly as such, not invented as an
upstream file. Rust1.95.0 runtime source/licenses: `https://github.com/rust-lang/rust/tree/1.95.0`.

## Direct Lumo integration (03.11.2026)

The optional adapter loads the original Proton Lumo web application. Iris implements the public-source
native-composer and LumoConnectors client-tool interfaces; no Proton frontend is bundled or forked.
References pinned at ProtonMail/WebClients91a97d5abcf04bde6f164df4a576924fd2cd5b9b. Own bridge code
remains GPL-3.0. AndroidX WebKit1.14.0 is Apache-2.0; attribution/license in the offline About screen.
No external middleware, no Early-Access-API client or API-key generator. Service terms and observed
capability limits: docs/LUMO_INTEGRATION.md. Developer tracker and browser-wrapper projects are research
references, not code included in Iris. No changes to AI Usage/Kiyori repositories.
