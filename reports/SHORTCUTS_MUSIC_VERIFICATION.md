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

## Tatsächliche externe Protokollprüfung

Ein einzelner HTTP-Request mit der **synthetischen 12-Sekunden-Tonfolge** des Rust-Hosttests wurde
von der Entwicklungsumgebung an denselben Shazam-Endpunkt mit demselben ehrlichen Iris-User-Agent,
Millisekunden-Zeitstempel und tatsächlicher Zeitzone gesendet. HTTP200, gültiges JSON und leere
`matches`-Liste: erwarteter **kein Treffer**, kein erfundener Song. Keine Mikrofonaufnahme und keine
Nutzerdaten. Sanitisiertes Ergebnis: `reports/SHAZAM_SYNTHETIC_PROTOCOL.json`. Dies prüft die
aktuelle HTTP-Verträglichkeit, **keine** reale Musikerkennung oder Android-JNI-/Mikrofon-Laufzeit.

`javap` bestätigt `static native String fromPcm16Mono16kHz(short[])` an genau der registrierten
JNI-Klasse. Rust-Bericht zeigt alle LOAD-Segmente mit0x4000. Auch dies ersetzt keinen Gerätetest.

## Lizenz- und Quellprüfung

36 registry-Abhängigkeitsarchive anhand Cargo.lock-SHA256 geprüft, MIT/Apache/Unlicense/Unicode-
Nachweise gesammelt, plus Rust1.95.0-Laufzeittexte und GPL-Kernnachweis. Offline im About-Menü;
APK-Prüfung verlangt alle drei Notice-Assets und die JNI-Bibliothek. Wiederholbarer Sammler:
`tools/dev/collect-rust-notices.py`. Keine Änderungen an privaten App-Repositories.

## Abschließende Metadatenregression

Androids org.json kann JSON-Null/Zahlen anders als die JVM-Bibliothek in Strings umwandeln. Titel/
Interpret werden deshalb ausdrücklich als vorhandene Strings gelesen. Regression: null-Titel mit
leeren Matches bleibt NoMatch, Zahl als Titel ist fehlerhafte Antwort, fehlender Interpret bleibt
fehlend. Letzter lokaler Lauf2m16s: **679 Tests/0 Fehler/0 übersprungen**, AndroidTest kompiliert,
Host-ICU unverändert78 Muster/5 Fälle. Nur ein neuer Regressionstest, keine neue Gerätebehauptung.
