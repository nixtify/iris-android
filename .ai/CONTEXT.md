# Aktueller Lumo-Code/Prüfstand (03.11.2026)

Branch codex/iris-lumo-tools. Der spätere Nutzerauftrag verlangt einen direkten optionalen Lumo-
Einbau und ersetzt den früheren LLM-Ausschluss. Keine externe Middleware oder Early-Access-API.
Normalen Proton-Webclient in WebView nutzen; Sitzung bleibt privat, kein Cookie-/Passwortexport.
NativeClientTools über window.LumoConnectors / iris_skill, per DocumentStart vor SDK-Start registriert.
Request-ID + aktivierte Skill-ID + Kommando lokal prüfen, vor IntentBridge-Prepare Scope abgleichen;
Dicio-Rechte/Bestätigungen bleiben wirksam. Echte Ergebnisse lokal sprechen, private Kalender-/
Kontakt-/Benachrichtigungsinhalte nicht als Ergebnisse in die Cloud schicken. Wetter nur Breezy.
Default klassische Bedienung, Cloud erst nach sichtbarer Aktivierung; keine Dienste/Idle-Pollschleifen.

713 JVM-Tests grün, AndroidTest kompiliert; 23 echte Offline-Chromium-Fixtures grün. Drei echte
Lumo-Webclient-Fragen gültig: Zeit/Wetter als native Toolcalls, fehlende Weckerzeit als Rückfrage.
Kein Gerät, keine tatsächlichen Android-Aktionen im Browsertest. Host-ICU86 Muster/5 Fälle grün.
Bericht reports/LUMO_VERIFICATION.md, Vertrag docs/LUMO_INTEGRATION.md. APK-Gesamtbuild folgt.
Unten steht der historische Vorgänger; nicht dessen LLM-Ausschluss oder alten Download als neu melden.

# Neuer Nutzerauftrag (03.11.2026): optionales Lumo-LLM mit echten Iris-Funktionen

Die frühere Vorgabe „kein LLM“ ist durch den ausdrücklichen neuen Auftrag ersetzt: Lumo von Proton
in Iris anbinden, auch über eingebetteten Webclient. Neuer Branch codex/iris-lumo-tools von
codex/iris-shortcuts-music. STT/TTS bleiben lokal, klassischer Modus bleibt verfügbar. Cloud erst
nach sichtbarer Aktivierung; keine Passwörter/Sitzungscookies exportieren. Lumo darf nur strukturierte,
lokal validierte Skill-Anfragen stellen; Rechte/Bestätigungen/Datenquellen bleiben bei Iris.
Wetter weiterhin ausschließlich Breezy. Historische Nein-LLM-Angaben unten gelten für den Vorgänger.

# Iris: eindeutiger aktueller Projektkontext (03.11.2026)

App-Commit `31e248f9eb23b59e9fdfb186a46c2d9b0e4f44eb`, Branch `codex/iris-shortcuts-music`, [PR #6](https://github.com/madebycli/Iris/pull/6),
Basis `codex/iris-dialogue-expansion`, ursprünglich `claude/iris-llm-first`; main unverändert.
[GitHub-Testrelease](https://github.com/madebycli/Iris/releases/tag/iris-test-7-31e248f9) · [APK](https://github.com/madebycli/Iris/releases/download/iris-test-7-31e248f9/iris-test-arm64.apk) · [CI](https://github.com/madebycli/Iris/actions/runs/41550682480).
SHA-256 `07f033639b0a55e5eb32c09b24869a8c521565bbe3cb7749d79dab5cccaf361b`, 218145004 Bytes, ARM64, minSdk28/targetSdk36, Paket `app.iris.assistant.debug`.

## Verbindlicher Nutzerstand

Kein Laufzeit-LLM. Marmalade STT → deterministische Iris-DE/EN-Slots/Dialoge → Dicio-Skills → Marmalade
TTS. Eine App, keine Google-Play-Services-Pflicht, Pixel 9/GrapheneOS. Neue Arbeit nur auf eigenem
Branch vom aktuellen Stand; main nicht ändern. Wetter ausschließlich Breezy/Gadgetbridge, kein
neuer Wetterdienst/Geocoder. Nutzer möchte nur Iris-relevante Settings, Originalquellen/Lizenzen/
Testwerkzeuge erhalten. Maximal 7 Setupseiten und 9 Settings-Bereiche; Tastatur/externer STT/Keepalive
bleiben deaktiviert. Mikrofon und lokale Modell-/Stimmenwahl, keine unnötigen Systemrollen.

Die ältere Entscheidung „Musikerkennung nur planen“ ist durch späteren ausdrücklichen Auftrag
aufgehoben: GPL-Audile/SongRec-Kern jetzt eingebettet, optionale Shazam-Kompatibilität nur nach
Zustimmung, acht Sekunden sichtbare Einmalaufnahme, nur Fingerprint/Metadaten hochladen. Abbruch
beim Verlassen, echte Track-/Coverdaten, installierte Musik-App-Logos/Suchlinks. Keine zweite App-UI.
Keine Änderungen an AI Usage/Kiyori-Apps oder Repositories; keine privaten Dateien/Tokens lesen.

## Aktueller Prüfstand

**679 JVM-Tests, 0 Fehler, 0 übersprungen**; APK-Gesamtbuild und AndroidTest-Kotlin erfolgreich.
Host-ICU: 78 echte Muster/5 Unicodefälle plus negative Kontrolle, 1 deterministischer Rust-Hosttest,
JNI-ARM64/API28 kompiliert (neue Bibliothek: LOAD-Ausrichtung 0x4000), APK-Signatur/16-KB-ZIP geprüft.
Alle sechs öffentlichen Release-Assets vollständig gelesen, Größen/GitHub-Digests/SHA256SUMS geprüft.
**Kein Pixel-/Android-Gerätetest**: AndroidTest nur kompiliert, JNI nicht auf einem Gerät aufgerufen.
Ein tatsächlicher HTTP-Protokolltest mit synthetischem Signal liefert 200 und keine Treffer; kein echter
Song-/Mikrofonerfolg. 36 Cargo-Registry-Archive anhand Lockfile-Hash auf Lizenztexte geprüft.

## Grenzen und nächste Arbeit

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

Lies `HANDOFF.md` für Build/Einstiege, `IMPLEMENTATION_STATUS.md` und
`reports/SHORTCUTS_MUSIC_VERIFICATION.md` für tatsächliche Prüfung. `docs/CAPABILITIES.md` erklärt
reale Befehle, `docs/roadmap/IRIS_EXPANSION.md` den großen Ausbau. M0–M7 nicht insgesamt fertig.
Persönlichkeit nur Situation+echte Slots via PersonaPack, keine erfundenen Fakten/Erfolge.
Kleine Dicio-Eingriffe mit „Iris:“ markieren, neuer Code unter `…/iris/`. Keine APKs/Schlüssel
committen. GitHub-Release per Actions-Workflow, Uploads aus Workspace können401 scheitern.

Ältere widersprüchliche Stände sind nur historisch: `docs/history/STATE_BEFORE_MUSIC_SHORTCUTS.md`.
