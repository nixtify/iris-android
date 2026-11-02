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
