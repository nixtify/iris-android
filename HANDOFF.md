# Aktuell: Sprachvarianten, Musik und eigene Aktionen (02.11.2026)

Branch `codex/iris-shortcuts-music`, von `codex/iris-dialogue-expansion`; main unverändert.
**659 JVM-Tests, 0 Fehler/übersprungen**, AndroidTest-Kotlin kompiliert (2m17s). Host-ICU76 prüft
65 tatsächliche Muster/5 Unicode-Fälle einschließlich negativer Kontrolle. Keine Pixel-Gerätetests.
GPL-Fingerprint: separater GitHub-Lauf41546800365 erfolgreich, 1 deterministischer Rust-Hosttest
und ARM64/API28-Kompilierung. Neuer APK-Gesamtbuild/Signatur/Veröffentlichung noch ausstehend.

Neu: freundliche DE/EN-Sprachhülle und konservative Tippfehlerregeln vor den vorhandenen Skills;
Titel/Namen/Suchtexte schützen, verneinte Aktionen nicht ausführen. Eigene Datenaktionen für Apps,
Webseiten, öffentliche statische/CREATE_SHORTCUT-Verknüpfungen mit Varianten/Bestätigung und Logos.
Neun Settings-Bereiche, keine zusätzliche Setupseite. Android-Einstellungspanels und echte freigegebene
Systemzustände; keine privilegierten Toggles oder Standard-Launcher-Rolle.

Neuer Nutzerauftrag hebt „Musikerkennung nur planen“ auf: GPL-Audile/SongRec-Kern eingebettet;
8 Sekunden sichtbare Aufnahme, nur Fingerprint/Metadaten an optionalen Shazam-kompatiblen Dienst
nach Zustimmung. Cover/Trackdaten echt, Musik-App-Knöpfe als Suche bezeichnet. Kein Hintergrunddienst,
Abbruch beim Verlassen. Kein erfolgreicher Live-Song-/Audio-/Gerätetest behauptet.
Vertrag: `docs/MUSIC_RECOGNITION.md`; Fähigkeiten/Plan: `docs/CAPABILITIES.md`,
`docs/roadmap/IRIS_EXPANSION.md`. Tasks.org/Notizen/persistenteTimer/RemoteInput und private Usage/
Kiyori/Untis-Verträge bleiben offen, fremde Repositories unverändert. Nachfolgende ältere Stände
sind historisch und ersetzen diese Angaben nicht.

## Neue Code-Einstiege und Build

- `iris/language/`: Envelope/CommandCorrections/Paraphrases vor NLU und altem SkillRanker.
  Unicode-Grenzen über `nluRegex`, keine Java-only-Flags. Keine unscharfe Bestätigung.
- `iris/shortcuts/`: private Datenkonfiguration, eindeutige Varianten, immer bestätigen bei Tippfehler,
  öffentliche Metadaten/Intent-Sanitizer, keine ausführbaren Extensions. `ui/IrisUserActions.kt` Editor.
- `iris/device/`: Systemsprache und Panels, echte WiFi/Airplane/BatterySaver-Zustände.
- `iris/music/`: AudioRecord in sichtbarer Einmalsitzung, JNI/HTTP, strukturierte Trackkarte. Lifecycle
  in MainActivity; Eingaben im Evaluator serialisiert, neue Eingabe bricht Musik ab.
- `third_party/audile-songrecfp/`: unveränderliche Herkunft, GPL-Lizenz, JNI-Namensänderung/Hosttest.
  Rust1.95.0: **erst `tools/dev/build-music-fingerprint.sh`**, dann Gradle wie unten. Ohne gebaute
  `libsongrecfp.so` schlägt APK-Mergen absichtlich fehl. Unit-/Kotlin-Tests gehen ohne Rustbibliothek.
- `.github/workflows/test-apk.yml`: baut Rust + App, prüft native Lizenz im APK, veröffentlicht
  APK/Prüfberichte als Release-Assets auf Push nach `codex/apk-release-workflow`.

Vorherige 627er-Auslieferung ist tatsächlich verfügbar:
https://github.com/madebycli/Iris/releases/tag/iris-test-3-74cfd813
SHA `7328acd364a60d05375452c6f53efae81c0d0dadcf509cfd964a8752095e1282` (216911423 Bytes).
CI41540342450 erfolgreich, öffentliche Assets gelesen/geprüft. Dies ist noch **ohne** die neuen
Musik-/Shortcut-Funktionen. Aktueller Download wird nach dem nächsten Gesamtlauf aktualisiert.

## Aktueller Ausbau: codex/iris-dialogue-expansion

627 Unit-Tests grün, AndroidTest-Kotlin kompiliert, Host-ICU39 Muster/5 Fälle. Kein Pixel angeschlossen.
`docs/roadmap/IRIS_EXPANSION.md` ist der neue große Plan; `docs/CAPABILITIES.md` trennt heutige
Befehle von Zielen. `reports/DIALOGUE_EXPANSION_VERIFICATION.md` enthält reale Prüfungen/Grenzen.

Neue Code-Einstiege:
- `iris/dialogue/`: kontextlokale Ja-/Nein-/Ordinalantworten, konservative Kontaktrangfolge, lazy TTL.
- `SkillEvaluator`: offene Rückfrage bei Fehler behalten, Abbruch/Topicwechsel; Originalfrage wiederholen.
- `iris/actions/`: Extras-Parser, Suchpresets/Browser, begrenzter Rechner, Akku, echte MediaSessions,
  StructuredOutput für Situation + Fakten. Neue Datenmodule enthalten keinen LLM-Pfad.
- `iris/calendar/`: Entwurf/Provider/Kalenderwahl/Bestätigung. READ vor Abfrage, WRITE erst nach
  Zustimmung; einmalige Schreibentscheidung und Rücklesen. Provider-/Audio-/Geräteprüfung offen.
- `iris/alarm/ClockPlan`, `classic/AlarmActions`: neue Alarme an Google Clock. Nicht darstellbare
  einmalige Daten ausdrücklich ablehnen; Listen nur in Google Clock. Alte native Alarme nicht löschen.
- `IntentRouter` gibt benannte Timer weiter; der alte Dicio-Timer ist weiterhin prozessgebunden.
- Audile/Tasks/Usage/Kiyori/Untis-Verträge im Plan; fremde Repositories nicht ändern. Musikerkennung
  ausdrücklich nur planen. Weiter: echte Pixel-Abnahme und danach persistente Timer/Tasks.org.

## Aktuelle GitHub-Testfassung

Commit `a6a6a866`, [PR #4](https://github.com/madebycli/Iris/pull/4), [Release](https://github.com/madebycli/Iris/releases/tag/iris-test-2-a6a6a866).
531 JVM-Tests grün; AndroidTest-Kotlin kompiliert, Host-ICU/ARM64-APK/Signatur/ZIP-Ausrichtung geprüft.
Öffentliche APK vollständig gelesen, SHA `24750e48f0cd3618288ca7a0d88f0bf2765953a4f070e989d3896eea481dfac8`. Keine Pixel-Gerätetests.
[Prüfbericht](reports/ESSENTIAL_SETUP_VERIFICATION.md), [Installation](docs/GITHUB_DOWNLOAD.md).

# Übergabe (02.11.2026)

Aktiv: `codex/iris-essential-setup`, ursprünglich `claude/iris-llm-first`, nicht main. Lies zuerst
`.ai/CONTEXT.md`, `PLAN.md`, `docs/ALEXA2_PLAN.md`; aktuellen Prüfbericht und `IMPLEMENTATION_STATUS.md` beachten.
Kein LLM; Wetter nur aus Breezy/Gadgetbridge. Quellen, Testwerkzeuge und Lizenzen erhalten.

## Einrichtung/Absturzkorrektur

- `iris/ui/IrisSttSetup.kt`: nur Mikrofon + originales Modellmanagement; Weiter erst bei tatsächlich
  installiertem aktivem Modell; keine Tastatur-/System-STT-Rollen.
- `IrisEssentialSettings.kt`: Iris-spezifische Auswahl vorhandener Einstellungsbausteine. Gemeinsames
  Design bleibt im STT-Appearance-Store; Dicio-Sprache und Skills bleiben Backend-Einstellungen.
- `tts/ui/onboarding/OnboardingScreen`: Hilt-ViewModel aus NavBackStackEntry; `assistantOnly` zeigt
  ausschließlich EnginePick/Installing/ChooseVoice. Stimme/defaultVoiceId und Abschluss vor Verlassen
  speichern; keine Batterie-/Benachrichtigungs-/Standardengine-Abfragen.
- `iris/nlu/NluRegex.kt`: Android ICU unterstützt Java-Flag `(?U)` nicht. Explizite Unicode-Grenzen
  statt JVM-Flag, begrenzter Cache. Golden-Tests exportieren echte Muster; `tools/dev/check-android-regex.py`
  prüft sie mit nativem Host-ICU (kein Gerätetest). Android-Korpus-/Navigationsregression ergänzt.
- Kundendatei nur diagnostisch gelesen, nicht eingecheckt. Bereinigte Stackursachen im neuen Bericht.

## Aktuelle Code-Einstiege

- `MainActivity`: einziges sichtbares Hauptfenster/Marmalade-Theme. STT-/TTS-/Iris-Settings-Activities
  sind Kompatibilitätsweiterleitungen; IME und externer STT-Dienst sind im App-Manifest deaktiviert; interne TTS-Bindung bleibt.
- `iris/ui/IrisRoot.kt`: gemeinsamer NavHost, Home/Settings, echte Aufnahme-/TTS-Zustände, Beispiele
  als Entwürfe, Einrichtung mit Wiederaufnahme der gespeicherten Phase. `SetupProgress` zählt die
  zwei Iris-STT- und drei TTS-Schritte plus Start/Sprachtest (7).
- Je `marmalade-{stt,tts}/…/ui/IrisDestinations.kt`: Originalseiten im gemeinsamen Graph, Routen
  `stt/…`, `tts/…`. Top-Level-Originalseiten haben nun Zurück. STT-/TTS-Schritte nutzen ihre ursprüngliche
  Back-Logik auch über den gemeinsamen Toolbar-/System-Back.
- `iris/ui/ConnectionSettings.kt`: reale Weckerfreigaben/Systemlinks; Breezy-Opt-in, Cache-Datenstand,
  Stundenanzahl, Löschen und Zeitzone. Dicio-Wetterstandardort/Einheiten bleiben dieselben Preferences.
- `iris/weather/BreezyData.kt`: begrenzter Gzip/JSON-Parser, Kelvin/Unix-Sekunden, max.192 Stundenzeilen.
  `BreezyReceiver.kt`: passiver Opt-in-Receiver und private Cacheablage, kein HTTP oder Polling.
- `iris/weather/WeatherForecast.kt`: **reine, mit injizierter Uhr geprüfte** Stunden-/Tagesauswahl und
  Ergebnis-Situationen/Slots. Lücken/Duplikate/ungültige Zeitstempel/Zeitzonen-Mehrdeutigkeiten werden
  nicht interpoliert. `WeatherAnswer.kt` ist nur Android-Preferences-/Persona-Adapter.
- `iris/speech/SpeechSession.kt`: bounded cold queue (8), tatsächliche Start-/End-/Fehlerereignisse,
  entwertete alte IDs/Callbacks nach Stop/Close. `AndroidTtsSpeechDevice` marshalt auch Aufrufe des
  Evaluator-Threads auf Main. `SpeechOutputDeviceWrapper.phase` liefert UI-Zustände ohne Polling.
- `iris/nlu/`: Normalizer/Slot-Extraktoren/Router; `IntentBridge` vor Dicio SkillRanker. Bei
  `PLACE_UNCLEAR` zwingende Rückfrage vor Standardort-Fallback. Expliziter Anfrageort hat Vorrang
  vor „Ich bin in …“. Keine mehrturnige Standort-Erinnerung, kein allgemeiner Fuzzy-Matcher.
- `iris/alarm/`: datierte einmalige `setAlarmClock`-Alarme; UI-Klingelseite über FSI/Notification,
  kein Dauerdienst. Bestätigung nur via `getNextAlarmClock`, DST-Lücken/Mehrdeutigkeiten abgelehnt.
- `SpokenOutput`: gesprochene Persönlichkeitsantwort im Chat, ursprüngliche Skill-Karten und
  Backend-Konversationen bleiben erhalten. Situationen/Slot-Regeln: `iris/agent/PersonaPack.kt`.

Appearance: STT/TTS lesen dieselben Theme-Schlüssel im TTS-Preferences-Store; alte getrennte STT-
Farbwahl wird nicht migriert. WakeService/Boot-Dauerlauschen und TTS-Keepalive deaktiviert. Originale
Modelle/Stimmen/Reader/Diktat/Effekte/Benchmarks bleiben verfügbar. Keine Modellvorladung im Application-
Start. Explizite externe TTS-/Diktat-/Download-Sitzungen behalten ihre Originallebensdauer.

## Build

JDK21 und JDK17, SDK36, NDK26.3.11579264, CMake3.22.1. Compose-BOM muss für alle Module identisch bleiben.
Maven-429: vorhandenes `tools/dev/gradle-init-maven-mirror.gradle` verwenden. Espeak-Nested-Gitignore
hatte CMakeLists ausgeschlossen; alle bereits wiederhergestellten Lizenz-/Builddateien erhalten.

```sh
cd dicio
./gradlew :app:testDebugUnitTest :app:assembleDebug :app:compileDebugAndroidTestKotlin \
  --no-daemon --max-workers=1 -Dorg.gradle.jvmargs=-Xmx1280m \
  -Pkotlin.compiler.execution.strategy=in-process \
  -I ../tools/dev/gradle-init-maven-mirror.gradle
```

Auf dieser ressourcenbegrenzten Maschine: `. /workspace/toolchains/activate.sh`, danach JDK21 als
JAVA_HOME/PATH; dort sind JDK17/21-Toolchainpfade eingerichtet. Build-Verzeichnisse und Gradle-Caches
sind teilweise zwischen `/tmp` und `/workspace/scratch` verlinkt. Keine Cachepfade ins Git übernehmen;
bei fehlenden Tools neu einrichten. Keine Parallel-Builds; Platz vor neuer APK prüfen. Fertige APKs
werden zum Bereitstellen aus dem Build-Output verschoben, damit Folge-Builds alte Downloads nicht ändern.

528 Unit-Tests grün, Gesamtbuild und AndroidTest-Kotlin erfolgreich. APK-Signatur und ZIP-Ausrichtung
geprüft; Details/Prüfsumme: `reports/WEATHER_POLISH_VERIFICATION.md`, `artifacts/README.md`.
Kein Gerät: Instrumentierung nur kompiliert, **nicht ausgeführt**. Alte Dicio-Screenshotwerkzeuge
bleiben vorhanden, wegen ersetzter Drawer/Home mit `@Ignore` markiert. Aktueller UI-Smoke-Test:
`org.stypox.dicio.iris.IrisNavigationTest` (Navigation und Beispielentwurf).

## Nächster Schritt

M3: Kalender lesen und Terminanlage mit expliziter Bestätigung, erst dann speichern; passende
Runtime-Berechtigungen. Vorlagen `dicio/app/src/ai-disabled/…/tools/AndroidTools.kt` nur bei Bedarf lesen.
Parallel bleibt die notwendige Pixel-Abnahme offen: STT/TTS-Erststart, Wiederaufnahme/Rotation,
Breezy Paris/Köln-Stundenwerte und Alarm bei Sperre/Neustart. Kein voller M0–M7-Abschluss, keine
Pixel-Latenz-/Akkuwerte. Pop-up, Release/R8 und breiter Fuzzy-/Grammatik-Ausbau bleiben Folgearbeit.

Direkte Release-Asset-Uploads aus der Arbeitsumgebung scheitern mit HTTP401. **Gelöst über GitHub Actions:**
Workflow auf eigenem `codex/apk-release-workflow`, Build/528 Tests/Signatur erfolgreich; installierbare
APK öffentlich unter https://github.com/madebycli/Iris/releases/download/iris-test-1-fc888ac7/iris-test-arm64.apk.
Details `docs/GITHUB_DOWNLOAD.md`, `reports/GITHUB_APK_DELIVERY.md`, Draft-PR #3. CI-Debugsignatur
kann von lokalen Builds abweichen; spätere dauerhafte Signaturverwaltung bleibt offen. App-Code bleibt
079a686b / PR #2. Kein Merge nach main, keine APKs oder Signierschlüssel committen.
