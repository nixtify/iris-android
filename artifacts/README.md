# Aktueller öffentlicher Download: Sprachaktionen und Musik

[**Iris-Test-APK auf GitHub**](https://github.com/madebycli/Iris/releases/tag/iris-test-7-31e248f9) · [APK-Datei](https://github.com/madebycli/Iris/releases/download/iris-test-7-31e248f9/iris-test-arm64.apk)

App-Commit `31e248f9eb23b59e9fdfb186a46c2d9b0e4f44eb`, Branch `codex/iris-shortcuts-music`, [PR #6](https://github.com/madebycli/Iris/pull/6),
Basis `codex/iris-dialogue-expansion`, ursprünglich `claude/iris-llm-first`; main unverändert.
[GitHub-Testrelease](https://github.com/madebycli/Iris/releases/tag/iris-test-7-31e248f9) · [APK](https://github.com/madebycli/Iris/releases/download/iris-test-7-31e248f9/iris-test-arm64.apk) · [CI](https://github.com/madebycli/Iris/actions/runs/41550682480).
SHA-256 `07f033639b0a55e5eb32c09b24869a8c521565bbe3cb7749d79dab5cccaf361b`, 218145004 Bytes, ARM64, minSdk28/targetSdk36, Paket `app.iris.assistant.debug`.

**679 JVM-Tests, 0 Fehler, 0 übersprungen**; APK-Gesamtbuild und AndroidTest-Kotlin erfolgreich.
Host-ICU: 78 echte Muster/5 Unicodefälle plus negative Kontrolle, 1 deterministischer Rust-Hosttest,
JNI-ARM64/API28 kompiliert (neue Bibliothek: LOAD-Ausrichtung 0x4000), APK-Signatur/16-KB-ZIP geprüft.
Alle sechs öffentlichen Release-Assets vollständig gelesen, Größen/GitHub-Digests/SHA256SUMS geprüft.
**Kein Pixel-/Android-Gerätetest**: AndroidTest nur kompiliert, JNI nicht auf einem Gerät aufgerufen.
Ein tatsächlicher HTTP-Protokolltest mit synthetischem Signal liefert 200 und keine Treffer; kein echter
Song-/Mikrofonerfolg. 36 Cargo-Registry-Archive anhand Lockfile-Hash auf Lizenztexte geprüft.

Keine Binärdateien/Schlüssel im Git. Details: [Prüfbericht](../reports/SHORTCUTS_MUSIC_VERIFICATION.md),
[Installation](../docs/GITHUB_DOWNLOAD.md), [Testanleitung](../TESTANLEITUNG.md).
CI-Signatur kann von älteren Test-Apps abweichen; Daten/Modelle vor nötiger Neuinstallation sichern.

Nachfolgende Downloads und Hashes sind ausschließlich historisch.

# Aktueller öffentlicher GitHub-Download

[**Iris-Test-APK herunterladen**](https://github.com/madebycli/Iris/releases/download/iris-test-2-a6a6a866/iris-test-arm64.apk) · [Release öffnen](https://github.com/madebycli/Iris/releases/tag/iris-test-2-a6a6a866)

Kurze Iris-Einrichtung (maximal sieben Seiten), relevante Settings und Hilt-/ICU-Absturzkorrekturen.
**531 Unit-Tests grün**, AndroidTest-Kotlin kompiliert, APK-Build/Signatur/ZIP-Ausrichtung geprüft.
Native Host-ICU: 38 echte Muster, fünf Unicode-Fälle; keine Pixel-Gerätetests.
Datei `iris-test-arm64.apk`, 216762955 Bytes, ARM64, minSdk28, Paket `app.iris.assistant.debug`.
SHA-256: `24750e48f0cd3618288ca7a0d88f0bf2765953a4f070e989d3896eea481dfac8`. Öffentlichen Download vollständig gelesen und Hash/Byteanzahl verifiziert.
CI-Debugsignatur; eine abweichende bisherige Signatur kann eine Neuinstallation erfordern, die
App-Daten löscht. [Download/Installation](../docs/GITHUB_DOWNLOAD.md), [Prüfbericht](../reports/ESSENTIAL_SETUP_VERIFICATION.md).

APK/Schlüssel nicht im Git-Commit. Folgende Abschnitte sind ältere lokale Builds mit anderen Signaturen/Hashes.

# Aktuell: Stundenwetter und Sprach-/UI-Politur (02.11.2026)

`iris-weather-polish-debug.apk` · 216664651 Bytes · ARM64 · minSdk28 / targetSdk36.
Lokal: `/workspace/iris-weather-polish-debug.apk`.
SHA-256: `e45c09959d463fda080a5bd3f942ee22c87d967ba409113fa5298f86c9246956`.
Paket `app.iris.assistant.debug`, `4.2-debug` / Code19, Debug-Signatur v2.
528 Unit-Tests bestanden, APK-Build und AndroidTest-Kotlin erfolgreich, Signatur und 16-KB-ZIP-Ausrichtung geprüft.
**Keine Gerätetests.** Details: `reports/WEATHER_POLISH_VERIFICATION.md`, Anleitung `TESTANLEITUNG.md`.
APK/Schlüssel nicht neu eingecheckt. Vorherige bereitgestellte APKs bleiben unverändert.
Direkte GitHub-Release-Uploads waren in dieser Umgebung mit HTTP401 blockiert; Code/Prüfberichte
werden im bestehenden Draft-PR #2 aktualisiert. Folgende Abschnitte beschreiben ältere Fassungen.

# Aktuell: natürliche Wetterformulierungen (02.11.2026)

`iris-natural-phrases-debug.apk` · 216582731 Bytes · ARM64 · minSdk28 / targetSdk36.
Lokal: `/workspace/iris-natural-phrases-debug.apk`, ohne APK-/Schlüssel-Commit.
SHA-256: `a18ab342abb3f9ff83ae8cebc1b4cb92ddba05e80806401d4983243e13bde552`.
Paket/Version weiterhin `app.iris.assistant.debug`, `4.2-debug` / Code19; Debug-Signatur v2 geprüft.
479 Unit-Tests grün, APK-Build erfolgreich; Signatur und 16-KB-ZIP-Ausrichtung geprüft. Keine Gerätetests.
Ergänzt die vorherige gemeinsame Oberfläche um Satzteil-/Ortsbezüge und Rückfragen bei Uhrzeitalternativen.
Beispiel: „Ich bin gerade in Köln kannst du mir sagen wie das Wetter morgen hier wird“.
Kein allgemeiner Fuzzy-Matcher. Siehe `reports/NATURAL_PHRASES_VERIFICATION.md`.
Vorherige lokal bereitgestellte APK bleibt unverändert; folgende Abschnitte sind ältere Stände.

# Aktuelle Test-APK: gemeinsame Sprachoberfläche (02.11.2026)

`iris-unified-voice-ui-debug.apk` · 219,224,154 Bytes · ARM64 · minSdk 28 / targetSdk 36.
Paket `app.iris.assistant.debug`, Version `4.2-debug` / Code 19, Debug-Signatur (v2).
SHA-256: `45a76286eefbf999ec5dd4f8d2ac8b7371296cf563f8fbcfceff741ffead4ef2`.

APK nicht eingecheckt. GitHub-Release-Upload versucht, vom Upload-Endpunkt mit HTTP 401 abgewiesen; keine Release veröffentlicht. Quellcode: https://github.com/madebycli/Iris/pull/2. Lokal bereitgestellt als `/workspace/iris-unified-voice-ui-debug.apk`.
437 Unit-Tests grün, Gesamtbuild und Instrumentierungscode kompiliert, Signatur/16-KB-ZIP-Ausrichtung geprüft.
**Keine Installation oder Gerätetests dieser Fassung.** Anleitung `TESTANLEITUNG.md`, Details `reports/UNIFIED_UI_VERIFICATION.md`.
Ältere APKs im Git-Verlauf oder unten sind Vorgängerstände und enthalten diese neue Oberfläche nicht.

# Artefakte

**Aktuelle Testversion (nicht im Repository, 258 MB > GitHub-Dateilimit):** `app-debug.apk`
Paket `app.iris.assistant.debug`, ARM64, Debug-Schlüssel. SHA-256: `3a238d9a2686b58a372d5a7242617fe18fbd7ce15dbc58f4401cdad9d908464b`
(Stand dieses Branches ohne KI). Beim Verschicken wird der Dateiname teils um `.zip` ergänzt: `.zip` entfernen, dann ist es die APK.

Ältere Dateien in diesem Ordner sind überholte Zwischenstände der Vorgänger-KI.

## M1, 02.11.2026

Branch `codex/alexa2-m0-m1`: Build grün, 407 Tests / 0 Fehler. APK-SHA-256: `d27b14076cee4515a597a5892d916778ff5d5feb79fa8ffc755406afa1cd80d5`. APK nicht eingecheckt und noch nicht auf Pixel geprüft. Forecast noch nicht aktiv; siehe reports/M1_VERIFICATION.md.
