# Gemeinsame Sprachoberfläche: tatsächliche Prüfung, 02.11.2026

Branch `codex/unified-voice-ui`, Basis d693d98d (`codex/alexa2-m0-m1`, ursprünglich `claude/iris-llm-first`).
Kein Merge nach main. Neuer Nutzerauftrag ersetzt die Wetterdienstentscheidung und priorisiert die UI.

## Ergebnis

- **437 JVM-Tests, 0 Fehler, 0 übersprungen.** Gegenüber Basis 407: +30 Tests (Breezy16, AlarmPlan6,
  SetupProgress4, Persona2, Router2). DE178/EN177 Golden-Zeilen weiterhin enthalten.
- `:app:assembleDebug` erfolgreich; ARM64-APK mit integrierten STT/TTS/Dicio-Modulen erzeugt.
- `:app:compileDebugAndroidTestKotlin` erfolgreich; neuer Hilt/UIAutomator-Navigationstest vorbereitet,
  **nicht ausgeführt**. Alte Dicio-Screenshots erhalten, als Legacy-UI mit `@Ignore` markiert.
- APK-Signatur v2 verifiziert, `zipalign -c -P 16 4` erfolgreich. Das ist eine ZIP-/Signaturprüfung,
  kein Beweis, dass alle nativen Bibliotheken auf dem Pixel korrekt laufen.
- Paket `app.iris.assistant.debug`, minSdk28, targetSdk36, ARM64, VersionCode19 / `4.2-debug`.
- 219224154 Bytes, SHA-256 `45a76286eefbf999ec5dd4f8d2ac8b7371296cf563f8fbcfceff741ffead4ef2`.
  Lokale Datei `/workspace/iris-unified-voice-ui-debug.apk`; kein APK-/Schlüssel-Commit.
- Merged Manifest kontrolliert: kein WakeService; KeepaliveService disabled; BreezyReceiver disabled
  bis Opt-in; kurze explizite Alarmreceiver, kein neuer Foreground-Dauerdienst.
- `adb devices`: keine Geräte. **Keine Pixel-/GrapheneOS-, Mikrofon-, TTS-, Breezy- oder Alarm-Klingeltests.**

## Reproduzierte Befehle / Belege

Umgebung: JDK21 + JDK17-Toolchain, SDK36, NDK26.3.11579264, CMake3.22.1. Speicherbegrenzte Maschine:

```sh
cd dicio
./gradlew :app:testDebugUnitTest :app:assembleDebug :app:compileDebugAndroidTestKotlin \
  --no-daemon --max-workers=1 -Dorg.gradle.jvmargs=-Xmx1536m \
  -Pkotlin.compiler.execution.strategy=in-process \
  -I ../tools/dev/gradle-init-maven-mirror.gradle
```

Letzter Kontrollbuild **BUILD SUCCESSFUL in 46s**, 193 Tasks, 5 ausgeführt/188 aktuell.
Die 437 Tests liefen im vorhergehenden Durchlauf tatsächlich; dessen anschließende AndroidTest-Kompilierung
fand eine bereits veraltete Screenshot-Fixture (`ConfirmCallOutput` ohne `yesNoData`). Fixture korrigiert,
Kontrollbuild erfolgreich; JVM-Tests dabei unverändert und UP-TO-DATE. Eine vorher neu geschriebene
Persona-Test-Fixture benötigte auch ihre optionalen, im Standardtext verwendeten leeren Wetter-Slots;
korrigiert und alle 437 Tests danach ausgeführt/grün. Keine Fehler als erfolgreiche Läufe ausgegeben.

Belege: `unified-ui-final-build.log`, `unified-ui-tests-and-instrumentation-fix.log`,
`unified-ui-junit/TEST-*.xml`, `unified-ui-results.json`, `unified-ui-apk-static.log`.
Statische Prüfungen reproduzierbar über `tools/dev/verify-test-apk.sh <apk>`.
Bestehende Warnungen: SDK-XML-Schemaversion, Gradle10-Deprecations; kein Build-Abbruch dadurch.

## Implementierte Oberfläche / Grenzen

Ein sichtbares Hauptfenster mit einem NavHost und Marmalade-Theme. 8 Menüzugänge, 32 registrierte
Einstellungs-/Werkzeug-/Hilfsseiten-Typen (11 STT, 15 TTS, 6 Iris inkl. Abschlussreview; parametrische
Detailseiten je einmal gezählt). Home, Empfangs-Willkommensseite und Klingelseite sind zusätzliche
Oberflächen. Die STT-Einrichtung hat je nach Android-Funktion 6/7 Schritte, TTS 7; mit Willkommen,
Weckerfreigaben, Wetter und Abschluss insgesamt 17/18. Kopf/Restzahl folgt der Original-Schrittliste.
Modelle, Stimmen, Effekte, Aliases, Reader, Diktat, Wörterbuch, Snippets, Benchmarks/Lizenzen erhalten.

Dicios alte Home/Drawer werden nicht angezeigt; Sprache, Skills und deren Einstellungen bleiben im
gemeinsamen Menü. Ersetzte Vosk-/Wakeword-/Ausgabe-/Theme-Selektoren sind erklärt in PLAN.md. Keine
TTS-Keepalive-Dauerfunktion. Alte Android-Einstiege bleiben als UI-lose Weiterleitungen erhalten.
Einige originale Werkzeuge und neue Nebentexte sind noch nicht vollständig DE/EN vereinheitlicht.

Zeit, datierte Alarme und Breezy-Tagesvorhersagen sind verdrahtet. Wetter nur für wirklich gespeicherte,
frisch übermittelte Orte/Tagestimestamps. Kein Geocoder, keine eigenen Wetterdienste. Stundenwerte
noch nicht ausgewertet. Kalender/Notizen/Tasks.org und Pop-up über anderen Apps bleiben offen.
Original-STT-JNI-Binaries und gemeinsame ONNX-Version stammen aus dem Ausgangsstand, Laufzeitkompatibilität
nicht bestätigt. Keine NPU-/Latenz-/Akku-/RAM-Messung, keine Behauptung von null Speicherverbrauch.

Nächste Abnahme: TESTANLEITUNG.md, insbesondere kompletter STT/TTS-Erststart, Original-Unterseiten,
englische App-Sprache, Breezy Paris-Roundtrip und Wecker unter Sperre/Neustart/entzogenen Freigaben.

## Bereitstellung

Quellcode gepusht, Review: https://github.com/madebycli/Iris/pull/2.
Direkter Release-Asset-Upload über `gh release` am 02.11.2026 tatsächlich versucht: GitHub-
Upload-Endpunkt antwortete **HTTP 401 Bad credentials**. Die angelegte leere Draft-Release wurde
wieder entfernt; keine veröffentlichte Release ohne APK. APK stattdessen lokal unter dem oben genannten
Workspace-Pfad bereitgestellt. Kein APK-Commit als Umgehung. Buildlogs nur hinsichtlich Leerzeichen
am Zeilenende normalisiert; Resultate und Fehlermeldungen unverändert.
