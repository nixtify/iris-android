# Natürliche Formulierungen: tatsächliche Prüfung (02.11.2026)

Branch `codex/unified-voice-ui`, Ausgangsbasis 6aea1422 (gemeinsame Oberfläche). Ergänzung zum
Nutzerwunsch nach variabler Wortreihenfolge und künftigem Fuzzy Matching. Kein LLM, keine neuen
Abhängigkeiten/Berechtigungen oder Wetterdienste. Bestehende UI-/STT-/TTS-Funktionen unverändert.

## Ergebnis

- **479 tatsächlich ausgeführte JVM-Tests, 0 Fehler, 0 übersprungen.**
- Golden-Korpus DE196/EN192 (vorher DE178/EN177): +33 Satz-/Uhrzeitvarianten, zusätzlich 9 Kompositionstests.
- Nutzerbeispiel „Ich bin gerade in Köln kannst du mir sagen wie das Wetter morgen hier wird“
  liefert `WEATHER`, `Köln`, morgen/`DAY`, keine Rückfrage.
- Expliziter Wetterort übersteuert einen Hintergrundort. Unaufgelöstes „hier“/„dort“ und mehrere
  gleichrangige Ortskandidaten fragen zurück, ohne Standardort-Fallback.
- Verschiedene Zeitkandidaten fragen zurück, auch wenn die erste Zeit wiederholt wird und erst die
  dritte Zeit abweicht. Unbekannte Zahlwort-Schreibweisen ergeben keine geratenen ausführbaren Wecker.
- `:app:testDebugUnitTest :app:assembleDebug`: **BUILD SUCCESSFUL in 1m56s**, 176 Tasks,
  16 ausgeführt / 160 aktuell. Vollständiger Unit-Test-Task lief (kein UP-TO-DATE).
- ARM64-Debug-APK, minSdk28 / targetSdk36, `app.iris.assistant.debug`, `4.2-debug` / Code19.
- Signatur v2 und 16-KB-ZIP-Ausrichtung geprüft. 216582731 Bytes.
- SHA-256: `a18ab342abb3f9ff83ae8cebc1b4cb92ddba05e80806401d4983243e13bde552`.
- Lokale APK: `/workspace/iris-natural-phrases-debug.apk`, nicht im Git-Commit.
  Die vorher bereitgestellte APK mit SHA45a76286… bleibt unverändert.

## Vorgehen / Belege

Neue Golden-Beispiele zuerst gegen den alten Parser ausgeführt: erwartete Fehler dokumentiert in
`natural-phrases-test-first.log`. Satzteil- und Referenzlogik ergänzt; ein weiterer Testlauf fand den
noch am Ortsnamen hängenden Artikel in „in Köln das Wetter“. Satzteilgrenze korrigiert. Vollständige
Suite danach grün, weitere Alternative mit wiederholter erster Uhrzeit abgesichert und final erneut
vollständig geprüft. Keine fehlgeschlagenen Durchläufe als bestanden gemeldet.

```sh
cd dicio
./gradlew :app:testDebugUnitTest :app:assembleDebug --no-daemon --max-workers=1 \
  -Dorg.gradle.jvmargs=-Xmx1536m -Pkotlin.compiler.execution.strategy=in-process \
  -I ../tools/dev/gradle-init-maven-mirror.gradle
```

JDK21 mit verfügbarer JDK17-Toolchain, SDK36/NDK26.3.11579264/CMake3.22.1 wie im vorherigen Bericht.
Belege: `natural-phrases-build.log`, `natural-phrases-junit/`, `natural-phrases-results.json`,
`natural-phrases-apk-static.log`. Logs hinsichtlich Leerzeichen am Zeilenende normalisiert.
Statische APK-Prüfung: `tools/dev/verify-test-apk.sh <apk>`.

## Grenzen / Geräteabnahme

Kein Gerät angeschlossen. Keine STT-, TTS-, Breezy-, Wecker- oder Navigationstests dieser APK auf
Pixel/GrapheneOS. Instrumentierungscode in der vorherigen UI-Fassung kompiliert, hier nicht erneut
kompiliert und weiterhin nicht ausgeführt. Echte Köln-/Paris-Daten benötigen weiterhin konfigurierte und aktualisierte Breezy-Orte.

Noch kein allgemeiner Fuzzy-Matcher, kein dauerhaft oder über mehrere Befehle gemerkter Standort.
Bekannte Grammatiken werden erweitert; beliebige Umschreibungen, Zahlwortfehler, Verneinungen und
regionale Uhrzeitformen sind nicht allgemein abgedeckt. Weiterer Ausbau: `docs/NLU_EVOLUTION.md`.
Manuell zu prüfen: neue Abschnitte in `TESTANLEITUNG.md`, insbesondere Rückfrage → Orts-/Zeitantwort
mit erhaltenem Datum und ohne unbeabsichtigten Wecker.
