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
