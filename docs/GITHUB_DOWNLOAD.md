# Iris über GitHub herunterladen

[**Neue Test-APK: Release öffnen**](https://github.com/madebycli/Iris/releases/tag/iris-test-7-31e248f9) · [Direkte APK-Datei](https://github.com/madebycli/Iris/releases/download/iris-test-7-31e248f9/iris-test-arm64.apk)

Auf der Release-Seite unter **Assets → iris-test-arm64.apk** herunterladen. Eine APK, keine getrennten
Dicio-/Marmalade-Installationen. ARM64/Pixel 9/GrapheneOS, minSdk28, Paket `app.iris.assistant.debug`.
218145004 Bytes, SHA-256 `07f033639b0a55e5eb32c09b24869a8c521565bbe3cb7749d79dab5cccaf361b`. APK/Schlüssel nicht in Git-Commits.

Android kann für Browser/Dateimanager „Unbekannte Apps installieren“ verlangen. CI-Debugsignaturen
können von älteren Fassungen abweichen. Bei Signaturkonflikt Modelle/Daten sichern und neu installieren;
Deinstallation löscht lokale Daten. Eine dauerhafte private Signaturverwaltung ist noch offen.

Einrichtung: Mikrofon erlauben, lokales STT-Modell installieren, TTS-Modell/Stimme wählen und testen.
Maximal 7 Seiten mit Restzähler; keine Tastatur-/System-Sprachrollen-Einrichtung. Einstellungen sind in
neun Iris-Bereichen vereint. Kalender/Kontakte/Benachrichtigungszugriff nur für jeweilige Fähigkeiten;
Musikabgleich benötigt freiwillige Online-Freigabe. Neue Wecker über installierte Google Clock,
Wetter über Breezy/Gadgetbridge (Ort dort speichern/aktualisieren/weitergeben).

**679 JVM-Tests, 0 Fehler, 0 übersprungen**; APK-Gesamtbuild und AndroidTest-Kotlin erfolgreich.
Host-ICU: 78 echte Muster/5 Unicodefälle plus negative Kontrolle, 1 deterministischer Rust-Hosttest,
JNI-ARM64/API28 kompiliert (neue Bibliothek: LOAD-Ausrichtung 0x4000), APK-Signatur/16-KB-ZIP geprüft.
Alle sechs öffentlichen Release-Assets vollständig gelesen, Größen/GitHub-Digests/SHA256SUMS geprüft.
**Kein Pixel-/Android-Gerätetest**: AndroidTest nur kompiliert, JNI nicht auf einem Gerät aufgerufen.
Ein tatsächlicher HTTP-Protokolltest mit synthetischem Signal liefert 200 und keine Treffer; kein echter
Song-/Mikrofonerfolg. 36 Cargo-Registry-Archive anhand Lockfile-Hash auf Lizenztexte geprüft.

Quelle `31e248f9eb23b59e9fdfb186a46c2d9b0e4f44eb`, [CI](https://github.com/madebycli/Iris/actions/runs/41550682480), [PR6](https://github.com/madebycli/Iris/pull/6).
`main` unverändert. [Testanleitung](../TESTANLEITUNG.md), [Fähigkeiten](CAPABILITIES.md),
[Musikvertrag](MUSIC_RECOGNITION.md), [Restplan](roadmap/IRIS_EXPANSION.md).

Öffentliche Grenzen: keine allgemeine KI, keine beliebigen Google-Clock-Einmaldaten/volle Weckerliste;
Timer noch prozessgebunden, private App-Daten ohne Schnittstelle nicht lesbar. Gerätetests vor realer
Nutzung durchführen; automatischer Build ist keine Audio-/Wecker-Zuverlässigkeitszusage.
