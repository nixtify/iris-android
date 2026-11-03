# Neu: Lumo direkt in Iris (03.11.2026)

Optionaler Lumo-Cloudmodus über den normalen Webclient, mit nativen Iris-/Dicio-Tool-Aufrufen und
lokaler Marmalade-STT/TTS. Kein zusätzlicher Server, keine Early-Access-API und kein API-Key nötig.
Einstellungen → KI / Lumo, klassische Bedienung bleibt verfügbar. Nur aktivierte Funktionen,
lokale Rechte/Bestätigungen, Wetter weiterhin Breezy. Keine privaten Kalender-/Kontakt-/Benach-
richtigungsinhalte als Toolresultate an Lumo senden. Zehn Settings-Bereiche, Einrichtung unverändert.

[Integration](docs/LUMO_INTEGRATION.md) · [Prüfbericht](reports/LUMO_VERIFICATION.md).
713 JVM-Tests und23 Offline-Browser-Fixtures grün; drei echte Lumo-Webclient-Fragen gültig, davon
zwei native Funktionsaufrufe. Kein Pixel-Gerätetest. Neuer APK-Gesamtbuild folgt; die unten verlinkte
APK ist der Vorgänger ohne Lumo. Ältere „kein LLM“-Angaben unten gelten für diesen Vorgänger.

## Neuer Ausbau

[Großer Plan](docs/roadmap/IRIS_EXPANSION.md) · [Befehle mit tatsächlichem Status](docs/CAPABILITIES.md).
DE/EN-Sprachhülle/Tippfehler, kontextgebundene Y-A/Yeah/Kontaktwahl, Rechner/Suchanbieter, Medien/Akku,
Kalender mit Bestätigung, Google Clock; jetzt eigene App-/Web-/Shortcut-Sprachaktionen und Android-
Panels. Optionale Shazam-kompatible Musikerkennung im Chat mit Cover/Suchlinks, kein Activity-Wechsel
zur Erkennungs-App. Nur Fingerprint/Metadaten nach Zustimmung, kein Roh-Audio-Upload. Vertrag:
[Musikerkennung](docs/MUSIC_RECOGNITION.md). Kein allgemeines Verstehen beliebiger Sätze versprechen.

Der unten verlinkte neue Build enthält diese Funktionen; Geräteabnahme bleibt offen.

# Iris – Sprachassistent für Android

Eine integrierte Android-Test-App aus **Dicio**, **Marmalade STT** und **Marmalade TTS**, entwickelt
für Pixel 9 / GrapheneOS ohne verpflichtende Google-Dienste. **Kein LLM:** Sprache wird über
DE-/EN-Regeln und Dicio-Skills verarbeitet; Persönlichkeiten sind importierbare Antwortvorlagen.

[**Test-APK über GitHub herunterladen**](https://github.com/madebycli/Iris/releases/download/iris-test-7-31e248f9/iris-test-arm64.apk) · [Release](https://github.com/madebycli/Iris/releases/tag/iris-test-7-31e248f9)

## Aktuelle Testfassung (03.11.2026)

- Ein Marmalade-Hauptfenster mit Sprachchat, Verlauf, Live-Transkript, Texteingabe und Mikrofon.
- Neun Iris-Einstellungsbereiche: Sprache/Design, STT, TTS, Skills/Rechte, Persönlichkeit, Wecker,
  Breezy, eigene Aktionen und Über/Lizenzen. Modell-/Stimmenverwaltung wiederverwendet; Debug-Testwerkzeuge separat.
- Kurze, fortsetzbare Einrichtung mit maximal sieben Seiten und Gesamt-/Restzähler: Mikrofon,
  STT-Modell, TTS-Modell/Download, Stimme und Sprachtest. Keine Tastatur-/Systemrollen-Einrichtung.
- Uhrzeit, Timer und bestehende Dicio-Skills; neue Wecker über Google Clock mit Android-Datumsgrenzen. Weckerfreigaben werden geführt;
  „bestätigt“ nur, wenn Android den Wecker als nächsten meldet.
- Wetter ausschließlich aus **Breezy Weathers Gadgetbridge-Weitergabe**: aktuelle/Tageswerte,
  Stunden, Vormittag/Nachmittag/Abend und nächste Stunden, soweit vollständig übertragen.
  Kein eigener Wetterabruf/Geocoder. Paris/Köln zuvor in Breezy speichern und an Iris weitergeben.
- Natürliche Wetter-Satzteile wie „Ich bin gerade in Köln … Wetter morgen hier“. Unklare Orts-
  oder Uhrzeitangaben fragen zurück. Noch kein allgemeiner Fuzzy-Matcher oder Langzeit-Dialogkontext.
- Frühe Antworten warten auf TTS-Bereitschaft; Aufnahme-/Ausgabe-Stopp und Verlassen verwerfen
  veraltete Antworten/Callbacks. Keine automatische Wakeword-/Keepalive-Dauerfunktion.

**679 Unit-Tests grün**, AndroidTest-Kotlin kompiliert. Host-ICU prüft 78 reale Muster und fünf Unicode-Fälle.
GPL-Rust-Fingerprintkern für ARM64 gebaut und 1 Hosttest bestanden; APK/Signatur/ZIP geprüft.
Öffentlichen Download vollständig gelesen und Hash verifiziert. Synthetischer HTTP-Test:200/kein Treffer.
**Keine Gerätetests dieser Fassung**, keine gemessene Pixel-Latenz oder Akku-/RAM-Werte.
Aktuelle APK und Prüfsumme: [artifacts/README.md](artifacts/README.md).

## Weiterarbeiten und testen

- [PLAN.md](PLAN.md): Entscheidungen und nächste Schritte; [Detailplan M0–M7](docs/ALEXA2_PLAN.md).
- [IMPLEMENTATION_STATUS.md](IMPLEMENTATION_STATUS.md): tatsächlicher Stand und offene Abnahmen.
- [HANDOFF.md](HANDOFF.md): Code-Einstiege, Build und bekannte Umgebungsfallen.
- [TESTANLEITUNG.md](TESTANLEITUNG.md): Einrichtung, Freigaben und Pixel-Tests.
- [Aktueller Prüfbericht](reports/SHORTCUTS_MUSIC_VERIFICATION.md), [Breezy-Vertrag](docs/BREEZY_WEATHER.md).
- [Persönlichkeiten](docs/PERSONALITY_WORKFLOW.md), [Fuzzy-Ausbau](docs/NLU_EVOLUTION.md), [späteres Pop-up](docs/POPUP_DESIGN.md).

## Build und Herkunft

JDK21 plus JDK17-Toolchain, SDK36, NDK26.3.11579264, CMake3.22.1:

```sh
tools/dev/build-music-fingerprint.sh # Rust1.95.0 + Android-NDK, siehe docs/MUSIC_RECOGNITION.md
cd dicio
./gradlew :app:testDebugUnitTest :app:assembleDebug --no-daemon
```

Ausgabe: `dicio/app/build/outputs/apk/debug/app-debug.apk`. Modelle/Stimmpakete verwaltet der Nutzer
in den eingebetteten Marmalade-Seiten. APKs und Signierschlüssel werden nicht neu eingecheckt.

`dicio/` enthält die Integration; neuer Code liegt unter `…/iris/`. `marmalade-stt/` und
`marmalade-tts/` behalten die Ausgangsquellen. Alle bisherigen Testwerkzeuge einschließlich
`tools/llm-eval/` bleiben erhalten; der ausgebaute LLM-Code liegt in `dicio/app/src/ai-disabled/`.
Historische Modellmessungen: [docs/LLM_TEST_REPORT.md](docs/LLM_TEST_REPORT.md).

Gesamtwerk GPL-3.0 (Dicio/espeak-ng), bestehende Lizenzen bleiben gültig.
Herkunft und weitere Bedingungen: [UPSTREAMS.md](UPSTREAMS.md).
