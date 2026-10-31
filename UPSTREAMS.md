# Quellherkunft und Lizenzen

Die Ordner enthalten vendorte Quellsnapshots; dies sind keine auf GitHub separat erzeugten Fork-Repositories. Upstream-Lizenzdateien, Copyrights, Notices und Testwerkzeuge bleiben in den jeweiligen Bäumen erhalten.

| Projekt | Commit | Verwendung |
| --- | --- | --- |
| https://github.com/DicioTeam/dicio-android | 3d1c15434f1cae94670dead51cfb127bb4f16705 | Dicio-Basis plus Integrationsänderungen in dicio/ |
| https://github.com/maxwhipw/marmalade-stt-android | c51648c0fe7cca8f92a7300809efd1c0a51261ce | Ausgangsquellen in marmalade-stt/, modifizierter Kotlin-Snapshot in dicio/marmalade-stt/ |
| https://github.com/maxwhipw/marmalade-tts-android | cac6fc7397543230523108609c1b3337027dd251 | Ausgangsquellen in marmalade-tts/, modifizierter Kotlin-Snapshot in dicio/marmalade-tts/ |

Dicio ist GPL-3.0-lizenziert. Marmalade-Quellcode ist MIT; die TTS-APK wird durch eingebautes espeak-ng als GPL-3.0-or-later-Gesamtwerk vertrieben. Das kombinierte Werk muss entsprechend GPL-konform bereitgestellt werden. Modell-/Stimmenlizenzen sind separat zu beachten. MediaPipe/ONNX/native Abhängigkeiten besitzen weitere eigene Lizenzen. Siehe die LICENSE/NOTICE/NOTICE.md/LICENSES-Dateien der Quellbäume. Dies ersetzt keine vollständige abschließende Lizenzprüfung.

Die STT-Submodule wurden vor dem Snapshot auf ihre gepinnten Versionen ausgecheckt; die Quellen sind als Dateien enthalten. Die folgende Datei dokumentiert ihre tatsächlich verwendeten Commits: SUBMODULE_COMMITS.txt.
