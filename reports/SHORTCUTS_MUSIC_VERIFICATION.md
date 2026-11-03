# Abschließende GitHub-Auslieferung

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

Sanitisierter öffentlicher Integritätsnachweis: `reports/MUSIC_RELEASE_INTEGRITY.json`.
Frühere abgebrochene CI-Läufe 41547618686 und 41548169002 sind keine erfolgreichen APK-Builds;
Lauf 41549047756 bestand 678 Tests/Build/Signatur, scheiterte aber bei Release-Erstellung mit HTTP 403.
Vor dem finalen Publish wurde das vorhandene Tag mit Benutzer-Git-Rechten angelegt; Lauf 41550682480
veröffentlicht erfolgreich. Diese Beobachtung ist kein allgemeiner Permission-/Produktionsfreigabenachweis;
Auslieferung ausschließlich aus erfolgreichem Lauf 41550682480. Kein echter Song-/Geräteerfolg behauptet.

---

# Sprachvarianten, eigene Aktionen und Musik: tatsächliche Prüfung

Stand 02.11.2026, Entwicklungsbranch codex/iris-shortcuts-music.

- Lokaler Abschluss: `:app:testDebugUnitTest :app:compileDebugAndroidTestKotlin`, erfolgreich in 2m13s.
  678 JVM-Tests, 0 Fehler, 0 übersprungen. Frühere fehlerhafte Läufe632/1 und659/1 wurden nicht als
  Erfolg gewertet: Consent-Template über 200 Zeichen sowie JVM/Android-Unicode-Wortgrenze korrigiert.
- Native Host-ICU76: 78 echte Parser-/Sprachhüllen-Muster und5 Unicodefälle grün; negative Kontrolle
  Java-Flag wird abgelehnt. Hostprüfung ist kein Android-Gerätetest.
- Rust-GitHub-Lauf https://github.com/madebycli/Iris/actions/runs/41546800365 erfolgreich: synthetische
  deterministische Signatur (1Hosttest), JNI-ARM64/API28-Build, 16-KB-LOAD-Ausrichtung ausgegeben.
  Noch kein JNI-Aufruf auf Android oder tatsächlicher Songabgleich bestanden.
- Keine physischen Geräte/Emulatoren angeschlossen. Audio/STT/TTS, App-Shortcuts, Panelauflösung,
  Kalenderprovider-Schreiben/MediaSession/Clock/Breezy auf Pixel müssen vom Nutzer nachgetestet werden.
- Zusätzliche 19 Sprachfälle geprüft: eingeklammerte Frage, verschiedene Musikfragen und klare Trennung
  aktueller Medienmetadaten versus Umgebungs-Erkennung, keine Aufnahme bei App-/Such-/Anrufwunsch.
- Gesamtbuild und Release-Abschluss: siehe folgenden Abschlussnachweis.

Vorheriger627-Build tatsächlich erfolgreich: https://github.com/madebycli/Iris/actions/runs/41540342450
Release iris-test-3-74cfd813; SHA7328acd364a60d05375452c6f53efae81c0d0dadcf509cfd964a8752095e1282.
Öffentliche Assets vollständig gelesen, Größe216911423Bytes. Kein Nachweis neuer Musikfunktionen darin.

## Tatsächliche externe Protokollprüfung

Ein einzelner HTTP-Request mit der **synthetischen 12-Sekunden-Tonfolge** des Rust-Hosttests wurde
von der Entwicklungsumgebung an denselben Shazam-Endpunkt mit demselben ehrlichen Iris-User-Agent,
Millisekunden-Zeitstempel und tatsächlicher Zeitzone gesendet. HTTP 200, gültiges JSON und leere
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
fehlend. Letzter lokaler Lauf 2m16s: **679 Tests/0 Fehler/0 übersprungen**, AndroidTest kompiliert,
Host-ICU unverändert78 Muster/5 Fälle. Nur ein neuer Regressionstest, keine neue Gerätebehauptung.
