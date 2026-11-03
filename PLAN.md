# Aktueller Ausbau: Hybrid-Routing, kurze Prompts und automatische Gast-Pflege

Erst native Regeln, dann Dicio, dann Lumo. Einmaliges Regelpaket, kurze Folgeaufträge und Format-
Reparatur vor Ausführung. Guest-Webdaten nach20 Kontextanfragen/Providerlimit automatisch bereinigen,
Aktivierung/Modellauswahl behalten, Limittag über Reset erhalten und beim nächsten Tag normal prüfen.
Keine zusätzliche Anbieterquote versprechen. Vollständiger Build/Tests und neue GitHub-Test-APK.
Vertrag/Prüfung: reports/LUMO_HYBRID_SESSIONS.md. Geräte-/Tagwechselabnahme bleibt offen.

# Priorität: Lumo-Selbstabbruch vor Sendebeginn korrigieren

Reproduzierte Kotlin-Scope-Verwechslung nach Nutzerlog von APK10. Gemeinsamen RequestRunner mit
acht echten Regressionen einsetzen, vollständige Suite/APK bauen und GitHub-Download verifizieren.
Gesamtbuild, 728 JVM-Tests und öffentlicher APK-Download verifiziert; jetzt Pixel-Verbindungstest
und Sprachpfad erneut abnehmen. Keine zusätzlichen Dienste/Rechte.

# Aktuelle Fehlerkorrektur nach Nutzer-Gerätetest

Release8 ohne Antwort/mit überlagerter Webansicht gemeldet. Neue Korrektur-APK10 tatsächlich
gebaut/veröffentlicht; 720 JVM-Tests, 31 Browser-Fixtures, mobile Browserfragen erfolgreich.
Pixel-Behebung noch nicht bestätigt. Korrekturen und tatsächliche Belege:
`reports/LUMO_WEBVIEW_FIXES.md`; native Modellauswahl nur nach Proton-Freigabe, keine erzwungenen
Flags oder Anmelde-/Limitumgehung. Gerätetest bleibt offen. Quellen/Testwerkzeuge erhalten.

# Aktueller Arbeitsauftrag: Lumo und kontrollierte Iris-Skills (03.11.2026)

Optionaler Cloud-Modus über Protons nativen Composer im eingebetteten Lumo-Webclient, kein extra
API-Server und kein Cookie-Export. Eingabetext → Lumo → JSON mit Request-ID/Skill-ID/Kommando →
lokale Validierung und bestehende Iris-Permissions/Bestätigungen → echte Ausgabe über Marmalade TTS.
Keine freien Modellbehauptungen als Bestätigung einer Android-Aktion. Private Kalender-/Kontakt-/
Benachrichtigungsinhalte nicht als Toolresultate zur Cloud schicken. Sichtbare Einmalanfragen,
Abbruch im Hintergrund, keine Vorladung bei deaktiviertem Modus. Klassischer Modus bleibt erhalten.

Prüfen: Protokoll-/Scope-/Replay-/Bestätigungsfälle, echte Browser-Anfrage mit synthetischen Fragen,
Webclient-Adapter im Chromium, JVM/AndroidTest-Kompilierung, vollständiger APK-Build und GitHub-Release.
Pixel-/Login-/Mikrofonabnahme nur als bestanden melden, wenn tatsächlich ausgeführt.
Implementiert und automatisch geprüft: 713 JVM-Tests, 23 Offline-Browser-Fixtures, drei echte
Lumo-Fragen (zwei native Callbacks), APK-Gesamtbuild und GitHub-Release. Kein Gerätetest.
Aktueller Nachweis: reports/LUMO_VERIFICATION.md; Vertrag: docs/LUMO_INTEGRATION.md.
Die folgenden früheren No-LLM-Vorgaben gelten nur, soweit sie dem neueren Auftrag nicht widersprechen.

# Historische Fortschreibung vor dem späteren Lumo-Auftrag (03.11.2026)

Kein Laufzeit-LLM. Gemeinsame Iris-Einrichtung/Sprachchat und neun Settings-Bereiche, Dialoge/
Alltagsadapter/Kalender sowie jetzt eigene Sprachaktionen, Systempanels und optionale Shazam-
Kompatibilität sind implementiert. Die frühere Zurückstellung der Musikerkennung ist durch späteren
Nutzerauftrag aufgehoben. Neuer Ausbauplan: `docs/roadmap/IRIS_EXPANSION.md`, echte Befehle:
`docs/CAPABILITIES.md`, Build-/Gerätestand: `IMPLEMENTATION_STATUS.md`. Bei diesem Plan im docs-
Unterordner gelten diese Pfade ab Repository-Wurzel. M0–M7 nicht insgesamt fertig: reale Pixelabnahme,
Tasks.org/Notizen, belastbare Timer, weitere Sprachen und Release-/Performancearbeit bleiben offen.
Die folgenden Architektur-/Milestone-Vorgaben gelten, soweit nicht durch diese neuere Entscheidung
oder den expliziten Nutzerauftrag ersetzt. Alte LLM-Vision ist keine aktive Implementierungsaufgabe.

## Neuer Ausbauauftrag: Dialoge und Fähigkeiten (02.11.2026)

Aktueller Detailplan: [IRIS_EXPANSION.md](docs/roadmap/IRIS_EXPANSION.md). Priorität: Ja/Yeah/Y-A,
Kontakt-/Slot-Folgefragen und klare Antworten; anschließend Alltagsadapter, Kalender und Uhr.
Kein Laufzeit-LLM. Google Clock ist der gewünschte Weckeranbieter; öffentliche Android-API-Grenzen
nicht durch falsche Erfolgsbehauptungen umgehen. Musikerkennung öffnet zunächst eine installierte App.
AI Usage und Kiyori nur lesend untersuchen, dort keinen Code ändern. Fremde Kontingente/Schuldaten
nur über tatsächlich freigegebene Quellen; keine leeren/fingierten Integrationen.

## Aktueller Nutzer-Nachtrag: Iris-Einrichtung (02.11.2026)

Der Nutzer möchte ausschließlich für Iris relevante Einstellungen und eine kurze Einrichtung.
Das ersetzt ältere Vorgaben zur Anzeige sämtlicher Marmalade-Seiten: Quellen, Lizenzen und
Testwerkzeuge bleiben erhalten, Tastatur und externer STT-Dienst sind im Iris-Manifest deaktiviert.
Die normale Oberfläche zeigt weder Reader/Diktat noch Systemrollen-/Akku-Ausnahme-Dialoge.
Einrichtung: Start → Mikrofon → originales STT-Modellmanagement → TTS-Modellwahl → Download →
Stimme → Sprachtest (maximal sieben Seiten mit Gesamt-/Restzähler). Wecker/Breezy bei Bedarf.
Einstellungen: Sprache/Design, STT-Modelle/Aufnahmeende, TTS-Stimme/Modelle/Laufzeit, Skills/Rechte,
Persönlichkeit, Wecker, Breezy, Über/Lizenzen. Testwerkzeuge separat in Debug; keine leeren AI-Menüs.
Originalmodell-Downloads und Stimmenvorschau werden wiederverwendet. Keine Google-Dienste nötig.

# Iris: verbindlicher Entwicklungsplan (02.11.2026)

Ziel: eine integrierte, datenschutzfreundliche Android-Test-App für Pixel 9 / GrapheneOS:
**Marmalade STT → deterministische Iris-/Dicio-Skills → Marmalade TTS**, Deutsch/Englisch zuerst.
**Kein LLM.** Eine sichtbare Hauptoberfläche, ein NavHost/Theme und ein Einstellungsmenü. Alle
Original-Marmalade-Werkzeuge bleiben eingebettet. Detailziele: `docs/ALEXA2_PLAN.md`.

## Verbindliche Entscheidungen

1. **Wetter nur über Breezy Weathers Gadgetbridge-Weitergabe.** Nutzerentscheidung ersetzt frühere
   Open-Meteo/OWM-/Geocoder-Überlegungen. Iris lädt keine eigenen Wetterdaten und ortet nicht per IP/GPS.
   Vertrag/Grenzen: `docs/BREEZY_WEATHER.md`. Unbekannte Orte/fehlende Zeiträume ehrlich melden.
2. **Dicio ist Backend.** Alte Home/Drawer werden nicht angezeigt. Sprache/Skills und interaktive
   Skill-Ausgaben bleiben im gemeinsamen Marmalade-Host erhalten.
3. **Originale Sprachfunktionen erhalten:** Modelle, Stimmen, Effekte, Aliases, Reader, Diktat-Tastatur,
   System-STT, Wörterbuch, Snippets, Benchmarks, Lizenzen. Android-Kompatibilitätseinstiege dürfen als
   UI-lose Weiterleitungen bestehen bleiben. Wakeword-/Keepalive-Dauerfunktion ist wegen Leerlaufregel
   deaktiviert; Quellen/Testwerkzeuge bleiben erhalten. Explizite externe Sprach-/Download-Sitzungen
   behalten ihre notwendige Lebensdauer.
4. **Persönlichkeit ist ein Vorlagenpaket.** Situationen und echte Werte, keine frei erfundenen Fakten.
   `iris/agent/PersonaPack.kt` und `docs/PERSONALITY_WORKFLOW.md` sind maßgeblich.
5. **Fuzzy Matching später gezielt:** echte Orte/Zeitwerte nicht raten; bei Mehrdeutigkeit nachfragen.
   Aktuell Satzteil-/Referenzregeln und Zeitkandidatenprüfung, kein allgemeines Sprachverständnis.
   Ausbauschritte: `docs/NLU_EVOLUTION.md`.

## Stand und nächste Reihenfolge

Automatisch verifiziert: 528 Unit-Tests, APK-Build und AndroidTest-Kotlin. Gerätetests fehlen.
**Keinen Meilenstein mit ausstehender Geräteabnahme als vollständig abgeschlossen melden.**

| Meilenstein | Implementiert/automatisch geprüft | Ausstehend |
|---|---|---|
| M0 Baseline | Build/Unit-Baseline und Folgeprüfungen | STT-Erststart auf aktuellem Pixel bestätigen |
| M1 Verstehen | DE/EN-Parser, 202/198 Golden-Zeilen, typisierter Skill-Pfad und Dicio-Fallback | breitere reale STT-Fehler und neue Grammatikfälle |
| M2 Wetter | Breezy jetzt/Tag/Stunde/Tageszeit/nächste Stunden, strenge Zeitstempel-/Lückenprüfung, Jacke/Schirm, Datenstand/Cache | echter Breezy-Roundtrip, Geräteabnahme; Ortsaliase/Zeitzone je Ort als Ausbau |
| M3 Wecker/Timer/Kalender | datierte einmalige AlarmManager-Wecker, ehrlicher Status, Berechtigungsführung, vorhandene Timer | **als Nächstes Kalender lesen/anlegen mit Bestätigung**, Alarmton/Sperre/Neustart testen |
| M4 Home | Marmalade-Sprachchat, Live-Text, Status aus echten Audioereignissen, Beispielentwürfe | Geräte-/Layout-/Accessibility-Prüfung, kein Pop-up in dieser Runde |
| M5 Einstellungen/Einrichtung | gemeinsame Originalseiten, echter Restzähler, Phase fortsetzen, konsistentes Zurück, klare Statuswerte | kompletter Erststart/Rotation auf dem Pixel |
| M6 Sprachen | App-Sprache für STT/TTS, DE/EN-Satzdefinitionen und Matrix, neue eigene UI-Labels DE/EN | native Sprachqualität/fehlende Übersetzungen prüfen; Französisch später |
| M7 Politur | kalte TTS-Antworten puffern, Stop/Close entwerten alte Callbacks, Home/Cache/Freigaben poliert | Release/R8, kleinere APK, Pixel-Latenz-/Akku-/RAM-Messungen, Gerätetestbericht |

Die Nutzer-Nachträge haben M4/M5 vorgezogen. Nach dem jetzigen M2-/Politur-Teilergebnis folgt M3
Kalender, während die Geräteabnahmen parallel offen bleiben. Notizen/Tasks.org sind zusätzliche
Folgefunktionen; vorhandene Zugriffsvorlagen liegen im ausgebauten KI-Code. Pop-up ist eine spätere
Phase (`docs/POPUP_DESIGN.md`). Eine optionale KI kommt erst nach einer neuen, ausdrücklichen Entscheidung;
Messungen/Altcode bleiben in `docs/LLM_TEST_REPORT.md` und `dicio/app/src/ai-disabled/` erhalten.

## M3 Kalender: konkrete nächste Arbeit

- DE/EN-Tagesabfragen wie „Habe ich morgen Zeit?“ mit `CalendarContract` und Runtime-Leserecht.
  Ohne Zugriff/lesbare Kalender keine behauptete freie Zeit. Ganztagstermine und Zeitzonen berücksichtigen.
- Kalenderauswahl im gemeinsamen Menü, nur tatsächlich beschreibbare Kalender für neue Termine.
- Termin aus Titel/Datum/Uhrzeit erstellen: fehlende Werte rückfragen, dann Titel/Start/Ende/Kalender
  zur **expliziten Bestätigung** anzeigen/vorlesen. Erst anschließend Schreibrecht und Provider-Insert;
  Erfolg nur nach tatsächlicher Rückgabe/Bestätigung des Providers.
- Neue Situationen zentral in PersonaPack/Workflow, Golden-Beispiele und Fake-Provider-/Datums-/
  Bestätigungstests; danach gesamter Build. Nie rückwirkend alte User-Antworten als Zustimmung verwenden.

## Regeln und Prüfung

- Vor Änderungen den eindeutig zugeordneten `.ai/CONTEXT.md` lesen; eigener Branch, nicht main.
- Keine erfundenen Werte/Testerfolge. Wecker nur „bestätigt“, wenn `getNextAlarmClock()` den Zeitpunkt zeigt.
  Permission- oder Geräteprobleme offen benennen; UI darf nichts vortäuschen.
- Keine automatische Modellvorladung bei geschlossenem Assistenten, kein Wakeword-/Keepalive-Dauerdienst.
  Tatsächlichen Leerlaufverbrauch erst nach Messung bewerten.
- Android minSdk28, keine verpflichtenden Google-Dienste. Neue Logik unter `dicio/app/src/main/kotlin/org/stypox/dicio/iris/`;
  notwendige Änderungen an Dicio klein und mit „Iris:“ markieren. Originalquellen/Lizenzen respektieren (GPL-3.0).
- Keine Zugangsdaten/Signierschlüssel/APKs neu committen. APK-Prüfsumme in `artifacts/README.md`,
  GitHub-Code/Prüfberichte pushen. Fertige APKs getrennt vom veränderlichen Build-Output bereitstellen.
- Tests zuerst, wo sinnvoll; Original-Testwerkzeuge behalten. Nach Funktionsschritten vollständige
  Unit-Suite und APK; Instrumentierungscode kompilieren und erst bei tatsächlichem Gerät ausführen.
- `IMPLEMENTATION_STATUS.md`, `HANDOFF.md`, Kontext und `TESTANLEITUNG.md` mit echten Ergebnissen aktualisieren.

```sh
cd dicio
./gradlew :app:testDebugUnitTest :app:assembleDebug :app:compileDebugAndroidTestKotlin --no-daemon
```

Umgebung, Speicherparameter und Maven-Mirror: `HANDOFF.md`.
Aktuellster Beleg: `reports/WEATHER_POLISH_VERIFICATION.md`. Historische Berichte bleiben erhalten;
frühere Pixel- oder LLM-Läufe sind keine Messung der aktuellen APK.
