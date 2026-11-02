# Aktueller Auftrag: Kurz-Einrichtung und Absturzkorrektur

Aktiv `codex/iris-essential-setup` (von `codex/apk-release-workflow`, nicht main).
Neueste Nutzerpräferenz: nur Iris-relevante Settings; Mikrofon/Modell/Stimme, keine Tastatur- oder
System-STT/TTS-Einrichtung. Früherer Erhalt sämtlicher sichtbarer Originalseiten ist überholt,
Quellen/Lizenzen/Testwerkzeuge bleiben. Aktuelle Code-Einstiege in HANDOFF.md, Prüfstatus im neuen
Bericht `reports/ESSENTIAL_SETUP_VERIFICATION.md` und IMPLEMENTATION_STATUS.md.
531 JVM-Tests grün, AndroidTest-Kotlin kompiliert, Host-ICU76:38 Muster/5 Matchfälle grün.
Hilt-VM + Android-ICU-Absturz aus Kundenlog korrigiert; Pixel-Nachtest offen, keine Gerätetests.
Kein LLM; Breezy-only unverändert.

# Iris-Projektkontext (02.11.2026)

Aktiv für Veröffentlichung: `codex/apk-release-workflow`, App-Code unverändert gegenüber
`codex/unified-voice-ui` (079a686b), ursprünglich `claude/iris-llm-first`. Appentwicklung dort weiterführen;
Release-Workflow und Download-Doku sind auf dem separaten Veröffentlichungsbranch.
Nicht auf main arbeiten. Quelle der Wahrheit: `PLAN.md`, Detailplan `docs/ALEXA2_PLAN.md`.
Neuester Auftrag: im Plan weiterarbeiten und polieren. M2-Zeiträume plus Sprach-/UI-Politur umgesetzt;
**nächster Funktionsschritt M3 Kalender**. Kein vollständiger Abschluss M0–M7.

**Kein LLM.** Marmalade STT → Iris-Regeln/Dicio-Skills → Marmalade TTS. Ein sichtbarer MainActivity-
Host/NavHost/Theme; Original-STT/TTS-Seiten im gemeinsamen Menü. Dicio liefert Backend-Skills/Karten.
Wakeword-/Keepalive-Dauerfunktion deaktiviert, keine STT-Application-Vorladung. Original-Diktat,
Reader, Modelle/Stimmen/Effekte/Benchmarks und Testwerkzeuge erhalten. Keine APKs/Schlüssel committen.

**Wetter ausschließlich Breezy/Gadgetbridge**, kein eigener Dienst/Geocoder/Netzwerkfallback.
`iris/weather/BreezyData`: reale Tages-/Stundenfelder, Kelvin/Unix-Sekunden, bounded Payload.
`WeatherForecast`: pure, uhr-injizierte Auswahl für jetzt/Tag/Stunde/Tageszeit/nächste Stunden,
keine Interpolation/Tag-als-Stunde; Lücken, Duplikate, ungültige/mehrdeutige Zeitstempel und
widersprüchliche Slots werden gemeldet. Maximaler Stunden-Regenwert, keine Gesamtwahrscheinlichkeit.
Global konfigurierte Wetterzeitzone bleibt eine Grenze. Vertrag: `docs/BREEZY_WEATHER.md`.

`iris/speech/SpeechSession`: bounded Cold-Queue, echte Start-/Endereignisse, alte Callbacks nach Stop/Close
entwertet. Android-TTS-Adapter marshalt Thread-Aufrufe nach Main. `SpeechOutputDeviceWrapper.phase`
versorgt Home ohne Polling. Vorbereiten ist nicht gleich Sprechen; Pixel-Audio weiterhin ungeprüft.
`IrisRoot`: Beispiele nur Entwürfe, klare Statuswerte, konsistente Root-/Schrittnavigation, gespeicherte
Setup-Phase fortsetzen. Cache-/Freigabenseiten klarer. Keine neuen Berechtigungen.

Verstehen: DE/EN-Slots vor Dicio-Fallback, Satzteilgrenzen und Ortsbezug innerhalb desselben Satzes.
`PLACE_UNCLEAR` fragt vor Standardort-Fallback; Uhrzeitalternativen werden geklärt. Kein allgemeiner
Fuzzy-Matcher oder mehrturniger Standort-Kontext. Ausbau: `docs/NLU_EVOLUTION.md`.

Automatisch: **528 Unit-Tests / 0 Fehler**, Golden DE202/EN198; Gesamtbuild + AndroidTest-Kotlin grün,
APK-Signatur v2 und 16-KB-ZIP-Ausrichtung geprüft. Kein Gerät angeschlossen; keine STT/TTS-, Breezy-,
Wecker-, UI- oder Pixel-Latenz-/Akku-Messung. Bericht `reports/WEATHER_POLISH_VERIFICATION.md`.
APK `/workspace/iris-weather-polish-debug.apk`, SHA-256
`e45c09959d463fda080a5bd3f942ee22c87d967ba409113fa5298f86c9246956`.

Weiter: `HANDOFF.md` (Code/Build), `IMPLEMENTATION_STATUS.md`, `TESTANLEITUNG.md`.
M3 Kalender muss Leserechte, echte Daten, beschreibbare Kalender und **explizite Terminbestätigung vor
Provider-Schreibzugriff** erhalten. Vorlagen nur bei Bedarf aus `ai-disabled/.../tools/AndroidTools.kt` lesen.
Release/R8, French, Notizen/Tasks.org, Pop-up und allgemeines Fuzzy Matching bleiben Folgearbeit.

Öffentlicher GitHub-Download jetzt erfolgreich: https://github.com/madebycli/Iris/releases/download/iris-test-1-fc888ac7/iris-test-arm64.apk
Release https://github.com/madebycli/Iris/releases/tag/iris-test-1-fc888ac7; CI528 Tests/0 Fehler, öffentlicher Download und SHA vollständig verifiziert.
SHA `8ef50f621a48a7bca3691c0428bbb6c40f468a7970c642717cb521107953033d`, CI-Debugsignatur. Details docs/GITHUB_DOWNLOAD.md und reports/GITHUB_APK_DELIVERY.md.
GitHub-Push auf codex/apk-release-workflow publiziert Tests; Doku-Commits [skip ci] vermeiden Neubauten.
Kein Merge nach main, keine privaten Schlüssel im Repo, keine Pixel-Gerätetests.
