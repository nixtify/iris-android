# M2-Zeiträume und Politur: tatsächliche Prüfung (02.11.2026)

Branch `codex/unified-voice-ui`, Ausgangsbasis 589648a0. Wetter-/Sprach-/UI-Weiterarbeit am bestehenden
Draft-PR #2. Keine neue Abhängigkeit, kein LLM, keine zusätzlichen Android-Berechtigungen, kein neuer
Wetterdienst. Gerätestand bleibt offen; kein vollständiger Abschluss M0–M7.

## Automatisches Ergebnis

- **528 ausgeführte JVM-Tests / 0 Fehler / 0 übersprungen.** Gegenüber 479: +12 Golden-Zeilen,
  +26 Wetter-/Zeitraumtests, +11 Sprachausgabe-Sitzungstests. Korpus DE202/EN198.
- `:app:testDebugUnitTest :app:assembleDebug :app:compileDebugAndroidTestKotlin` erfolgreich.
  Finaler Kontrolllauf **2m04s**, 193 Tasks, 18 ausgeführt / 175 aktuell. Unit-Test-Task tatsächlich
  ausgeführt; AndroidTest-Kotlin zuvor im vollständigen Lauf neu kompiliert (4m31s), final aktuell.
- ARM64-Debug-APK, `app.iris.assistant.debug`, minSdk28 / targetSdk36, `4.2-debug` / Code19.
- Signatur v2 verifiziert; `zipalign -c -P 16 4` erfolgreich. ZIP-Prüfung ist kein Beweis aller
  nativen ELF-/JNI-Laufzeitbedingungen.
- 216664651 Bytes; SHA-256 `e45c09959d463fda080a5bd3f942ee22c87d967ba409113fa5298f86c9246956`.
  Bereitgestellt als `/workspace/iris-weather-polish-debug.apk`, aus dem veränderlichen Build-Output
  verschoben. Keine APK-/Schlüssel-Commits; ältere bereitgestellte APKs unverändert.
- Merged Manifest geprüft: kein WakeService, Keepalive disabled, Breezy-Receiver standardmäßig disabled.
- Sprachmatrix-Skript `--check` erfolgreich; keine Skill-Satzdefinitionen entfernt.
- `adb devices`: keine Geräte. **Keine STT-/TTS-, Breezy-, Wecker-, Navigations-, Pixel-Latenz-,
  Akku- oder RAM-Messung.** Gerätetests kompiliert, nicht ausgeführt.

## Tatsächlich implementiert

Breezy-Stundenfelder aus gepinnter Quelle gelesen (`GadgetbridgeHourlyForecast.kt`/Service, Commit
wie in `docs/BREEZY_WEATHER.md`). Reale Timestamps/Kelvin, 192-Stundenzeilen-Grenze, keine Rundung
von ungültigen Ganzzahlfeldern. Pure Forecast-Auswahl mit injizierter Uhr: Tageswerte, exakte Stunde,
Vormittag/Nachmittag/Abend, nächste Stunden. Alle angefragten Stunden müssen eindeutig und vollständig
vorliegen; keine Tageswerte als Stundenersatz. Veraltete Daten, DST-Mehrdeutigkeit, fehlende Werte und
widersprüchliche Zeit-/Perioden-Slots ergeben ehrliche Meldungen. Maximaler stündlicher Regenwert
wird ausdrücklich als solcher benannt; unvollständige Wahrscheinlichkeiten werden nicht zu „trocken“.

TTS-Cold-Queue bis Engine-Bereitschaft, acht Antworten begrenzt. Reale Start-/End-/Fehlerereignisse,
Stop/Close entwerten alte IDs und automatische Mikrofon-Callbacks. Adapter marshalt Aufrufe nach Main;
UI nutzt Callback-Status ohne Polling. Frühe Antwort wird nicht mehr allein wegen laufender
Initialisierung nur als Toast ausgegeben. Modell-/Enginefehler bleiben sichtbar, keine Garantie hörbarer
Wiedergabe ohne Gerätetest.

Home mit Beispielentwürfen (kein automatisches Ausführen), dynamischem Aufnahme-Stopp, Aufnahme- /
Verarbeitungs- / TTS-Status, Tastaturabstand und lokalisierten Zusatzlinks. Einrichtung kann gespeicherte
Phase fortsetzen; Toolbar/System-Zurück nutzen Originalschritte. Abschluss ist scrollbar, Modellstatus
verständlich. Cache zeigt Datenstand/Stundenwerte/Aktualisierungsbedarf und ist löschbar. Weckerfreigaben
sind einzeln benannt, Benachrichtigungseinstellungen auch nach dauerhafter Ablehnung erreichbar.

## Vorgehen und Belege

Wettertests vor eigentlicher Implementierung: API-Skelett mit noch fehlender Funktion getestet,
**18 Tests / 10 erwartete Fehler** im stabilen Testlauf (`weather-polish-test-first.log`). Ein früherer
Vorlauf kompilierte wegen während des Builds hinzugefügter SpeechSession-Dateien noch mit inkonsistentem
Klassenstand und führte keine Tests aus (`weather-polish-initial-compile.log`); anschließend stabil neu gestartet.
Erste vollständige Implementierung: 527 Tests und Gesamtbuild grün. Zusätzlicher Widerspruchsfall
(„Vormittag um 17 Uhr“ darf nicht zur reinen 17-Uhr-Frage werden) abgesichert; final alle 528 ausgeführt/grün.

Befehle (JDK21 plus JDK17-Toolchain, SDK36/NDK26.3.11579264/CMake3.22.1):

```sh
cd dicio
./gradlew :app:testDebugUnitTest :app:assembleDebug :app:compileDebugAndroidTestKotlin \
  --no-daemon --max-workers=1 -Dorg.gradle.jvmargs=-Xmx1280m \
  -Pkotlin.compiler.execution.strategy=in-process \
  -I ../tools/dev/gradle-init-maven-mirror.gradle
```

Belege: `weather-polish-build.log`, `weather-polish-first-green.log`, `weather-polish-junit/`,
`weather-polish-results.json`, `weather-polish-apk-static.log`. Logs nur am Zeilenende normalisiert.
Statische APK-Prüfung reproduzierbar mit `tools/dev/verify-test-apk.sh <apk>`.
Bestehende SDK-XML-/Gradle-Deprecation-Warnungen brechen den Build nicht ab.

## Grenzen / nächster Schritt

Wetter nur für wirklich empfangene Orte und vollständige Stundenraster; keine Geokodierung,
Ortsaliase/wochenweite Aggregation oder Interpolation. Globale Wetterzeitzone bleibt manuell einzustellen.
Original-STT-JNI/ONNX-Kompatibilität auf dem Pixel weiter offen; keine NPU-/Performance-Behauptung.
Allgemeines Fuzzy Matching, mehrturniger Standortkontext und breite regionale Uhrzeitformen fehlen.

Nächste Funktionsarbeit ist M3 Kalenderabfrage/-anlage mit expliziter Bestätigung vor Schreibzugriff.
Parallel Geräteabnahme nach `TESTANLEITUNG.md`: kompletter Erststart/Rotation, erste TTS-Antwort,
Abbruch ohne Nachsprechen, echte Breezy-Stundenreihen, Alarmton/Sperre/Neustart. UIAutomator-Test
enthält zwei vorbereitete Fälle (Navigation/Zurück, Beispiel nur als Entwurf); nicht ausgeführt.
