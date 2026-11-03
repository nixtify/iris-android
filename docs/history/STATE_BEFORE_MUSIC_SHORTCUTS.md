# Historische Übergabe vor der abschließenden Musik-/Shortcut-Auslieferung

Die folgenden Stände sind historisch; aktuelle Angaben stehen in den jeweiligen Frontdateien.


## Früher: .ai/CONTEXT.md

# Aktuell: Sprachvarianten, Musik und eigene Aktionen (02.11.2026)

Branch `codex/iris-shortcuts-music`, von `codex/iris-dialogue-expansion`; main unverändert.
**678 JVM-Tests, 0 Fehler/übersprungen**, AndroidTest-Kotlin kompiliert (2m13s). Host-ICU76 prüft
78 tatsächliche Muster/5 Unicode-Fälle einschließlich negativer Kontrolle. Keine Pixel-Gerätetests.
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

# Neuer Nachtrag: codex/iris-shortcuts-music

Vom geprüften App-Commit 74cfd813 (627 Tests). Nutzer setzt Ausbau fort: mehr Paraphrasen/ASR-
Fehlerregeln, eigene App-/Shortcut-Aktionen, Systemeinstellungen, Shazam-Erkennung und native
Ergebniskarte mit Cover/Musikdienst-Links. Damit ist die vorherige Zurückstellung der Musikerkennung
überholt. Vor nötiger Audile-Einbettung wurde bereits informiert; neuer Auftrag fordert Shazam.
Weiterhin kein Laufzeit-LLM, keine Änderungen an AI Usage/Kiyori, keine vorgetäuschten Systemtoggles
oder generellen Sprachverständniszusagen. Aktuelle APK627 wird gerade per GitHub gebaut; neue
Änderungen separat auf diesem Branch prüfen. Alte Informationen unten sind bei Widerspruch überholt.

# Aktueller Ausbau: codex/iris-dialogue-expansion (02.11.2026)

Von codex/iris-essential-setup, nicht main. Neuer großer Plan: docs/roadmap/IRIS_EXPANSION.md;
aktuelle Befehle/Status: docs/CAPABILITIES.md. Nutzer will kein Laufzeit-LLM, sondern Daten-/Regel-/
Dialogausbau, Ja/Yeah/Y-A, Auswahl „den ersten“, mehr echte Fähigkeiten und sprechbare Antworten.
**Musikerkennung/Audile jetzt ausdrücklich nur planen**, keinen Code einbetten, keine App öffnen/Audio
senden. Audile hat im geprüften Stand keinen exportierten Erkennungsdienst/Rückgabevertrag.
**AI Usage und Kiyori nur lesen, dort keinerlei Code verändern.** Fremde Tokens/private Dateien nicht lesen.

Implementiert: iris/dialogue (kontextgebundene Antworten, konservative Namen, lazy5min), Extras mit
Rechner/Suchpresets/Web/MediaSessions/Musiksuch-Intent/Akku/Notif-Filter, Kalenderprovider mit Auswahl/
Entwurf/Bestätigung/READ-dann-WRITE/Rücklesen, Google Clock als Weckerziel. Alte native Alarme nur
weiter erhalten/löschbar. Android kann keine vollständige Google-Liste oder beliebige einmalige Daten
übergeben: niemals weekly als Ersatz setzen oder nur Übergaben als bestätigt bezeichnen.
Bisherige Timer bleiben prozessgebunden; Namen/Listenfragen verbessert, Persistenz offen.

627 JVM-Tests grün, AndroidTest-Kotlin erfolgreich (Abschlusslauf 2m03s). Host-ICU76:39 Muster/5 Fälle.
Kein Gerät, keine Pixel-/Provider-Schreib-/Audio-/Anruf-/Medien-/Breezy-Abnahme. Neue APK über
Workflow-Branch bauen, öffentliche Assets/Hash prüfen. Bericht reports/DIALOGUE_EXPANSION_VERIFICATION.md.
Tasks.org API v0 gefunden, noch nicht eingebaut; Usage/Kiyori/Untis/RemoteInput/persistenteTimer/
generischesFuzzy/Extensions Folgearbeit. Nachfolgend Kontext des Vorgängers, soweit nicht überholt.

# Iris-Projektkontext (02.11.2026)

Aktiv `codex/iris-essential-setup`, von `codex/apk-release-workflow`; ursprünglich
`claude/iris-llm-first`. Nicht auf main arbeiten. Plan: `PLAN.md`, `docs/ALEXA2_PLAN.md`.
App-Commit `a6a6a8662db4af7749cb00e80f0c3b9c6137f0ce`, PR https://github.com/madebycli/Iris/pull/4.

## Neueste Nutzerpräferenz

Nur Iris-relevante Settings und kurze Einrichtung; das ersetzt frühere Vorgaben zur Anzeige aller
Original-Marmalade-Seiten. Quellen/Lizenzen/Testwerkzeuge bleiben. Einrichtung maximal sieben Seiten:
Start → Mikrofon → STT-Modell → TTS-Modell → Download → Stimme → Sprachtest. Originale Modell-/
Download-/Stimmenbausteine wiederverwendet. Keine Tastatur, externe STT-Rolle, System-TTS-Standardwahl,
Akku-Ausnahme oder Reader-Einrichtung. IME/externer RecognitionService/Keepalive im Manifest disabled,
interne MarmaladeTtsService aktiv. Nur ein MainActivity/NavHost/Theme; Dicio-Home/Drawer unsichtbar.
Acht Settings-Bereiche: Sprache/Design, STT, TTS, Skills/Rechte, Persönlichkeit, Wecker, Breezy,
Über/Lizenzen. Debug-Testwerkzeuge separat. Kein leeres AI-Menü. Kein LLM.

## Gemeldete Abstürze und Korrektur

Nutzerlog: TTS-OnboardingViewModel wurde ohne Hilt/leeren Konstruktor erzeugt; Defaults auf Hilt
umgestellt. Zweiter Fatal: Java-Flag `(?U)` wird von Android ICU abgelehnt. `iris/nlu/NluRegex.kt`
setzt explizite Unicode-Grenzen/Klassen und begrenzten Cache ein. Alle NLU-Regeln verwenden den Helper.
Regression: JVM-Korpus exportiert echte Muster; `tools/dev/check-android-regex.py` prüft Host-ICU
inklusive negativer Kontrolle. Android-Korpus-/TTS-Navigationstests ergänzt. Kundenlog nicht committet.
Code-Einstiege: `HANDOFF.md`, `iris/ui/IrisSttSetup.kt`, `IrisEssentialSettings.kt`, TTS-Onboarding
`assistantOnly`. Gewählte Defaultstimme und Abschluss vor Verlassen speichern.

## Tatsächliche Prüfung und Download

531 JVM-Tests / 0 Fehler / 0 übersprungen, Golden DE202/EN198. AndroidTest-Kotlin kompiliert.
Host-ICU76 lokal: 38 reale Muster / fünf Unicode-Fälle bestanden, negative Kontrolle abgelehnt.
GitHub-Gesamtbuild/Signatur v2/16-KB-ZIP-Ausrichtung erfolgreich:
https://github.com/madebycli/Iris/actions/runs/41515212852
Release: https://github.com/madebycli/Iris/releases/tag/iris-test-2-a6a6a866
APK: https://github.com/madebycli/Iris/releases/download/iris-test-2-a6a6a866/iris-test-arm64.apk
SHA `24750e48f0cd3618288ca7a0d88f0bf2765953a4f070e989d3896eea481dfac8`, 216762955 Bytes. Öffentlichen Download vollständig gelesen und Hash geprüft.
CI-Debugsignatur kann wegen abweichender alter Signatur eine Neuinstallation verlangen (Datenverlust).
Kein dauerhafter Signierschlüssel verfügbar. APKs/Schlüssel nie committen. Bericht
`reports/ESSENTIAL_SETUP_VERIFICATION.md`, Installations-/Handtests `TESTANLEITUNG.md`.
**Kein Gerät angeschlossen.** Keine Pixel-/Mikrofon-/TTS-/Breezy-/Wecker-/Akku-/NPU-Abnahme.
Host-ICU ist kein Android-Gerätetest; ZIP-Ausrichtung belegt keine vollständige native ELF-Kompatibilität.

## Architektur und offene Arbeit

Marmalade STT → deterministische DE/EN-Iris-Slots → Dicio-Fallback/Skills → Marmalade TTS.
`iris/speech/SpeechSession`: bounded Cold-Queue, echte Start-/Endereignisse, Stop/Close entwerten
Callbacks; Android-TTS-Adapter marshalt nach Main. Kein WakeService/Keepalive und keine Vorladung
bei geschlossener App. Bestehende Skills/Netzanforderungen bleiben; lokale Modelle nach Download offline.
Wetter nur Breezy/Gadgetbridge, kein eigener Dienst/Geocoder. `WeatherForecast` prüft echte Tages-/
Stundenfelder, keine Interpolation oder erfundene Werte; global konfigurierte Zeitzone bleibt Grenze.
Vertrag `docs/BREEZY_WEATHER.md`. Keine Behauptung von Weckererfolg ohne Systembestätigung.
Satzteil-/Ortsbezug im selben Satz, Rückfragen bei Mehrdeutigkeit; kein allgemeines Fuzzy Matching
oder mehrturniger Standort-Kontext. Persönlichkeiten über PersonaPack/Situationen und echte Werte.

Zuerst neue Einrichtung/Audio auf dem Pixel nachtesten. Nächster Funktionsschritt M3 Kalender:
Provider-Lesen, Rechte, echte Daten, beschreibbare Kalender und explizite Terminbestätigung vor
Schreiben. Vorlagen bei Bedarf `ai-disabled/.../tools/AndroidTools.kt`. M0–M7 nicht insgesamt fertig:
Kalender/Tasks.org/Notizen, French, Release/R8, Pop-up und Pixel-Messungen offen. GPL-3.0 beachten.
GitHub-Veröffentlichungsworkflow auf `codex/apk-release-workflow`; Push baut/publiziert Prerelease,
Doku-Commits `[skip ci]` vermeiden Neubauten. Neue Arbeit auf eigenem Branch, main unberührt.

## Früher: IMPLEMENTATION_STATUS.md

# Aktuell: Sprachvarianten, Musik und eigene Aktionen (02.11.2026)

Branch `codex/iris-shortcuts-music`, von `codex/iris-dialogue-expansion`; main unverändert.
**678 JVM-Tests, 0 Fehler/übersprungen**, AndroidTest-Kotlin kompiliert (2m13s). Host-ICU76 prüft
78 tatsächliche Muster/5 Unicode-Fälle einschließlich negativer Kontrolle. Keine Pixel-Gerätetests.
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

# Aktuell: Dialoge, Alltagsadapter und Kalender (02.11.2026)

Branch `codex/iris-dialogue-expansion`. [Prüfbericht](reports/DIALOGUE_EXPANSION_VERIFICATION.md),
[Ausbauplan](docs/roadmap/IRIS_EXPANSION.md), [reale Befehle/Status](docs/CAPABILITIES.md).
**627 JVM-Tests grün**, AndroidTest-Kotlin kompiliert, Host-ICU39 Muster/5 Fälle grün.
Neue Funktionen sind implementiert/automatisch geprüft, **nicht auf einem Pixel abgenommen**.
APK-Gesamtbuild und GitHub-Veröffentlichung folgen. Neue Wecker jetzt ausdrücklich Google Clock;
API kann nur nächste Vorkommnis/Wecker, keine beliebigen einmaligen Daten oder komplette Fremdliste.
Kalenderzugriff mit Auswahl/Entwurf/Bestätigung/Provider-Rücklesen; keine Aussage garantierter Freizeit.
Tasks.org, Usage/Kiyori/Untis, WhatsApp-RemoteInput, langlebige Timer und generische Fuzzy-Dialoge
bleiben offen. Musikerkennung auf ausdrückliche Entscheidung nur geplant; kein Audile-Code eingebettet.
AI Usage/Kiyori nicht verändert. Nachfolgend historische Stände, kein Prüfbeleg der jetzigen Gerätefunktionen.

# Aktuell: Iris-Kurzeinrichtung und Android-Absturzregression

Aktiver Branch `codex/iris-essential-setup`, nicht main. Bericht:
[ESSENTIAL_SETUP_VERIFICATION.md](reports/ESSENTIAL_SETUP_VERIFICATION.md).

- **531 JVM-Tests, 0 Fehler/übersprungen**. AndroidTest-Kotlin kompiliert; kein Gerät angeschlossen.
- Host-ICU76 prüft 38 reale NLU-Muster + fünf Unicode-Fälle und die negative Kontrolle.
- STT→TTS-ViewModel-Erzeugung auf Hilt korrigiert; Java-only Regex-Flag durch Android-kompatible
  Unicode-Grenzen ersetzt. Das behebt die beiden Ursachen im eingesandten Log; Pixel-Nachtest offen.
- Maximal sieben Setup-Seiten; nur Mikrofon/Modell/Download/Stimme/Sprachtest. Keine Systemrollen,
  Tastatur oder Akku-Ausnahmen; Wecker/Breezy bei Bedarf.
- Acht relevante Settings-Bereiche plus Debug-Testwerkzeuge. Originalquellen/Lizenzen unverändert
  erhalten; IME/externer STT-Dienst/Keepalive deaktiviert, interne TTS-Bindung erhalten.
- GitHub-APK-Gesamtbuild/Signatur/16-KB-ZIP-Ausrichtung erfolgreich; öffentliche Assets vollständig
  gelesen und SHA verifiziert. [Neue Test-APK](https://github.com/madebycli/Iris/releases/download/iris-test-2-a6a6a866/iris-test-arm64.apk) · [Release](https://github.com/madebycli/Iris/releases/tag/iris-test-2-a6a6a866).
- APK-SHA `24750e48f0cd3618288ca7a0d88f0bf2765953a4f070e989d3896eea481dfac8`; CI-Debugsignatur, keine Pixel-Gerätetests.

Der folgende Stand dokumentiert den Vorgänger; der frühere erfolgreiche JVM-Lauf deckte den
nun gemeldeten Android-ICU-Absturz nicht ab. Alle weiterhin offenen Geräte-/Funktionsgrenzen bleiben.

# Tatsächlicher Stand (02.11.2026)

Aktiver Branch `codex/unified-voice-ui`, ursprünglich von `claude/iris-llm-first`; kein Merge nach main.
Neuester Bericht: [reports/WEATHER_POLISH_VERIFICATION.md](reports/WEATHER_POLISH_VERIFICATION.md).

## Geprüft

- **528 ausgeführte JVM-Tests / 0 Fehler / 0 übersprungen.** DE202/EN198 Golden-Zeilen,
  26 reine Wetter-/Zeitraumtests und 11 Sprachausgabe-Sitzungstests eingeschlossen.
- `:app:testDebugUnitTest :app:assembleDebug :app:compileDebugAndroidTestKotlin` erfolgreich
  im finalen Kontrolllauf in 2m04s; 193 Tasks, 18 ausgeführt / 175 aktuell. AndroidTest-Kotlin wurde zuvor erfolgreich neu kompiliert und war im Kontrolllauf aktuell.
- ARM64-APK debug-signiert (v2), minSdk28 / targetSdk36; 16-KB-ZIP-Ausrichtung geprüft.
- Sprachmatrix-Skript `--check` erfolgreich. Merged-Manifest-Prüfung im Bericht.
- **Kein Android-Gerät angeschlossen.** Keine Mikrofon-/TTS-, Breezy-, Wecker-, Navigations- oder
  Pixel-Performance-Abnahme. Instrumentierungscode kompiliert, nicht ausgeführt.

## Funktionen

| Bereich | Implementierter Stand | Noch offen |
|---|---|---|
| Home | ein Marmalade-NavHost, Du/Iris-Verlauf, Live-Text, Mikrofon/Stopp, Beispielentwürfe, Tastaturabstand | Geräte-/Layoutprüfung, Pop-up später |
| Einstellungen | Dicio-Sprache/Skills und originale STT-/TTS-Seiten im selben Menü | vollständige Übersetzungs-/Accessibility-Prüfung |
| Einrichtung | Originalschritte mit Gesamt-/Restzähler, gespeicherte Phase fortsetzen, konsistentes Zurück, klare Modellstatuswerte | Erststart/Rotation am Pixel |
| Sprachausgabe | eigene Marmalade-Engine; frühe Antworten puffern, echte Start-/Endereignisse, Stop/Close entwerten Callbacks | nativer Kaltstart-/Barge-in-Test und Latenzmessung |
| Verstehen | DE/EN Slots + Dicio-Fallback; Satzteile, Ortsbezug im selben Satz, Rückfragen bei verschiedenen Orten/Zeitangaben | allgemeines Fuzzy Matching, Verneinungen, breitere Uhrzeitgrammatik, mehrturniger Kontext |
| Wetter | Breezy-Import, jetzt/Tag/Stunde/Tageszeit/nächste Stunden; nur vollständige Datensätze, Temperatur-/Regenregeln, Cacheanzeige | echter Breezy-Roundtrip, Ortsaliase, Zeitzone je Ort, Wochenaggregation |
| Wecker | datierte einmalige AlarmManager-Wecker, geführte Freigaben, ehrlicher Bestätigungsstatus | Sperre/Ton/FSI/Neustart/entzogene Rechte am Gerät |
| Timer / übrige Dicio-Skills | bestehende Backend-Skills und interaktive Ausgaben erhalten | tatsächliche DE/EN-Geräteprüfung aller Skills |
| Kalender | Intents erkannt, Verfügbarkeit ehrlich verneint | M3: Provider-Lesen, Erstellen mit Bestätigung, Berechtigungen |
| Notizen / Tasks.org | noch nicht verdrahtet | deterministische Befehle; Vorlagen im ausgebauten Code |
| LLM | aus aktiven Source-Sets ausgebaut | spätere optionale Phase, derzeit kein Einbau |
| Leerlauf | kein WakeService, Keepalive deaktiviert, eigener TTS-Client beim Verlassen geschlossen, keine STT-Vorladung | tatsächliche Akku-/RAM-Messung |

## Meilensteine und Grenzen

M1 ist automatisch geprüft. M2 wurde auf ausdrücklichen Nutzerwunsch auf Breezy-Weitergabe umgestellt;
Geokodierung/eigener Wetterdienst entfallen. Neue Stunden-/Tageszeit-Auswahl ist implementiert und
JVM-geprüft, Geräteabnahme bleibt offen. M4/M5 sind implementiert/kompiliert, nicht am Gerät abgenommen.
M0-Geräteabnahme, M3 Kalender, restliche M6-Sprachprüfung und M7 Release/Pixel-Messungen bleiben offen.
Nicht alle Meilensteine als abgeschlossen melden.

Die originalen STT-JNI-Binaries und die gemeinsame ONNX-Version stammen aus dem Ausgangsstand;
Laufzeitkompatibilität der aktuellen APK ist noch nicht bestätigt. ZIP-Ausrichtung belegt keine
vollständige ELF-/Native-Kompatibilität. Keine Behauptung von NPU-Nutzung, null RAM oder gemessener Latenz.
Einige originale Marmalade-Texte sind noch nicht vollständig deutsch. Lokale Modelle arbeiten nach
Installation offline; Suche/Lyrics/andere Dicio-Onlinedienste behalten ihre bestehenden Netzanforderungen.

Historische Berichte bleiben unter `reports/` erhalten; frühere Pixel-Logs/LLM-Messungen betreffen
ältere APKs und sind kein Gerätetest dieser Version.

## Früher: HANDOFF.md

# Aktuell: Sprachvarianten, Musik und eigene Aktionen (02.11.2026)

Branch `codex/iris-shortcuts-music`, von `codex/iris-dialogue-expansion`; main unverändert.
**678 JVM-Tests, 0 Fehler/übersprungen**, AndroidTest-Kotlin kompiliert (2m13s). Host-ICU76 prüft
78 tatsächliche Muster/5 Unicode-Fälle einschließlich negativer Kontrolle. Keine Pixel-Gerätetests.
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

## Früher: TESTANLEITUNG.md

## Neue Sprachaktionen und Musikerkennung testen

**Kein Gerätetest wurde hier ausgeführt.** Erst Text, dann dieselben Sätze per Mikrofon testen:

1. „Hallo Iris, kannst du bitte Spotify öffnen?“, „Wettr morgen in Köln“, „Weckre morgen um 13 Uhr“.
   STT-Transkript kontrollieren. Wetter bleibt Breezy; falsche Namen/Orte dürfen nicht geraten werden.
2. Einstellungen → Eigene Aktionen: Name „Manga weiterlesen“, Varianten je Zeile „Manga weiterlesen“ /
   „meine Mangas weiterlesen“, installierte Lese-App wählen. Erst mit Bestätigung testen: „Nein“ führt
   nichts aus, „Yeah“ öffnet das Ziel. Ein kleiner Variantenfehler muss unabhängig vom Schalter nachfragen.
   Gleiche Variante für zwei Aktionen darf nicht gespeichert werden. Speichern selbst startet nichts.
3. Öffentliche Kurzbefehle anzeigen oder „In der App erstellen“. Nur tatsächlich angebotene Aktionen
   auswählen. Kein „Weiterlesen“ versprechen, wenn die Lese-App dafür keine Schnittstelle bietet.
4. „Schalte WLAN aus“, „Schalte mobile Daten aus“, „Flugmodus an“: Android-Einstellungen erscheinen,
   Iris behauptet keinen Schalt-Erfolg. „Ist WLAN an?“ mit dem echten Android-Schalter vergleichen.
   „Öffne WiFi Analyzer“ soll weiterhin die App suchen, kein zufälliges WLAN-Panel.
5. „Welches Lied ist das?“: Erst Online-Hinweis ablehnen, kein Abgleich. Dann neu starten/zustimmen,
   Mikrofon erlauben. Sichtbare 8-Sekunden-Aufnahme → Fingerabdruck → Anbieterantwort. Erfolg nur bei
   realem Titel/Interpret, gegebenenfalls echtem Cover. Ohne Treffer/Netz klare Meldung, keine Erfindung.
6. Musik-Ergebnis: „Suche in YouTube Music“ / Spotify etc. Ein Suchlink darf keine Wiedergabe als
   bestätigt ausgeben. Installierte App-Logos prüfen, ohne App muss neutraler Platzhalter erscheinen.
7. Während Aufnahme/Netzphase Home verlassen, Mikrofonknopf drücken oder neuen Text senden: Aufnahme
   und Request abbrechen, keine nachträgliche alte Antwort und kein Mikrofon im Hintergrund.
8. Einstellungen → Fähigkeiten → Musik erkennen: Online-Freigabe widerrufen. Nächster Versuch fragt
   wieder. Über Iris → Musikerkennung-Lizenz muss GPL/Quellnachweis ohne Netz öffnen.

Keine NPU-Nutzung oder zuverlässige Erkennung vor echtem Pixel-Test behaupten. Datenfluss und
inoffizieller Dienstvertrag: `docs/MUSIC_RECOGNITION.md`. Neun Hauptbereiche; keine neue Setupseite.

## Neue Erweiterung gezielt testen

Keine dieser Geräteprüfungen wurde in der Build-Umgebung ausgeführt.

1. Home: keine Beispielknöpfe. Beliebige unklare Frage soll keinen Wetter-/Timer-Beispielblock sprechen.
2. Kontakte: „Ruf Anna an“ mit mehreren Treffern → unklare Antwort → „den ersten“. Dieselben Nummern
   müssen in Sprache/Chat gelten. Bei der Anrufbestätigung zuerst „nein“ testen; kein Anruf. Danach
   neu beginnen und „Y-A“/„Yeah“ bewusst bestätigen. Reale Anrufe nur an einen geeigneten Testkontakt.
   „Ja, aber nicht anrufen“ darf niemals wählen. Nach „abbrechen“ darf ein neues Ja nichts auslösen.
3. Rechner: „Berechne zwei plus drei mal vier“, „Wurzel aus neun“, „20 Prozent von 80“, „2,5 plus 1,5“.
   Geteilt durch null/unbekannte Operatoren müssen fehlschlagen. Wetter: „Grad Celsius“ hörbar prüfen.
4. Suche: Einstellungen → Fähigkeiten → Suche → Anbieter wählen. „Suche mit Brave nach Kotlin“,
   „Suche nach Pixel 9 mit Startpage“, „Öffne example.org“. Nur Browserübergabe, keine erfundenen Treffer.
5. Musik-App vorher spielen lassen; in Iris Benachrichtigungszugriff für Medien freigeben. „Pause“,
   „weiter“, „nächstes Lied“, „welches Lied läuft?“. Ohne Session klare Grenze. „Spiele Musik“ ist
   Android-Übergabe, keine garantierte Wiedergabe. „Wie viel Akku habe ich?“ mit Android vergleichen.
6. Kalender: Leserecht erst bei Anfrage, echte sichtbare Kalender/Termine. „Habe ich morgen Termine?“.
   Dann „Erstelle Donnerstag 18:30 für 90 Minuten einen Termin namens Training“. Kalender wählen,
   Entwurf kontrollieren, **erst Nein testen** und im Kalender prüfen, dass nichts angelegt wurde.
   Neu anlegen, Ja/Yeah bestätigen und tatsächlichen Termin inklusive Start/Ende/Kalender prüfen.
   Fehlende Angaben, verweigerte Rechte, mehrere Kalender, Rückfrage/Rotation testen. Bei unbestätigtem
   Speichern vor erneutem Versuch im Kalender prüfen, um Doppeltermine zu vermeiden.
7. Google Clock muss installiert sein. Wecker eine Minute voraus bewusst zum Test anlegen; nächsten
   Systemwecker/Herkunft vergleichen, sperren, Ton/Snooze/Notification prüfen. „Welche Wecker laufen?“
   öffnet die Liste. „Morgen um 13“ ist nur übergebbar, wenn das die nächste tatsächliche 13-Uhr-
   Vorkommnis ist; sonst klare Grenze, kein stiller Wochenwecker. Alte Iris-Wecker ggf. separat löschen.
8. „Timer für zehn Minuten namens Nudeln“, „welche Timer laufen?“, „stoppe Timer namens Nudeln“.
   Bestehende Timer bleiben prozessgebunden; Prozessende/Neustart ist **noch keine unterstützte Zusage**.
9. WhatsApp-Benachrichtigungen filtern, Gruppen nicht doppelt lesen. Keine Antwortfunktion behaupten.
   Tasks/AI Usage/Kiyori/Untis sind noch keine fertigen Datenintegrationen. Die neue Musikerkennung folgt unten.

Die folgenden älteren Abschnitte gelten nur insoweit, wie sie den neuen Google-Clock-Anbieter und
Status nicht widersprechen. Details und aktuelles Cheat Sheet: `docs/CAPABILITIES.md`.

## Neue Kurz-Einrichtung / Absturzregression

1. APK aus dem neuesten GitHub-Testrelease installieren. Falls Android eine andere Signatur meldet:
   vor einer Neuinstallation Daten/Modelle sichern; Deinstallation löscht die App-Daten.
2. Einrichtung öffnen: Mikrofon erlauben, STT-Modell auswählen/herunterladen. „Weiter zur Stimme"
   darf erst bei einem installierten aktiven Modell freigeschaltet sein. Keine Tastatur, kein
   System-STT und kein Android-Standard-TTS einrichten müssen.
3. TTS-Modell installieren, Stimme wählen/anhören, weiter zum Sprachtest. Prüfen: **kein Absturz beim
   Wechsel STT → TTS**; maximal sieben Seiten mit stimmigem Gesamt-/Restzähler. Abbrechen, Zurück,
   Rotation, Prozessneustart und verweigertes Mikrofon testen; vorhandene Modelle müssen erhalten bleiben.
4. Im Home zuerst tippen, dann sprechen: „Wie viel Uhr ist es?“, „Stelle einen Wecker für morgen um
   13 Uhr“, „Wie wird das Wetter morgen in Paris?“. Kein Regex-Absturz. Wetter braucht echte Breezy-
   Daten; Weckerfreigaben erst bei Bedarf unter Wecker, Bestätigung nur nach System-Rückmeldung.
5. Einstellungen: nur neun Iris-Bereiche plus Einrichtung/Testwerkzeuge. STT: Modelle/Aufnahmeende;
   TTS: Stimme/Modelle/Laufzeit. Keine Tastatur-/Reader-/Systemdienst-Anweisungen im normalen Menü.
   Sprache/Design an einer Stelle ändern; Mikrofon und Sprachausgabe danach erneut testen.

Die neuen Android-Korpus-/TTS-Navigationstests sind vorbereitet und müssen auf einem Gerät mit
`cd dicio && ./gradlew :app:connectedDebugAndroidTest` ausgeführt werden. Ohne angeschlossenes
Gerät werden sie hier lediglich kompiliert. Host-ICU-Prüfung ist kein Pixel-Gerätetest.

## Aktuelle APK: gemeinsame Einrichtung und Sprachchat

Die aktuelle APK ersetzt die alte Dicio-Startseite. Kein Gerät ist in der Build-Umgebung angeschlossen;
alle Schritte unten sind noch durchzuführen. Modell-Downloads benötigen einmalig Netzwerk. Für lokale
Sprachbefehle sind danach keine Google-Dienste erforderlich. Paket: `app.iris.assistant.debug` (ARM64).
APK-Prüfsumme steht in `artifacts/README.md`; ältere eingecheckte APKs sind nicht diese Version.

1. Aktuelle APK installieren/aktualisieren. Bei Signaturkonflikt alte Test-App deinstallieren
   (lokale Daten/Modelle vorher sichern). Start zeigt **einen** Einrichtungsablauf mit Seitenzahl und Restseiten.
2. **STT:** Mikrofon erlauben, gewünschtes Modell installieren (z. B. Parakeet Ultra).
   Keine Tastatur oder System-Spracherkennung einrichten; diese Komponenten sind deaktiviert.
3. **TTS:** anschließend die originalen Stimm-/Modellschritte durchführen, verfügbare deutsche Stimme wählen
   und Ton prüfen. Modelle, Stimmen und Laufzeit sind über die Iris-Einstellungen erreichbar.
4. **Wecker bei Bedarf unter Einstellungen → Wecker:** angezeigte Freigaben erteilen: genaue Alarme (ab Android 12), Benachrichtigungen,
   Vollbildalarme (ab Android 14). Die Seite zeigt tatsächliche Freigaben und direkte Systemlinks.
   Alarmlautstärke/DND in Android prüfen. Ohne erforderliche Freigabe muss Iris einen Wecker klar ablehnen.
5. **Wetter bei Bedarf unter Einstellungen → Wetter:** Breezy Weather separat installieren (auf ausdrücklichen Wunsch externer Datenlieferant),
   Paris speichern. In Iris Wetterempfang einschalten; dann in Breezy die Gadgetbridge-Weitergabe an
   Iris aktivieren und Wetter aktualisieren. Iris muss unter empfangenen Orten Paris zeigen.
   Zeitzone `Europe/Paris` speichern. Keine Standort- oder Netzwerkfreigabe für den Empfang nötig.
6. **Abschluss:** Stimme anhören, Einrichtung speichern. Nur möglich, wenn STT installiert und TTS eingerichtet.
   Alternativ ist vom Anfang an ein Texttest möglich, ohne Spracheinrichtung vorzutäuschen.
7. **Home:** Mikrofon unten tippen, sprechen, zum Beenden erneut tippen. Live-Text und Du/Iris-Verlauf prüfen:
   - „Wie viel Uhr ist es?“ → echte aktuelle Uhrzeit als Text und Ton.
   - „Stelle einen Wecker für morgen um 13 Uhr.“ → Datum und Status nennen; in Einstellungen → Wecker
     nachsehen. „Bestätigt“ darf nur erscheinen, wenn Android diesen Wecker als nächsten meldet.
   - „Wie wird das Wetter morgen in Paris?“ → Paris, morgen und übermittelte Min/Max-Werte;
     mit Breezy vergleichen. Ohne passenden Datensatz klare Fehlermeldung, keine geratenen Werte.
   - „Wetter morgen.“ bei mehreren Orten ohne Standardort → Rückfrage, dann „Paris“; morgen erhalten.
   - „Timer für zehn Minuten“, Mediensteuerung, Rechner, App öffnen, Taschenlampe testen.
     Für besondere Dicio-Skills die jeweils angezeigte Freigabe öffnen (z. B. Benachrichtigungszugriff).
8. **Klingeltest vor echter Nutzung:** Wecker eine Minute voraus setzen, Telefon sperren. Ton,
   Vollbild/Notification, Stopp, Löschen und nach einem Neustart mit Entsperren testen. Bei entzogenem
   Recht darf kein neuer Alarm als erfolgreich gemeldet werden. Zuverlässigkeit noch nicht bestätigt.
9. **Navigation:** die neun Iris-Bereiche, STT-/TTS-Modelle, Stimmen, Laufzeit, Lizenzen und
   separate Debug-Testwerkzeuge öffnen; Zurück führt in dieselbe App. Theme ändern und beide
   Bereiche vergleichen; Einrichtung erneut öffnen. Bei Bildschirmdrehung Fortschritt kontrollieren.
10. **Leerlauf:** Home verlassen, prüfen: kein Mikrofonindikator, kein Wakeword-/Keepalive-Dienst.
    Explizite Downloads und gesetzte Alarme sind getrennte Nutzeraktionen.
    Akku-/RAM-/Antwortzeitmessung auf dem Pixel steht aus.

Erwartete Grenzen: keine freien KI-Gespräche; Kalender/Notizen/Tasks.org noch nicht aktiv. Wetter nur
für in Breezy gespeicherte, übermittelte Orte, aktuelle/frische Daten und Tagesvorhersagen mit datierbarem
Sonnenaufgang. Stundenprognosen nur bei vollständig übertragenen Stundenwerten. Orte außerhalb derselben Zeitzone benötigen eine passende
Zeitzoneneinstellung. Bei Fehlern bitte Satz, App-Sprache, Schritte und `adb logcat` ohne private Inhalte sichern.

### Automatischer Navigationstest am angeschlossenen Gerät

Mit USB-Debugging und autorisiertem `adb devices`:

```sh
cd dicio
./gradlew :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=org.stypox.dicio.iris.IrisNavigationTest,org.stypox.dicio.iris.AndroidNluCompatibilityTest
```

Prüft Home → gemeinsames Menü → Iris-STT/TTS-Einstellungen → Zurück und Öffnen der TTS-Einrichtung, ohne Mikrofon oder
Modellinstallation sowie 400 DE/EN-Golden-Sätze mit der echten Android-Regex-Engine.
Hier kompiliert, noch nicht auf einem Gerät ausgeführt.
Die alten Dicio-Screenshot-Werkzeuge bleiben im Quellbaum, sind für die ersetzte Drawer/Home-Oberfläche
mit `@Ignore` markiert. Ihre Bildaussagen sind kein Test der neuen Oberfläche; nicht als bestanden zählen.
Statische APK-Prüfung: `tools/dev/verify-test-apk.sh <apk>` bei gesetztem `ANDROID_SDK_ROOT` (Build Tools 36).

### Natürliche Satzreihenfolge (neue Parser-Erweiterung)

Köln und Paris zuvor in Breezy speichern/aktualisieren, Iris-Weitergabe aktivieren. Auf Home per Text
und anschließend per Mikrofon testen (gesprochene Erkennung am Live-Transkript kontrollieren):

- „Ich bin gerade in Köln kannst du mir sagen wie das Wetter morgen hier wird“ → Köln / morgen.
- „In Köln bin ich gerade. Wie wird hier morgen das Wetter?“ → ebenfalls Köln / morgen.
- „Ich bin in Köln wie wird das Wetter morgen in Paris“ → ausdrücklich Paris / morgen.
- „Wie wird das Wetter morgen hier?“ ohne Ort im selben Satz → Ortsrückfrage; „Köln“ antworten.
  Ein früherer Satz mit Köln gilt noch nicht als gespeicherter Aufenthaltsort.
- „Wetter morgen in Köln und in Paris“ → Ortsrückfrage, kein zufällig ausgewählter Standardort.
- „Morgen um dreizehn Uhr hätte ich gerne einen Wecker“ → Datum morgen / 13:00, reale Freigaben nötig.
- „Wecker morgen um sieben oder siebzehn“ → Rückfrage ohne neu angelegten Wecker; dann „siebzehn Uhr“.
- „Wecker morgen um sieben oder sieben oder siebzehn“ → ebenfalls Rückfrage.

Nicht als freies Sprachverständnis interpretieren: Fuzzy-Erkennung von Zahlwortfehlern, regionale
Uhrzeiten und langfristiger Dialog-/Standortkontext sind noch nicht allgemein umgesetzt.

### Wetter-Zeiträume und Politur (aktuelle Fassung)

Breezy Paris/Köln aktualisieren und in Iris prüfen: richtiger Ort, wirklicher Datenstand,
Temperatur-Stundenwerte, Wetterzeitzone `Europe/Paris`/`Europe/Berlin`. Dann Text und Sprache vergleichen:

- „Wie wird das Wetter morgen Vormittag in Köln?“ / Nachmittag / Abend.
- „Wetter morgen in Paris um 17 Uhr“: genau den Stundenwert in Breezy vergleichen.
- „Regnet es in den nächsten drei Stunden in Köln?“: Antwort nennt den echten Stundenbereich.
  Der gemeldete Maximalwert ist eine stündliche Wahrscheinlichkeit, keine Gesamtwahrscheinlichkeit.
- Fehlender Zeitraum oder Datenlücke: klare Meldung, keine Tageswerte als Stundenersatz.
- Zeitzone auf eine gültige andere Zone ändern und anschließend zurückstellen; Vorhersage-Zuordnung prüfen.
- Cache löschen: Liste wird leer; erneut in Breezy aktualisieren: Daten werden wieder übernommen.

Politur prüfen:

1. Im leeren Home: keine Beispielwerbung; eigene Texteingabe startet erst nach Senden eine Aktion.
2. Text sofort nach Appstart senden: erste Antwort soll nach TTS-Bereitschaft gesprochen werden.
   „Vorbereitung“ von tatsächlichem „Iris spricht“ unterscheiden. Bei fehlendem Modell Fehler prüfen.
3. Während Vorbereitung/Wiedergabe Antwort stoppen oder Home verlassen; später darf keine alte
   Antwort oder automatische Mikrofon-Wiederöffnung nachkommen.
4. Aufnahme starten/beenden: Icon und Live-Text müssen den tatsächlichen Zustand widerspiegeln.
5. Einrichtung unterbrechen, App neu öffnen und „Einrichtung fortsetzen“ wählen; Restseitenzahl und
   ursprüngliche STT-/TTS-Schritte prüfen. Toolbar- und System-Zurück sollen dieselben Schritte nutzen.
6. Home/Einstellungen wiederholt wechseln; Zurück aus Einstellungen führt zu Home, kein Tab-Stapel.
7. Android-Schriftgröße stark erhöhen und Tastatur öffnen: Abschluss-/Home-Bedienelemente erreichbar?
8. Weckerfreigaben einzeln entziehen/erteilen: verständliche Statuswerte und Systemlinks prüfen.
   Bei dauerhaft verweigerter Benachrichtigungsfreigabe auch den neuen Einstellungen-Link verwenden.

UIAutomator-Smoke-Test (oben genannter Klassenfilter) enthält nun Navigation/Zurück und Beispielentwurf.
Er ist in dieser Fassung kompiliert, **nicht auf einem Gerät ausgeführt**. Audiogeräte-/Breezy-Roundtrip,
Alarmton bei Sperre/Neustart sowie Latenz-/Akku-Messung bleiben offen.

Frühere Testanleitungen sind [historisch archiviert](docs/history/TESTANLEITUNG_PHASE1_2026-10-31.md) und gelten nicht für diese APK.
