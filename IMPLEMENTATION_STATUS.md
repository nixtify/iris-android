# Aktueller Lumo-Nachtrag (03.11.2026)

Neuer Branch codex/iris-lumo-tools. Optionaler direkter Lumo-Webclient mit nativen Iris-Tool-Aufrufen,
keine externe API-Middleware oder Early-Access-API. 713 JVM-Tests/0 Fehler, AndroidTest kompiliert;
23 Offline-Chromium-Fixtures/0 Fehler, drei echte Webclient-Anfragen gültig (zwei native Callbacks).
Keine Android-/Pixel-/Login-/Audio-/Provider-Abnahme. Neuer Gesamt-APK-Build folgt, alte Downloads
unten sind Vorgänger. Vertrag docs/LUMO_INTEGRATION.md; Prüfung reports/LUMO_VERIFICATION.md.

# Tatsächlicher Stand: Sprachaktionen und Musikerkennung (03.11.2026)

App-Commit `31e248f9eb23b59e9fdfb186a46c2d9b0e4f44eb`, Branch `codex/iris-shortcuts-music`, [PR #6](https://github.com/madebycli/Iris/pull/6),
Basis `codex/iris-dialogue-expansion`, ursprünglich `claude/iris-llm-first`; main unverändert.
[GitHub-Testrelease](https://github.com/madebycli/Iris/releases/tag/iris-test-7-31e248f9) · [APK](https://github.com/madebycli/Iris/releases/download/iris-test-7-31e248f9/iris-test-arm64.apk) · [CI](https://github.com/madebycli/Iris/actions/runs/41550682480).
SHA-256 `07f033639b0a55e5eb32c09b24869a8c521565bbe3cb7749d79dab5cccaf361b`, 218145004 Bytes, ARM64, minSdk28/targetSdk36, Paket `app.iris.assistant.debug`.

## Geprüft

**679 JVM-Tests, 0 Fehler, 0 übersprungen**; APK-Gesamtbuild und AndroidTest-Kotlin erfolgreich.
Host-ICU: 78 echte Muster/5 Unicodefälle plus negative Kontrolle, 1 deterministischer Rust-Hosttest,
JNI-ARM64/API28 kompiliert (neue Bibliothek: LOAD-Ausrichtung 0x4000), APK-Signatur/16-KB-ZIP geprüft.
Alle sechs öffentlichen Release-Assets vollständig gelesen, Größen/GitHub-Digests/SHA256SUMS geprüft.
**Kein Pixel-/Android-Gerätetest**: AndroidTest nur kompiliert, JNI nicht auf einem Gerät aufgerufen.
Ein tatsächlicher HTTP-Protokolltest mit synthetischem Signal liefert 200 und keine Treffer; kein echter
Song-/Mikrofonerfolg. 36 Cargo-Registry-Archive anhand Lockfile-Hash auf Lizenztexte geprüft.

## Eingebaut

| Bereich | Stand | Geräteabnahme |
|---|---|---|
| Einheitliche Oberfläche | Marmalade-NavHost/Theme, Sprachchat/Live-Text/Mikrofon, neun Settings-Bereiche | offen |
| Einrichtung | bis sieben Schritte, nur Mikrofon/Modelle/Stimme/Test, keine Tastatur-/Systemrollen | offen |
| Verstehen/Dialog | DE/EN Slots, Hülle/kleine Wortfehler, Dicio-Fallback; Y-A/Yeah/Ordinalwahl, lazy 5min Kontext | Korpus grün, reale STT-Fehler offen |
| Wetter | ausschließlich echte Breezy/Gadgetbridge-Daten für Tag/Stunde/Zeitraum, sprechbare Gradwerte | Breezy-Roundtrip offen |
| Alltagsfunktionen | sieben Suchanbieter/Weblinks, Rechner, echte Akku-/MediaSession-/Benachrichtigungsdaten | Rechte und Anbieter am Gerät prüfen |
| Kalender | reale Provider-Lesung, Rückfragen/Kalenderwahl/Entwurf/Ja/Schreibrecht/Rücklesen | echter Provider noch nicht geprüft |
| Wecker/Timer | Google-Clock-Übergabe/nächsterAlarm; benannte alte Timer | Sperre/Neustart/Datumgrenzen prüfen |
| Musikerkennung | sichtbare 8s-Aufnahme → lokaler GPL-Fingerprint → optional Shazam → echte Trackkarte/Cover/Suchlinks | kein Song-/Audio-/JNI-Gerätetest |
| Eigene Aktionen | Dateneditor für App/Web/öffentlichen Shortcut, Varianten/Logos/Bestätigung | installierte Reader-Apps prüfen |
| Android-Einstellungen | Panels, echte verfügbare WiFi/Airplane/BatterySaver-Werte | OS-/OEM-Auflösung offen |
| Leerlauf | kein neuer Dienst/Worker, Musik wird beim Verlassen abgebrochen; keine Vorladung | Akku-/Speichermessung offen |

## Offene Grenzen

- Keine allgemeine Bedeutungserkennung beliebiger Sätze: geschlossene DE/EN-Regeln, Höflichkeits-
  hüllen und eindeutige kleine Befehlswortfehler. Namen/Suchtexte/Titel/Orte schützen; kein fuzzy Ja.
- Google Clock: nur nächste tatsächliche Uhrzeit-Vorkommnis über öffentliche AlarmClock-API. Keine
  beliebigen einmaligen Daten oder vollständigen Fremd-Weckerlisten; keine Wochenwecker als Ersatz.
- Bestehende Dicio-Timer bleiben prozessgebunden, noch keine Zuverlässigkeitszusage nach Prozessende.
- Öffentliche statische/CREATE_SHORTCUT-App-Verknüpfungen; private/dynamische Launcher-Shortcuts nicht
  allgemein zugänglich. ComiQ/Reader-Weiterlesen nur bei echter veröffentlichter Schnittstelle.
- WLAN/Daten/Flugmodus öffnen Systemeinstellungen; Iris darf diese Schalter nicht direkt setzen.
- Tasks.org/Notizen/persistenteTimer/WhatsApp-RemoteInput/mehrstufigeAutomationen/Extension-Updates und
  private Usage/Kiyori/Untis-Daten bleiben offen. Keine Änderungen an AI Usage oder Kiyori.
- Keine gemessenen Pixel-Latenz-/RAM-/Akkuwerte, keine zugesicherte NPU-Nutzung oder null RAM.
- CI-Debugsignaturen können sich unterscheiden. Bei Konflikt Modelle/Daten sichern; Neuinstallation
  löscht lokale Daten. Dauerhafte private Signaturverwaltung ist noch offen, keine Schlüssel im Git.

## Weiterarbeit

[Ausbauplan](docs/roadmap/IRIS_EXPANSION.md), [Cheat Sheet](docs/CAPABILITIES.md),
[Testanleitung](TESTANLEITUNG.md), [Prüfbericht](reports/SHORTCUTS_MUSIC_VERIFICATION.md),
[Musikvertrag](docs/MUSIC_RECOGNITION.md). M0–M7 sind nicht insgesamt abgenommen. Historische
Stände/ältere Tests: [Archiv](docs/history/STATE_BEFORE_MUSIC_SHORTCUTS.md), `reports/`.
