# Sprachvarianten, eigene Aktionen und Musik: tatsächliche Prüfung

Stand 02.11.2026, Entwicklungsbranch codex/iris-shortcuts-music.

- Lokaler Abschluss: `:app:testDebugUnitTest :app:compileDebugAndroidTestKotlin`, erfolgreich2m13s.
  678 JVM-Tests, 0 Fehler, 0 übersprungen. Frühere fehlerhafte Läufe632/1 und659/1 wurden nicht als
  Erfolg gewertet: Consent-Template über200 Zeichen sowie JVM/Android-Unicode-Wortgrenze korrigiert.
- Native Host-ICU76: 78 echte Parser-/Sprachhüllen-Muster und5 Unicodefälle grün; negative Kontrolle
  Java-Flag wird abgelehnt. Hostprüfung ist kein Android-Gerätetest.
- Rust-GitHub-Lauf https://github.com/madebycli/Iris/actions/runs/41546800365 erfolgreich: synthetische
  deterministische Signatur (1Hosttest), JNI-ARM64/API28-Build, 16-KB-LOAD-Ausrichtung ausgegeben.
  Noch kein JNI-Aufruf auf Android oder tatsächlicher Songabgleich bestanden.
- Keine physischen Geräte/Emulatoren angeschlossen. Audio/STT/TTS, App-Shortcuts, Panelauflösung,
  Kalenderprovider-Schreiben/MediaSession/Clock/Breezy auf Pixel müssen vom Nutzer nachgetestet werden.
- Zusätzliche 19 Sprachfälle geprüft: eingeklammerte Frage, verschiedene Musikfragen und klare Trennung
  aktueller Medienmetadaten versus Umgebungs-Erkennung, keine Aufnahme bei App-/Such-/Anrufwunsch.
- APK-Gesamtbuild und öffentliche Release-Hashprüfung folgen; keine ungebauten Binärdateien ausliefern.

Vorheriger627-Build tatsächlich erfolgreich: https://github.com/madebycli/Iris/actions/runs/41540342450
Release iris-test-3-74cfd813; SHA7328acd364a60d05375452c6f53efae81c0d0dadcf509cfd964a8752095e1282.
Öffentliche Assets vollständig gelesen, Größe216911423Bytes. Kein Nachweis neuer Musikfunktionen darin.
