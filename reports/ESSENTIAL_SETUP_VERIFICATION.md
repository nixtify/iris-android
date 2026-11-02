# Iris-Einrichtung und Android-Absturzregression (02.11.2026)

Branch `codex/iris-essential-setup`, von `codex/apk-release-workflow`; main unberührt.
Aktueller Nutzerauftrag ersetzt ältere Vorgabe zur Anzeige aller Original-Marmalade-Settings.

## Befund aus dem eingesandten Log

Zwei voneinander unabhängige FATAL EXCEPTIONs:

- `Cannot create an instance of class ...tts.ui.onboarding.OnboardingViewModel`,
  `NoSuchMethodException: ...<init> []`: Navigation verwendete den leeren ViewModel-Factory-Pfad
  statt Hilt. Default in OnboardingScreen und ursprünglichem TTS-AppRoot auf Hilt umgestellt.
- `ExceptionInInitializerError` aus IntentRouter/Normalizer, verursacht durch Android ICU
  `PatternSyntaxException` bei `(?U)`: Java-spezifisches Unicode-Flag. Alle aktiven NLU-Regeln
  verwenden nun explizite Unicode-Klassen/Wortgrenzen; Muster werden begrenzt gecacht.

Die Originaldatei wurde nur diagnostisch gelesen und nicht eingecheckt. Keine Kundentranskripte im Repo.

## Umsetzung

- Maximal sieben Iris-Seiten: Start, Mikrofon, STT-Modell, TTS-Modell, Download, Stimme, Sprachtest.
  Gültige alte Setup-Phasen fortgesetzt; alte abschließende Zusatzphasen führen zum Sprachtest.
- STT-Modellverwaltung/Downloads und TTS-Modell-/Installations-/Stimmenbausteine wiederverwendet.
  Keine Tastatur-/System-STT-/Standard-TTS-/Akku-Ausnahme-Abfragen. Abschluss erst nach gespeichertem
  Zustand; die gewählte Stimme wird auch als interne Defaultstimme gespeichert.
- Acht relevante Einstellungsbereiche. Design einmal gemeinsam, STT-Aufnahmeende nur für Iris,
  TTS-Modelle/Stimmen/Aussprache/Laufzeit. Reader/Diktat/Textbereinigung/Systemrollen und doppelte
  Support-/About-Blöcke aus dem normalen Menü entfernt. Test-/Runtime-Werkzeuge separat in Debug.
- IME und externer RecognitionService im zusammengeführten App-Manifest deaktiviert;
  interne TTS-Engine bleibt aktiv. Quellen/Lizenzen/Werkzeuge nicht gelöscht.
- JVM-Regressionsprüfung exportiert reale Korpus-RegEx-Muster für native ICU4C-Prüfung auf dem Host
  einschließlich negativem Kontrollmuster und Unicode-Grenzfällen. Das ist kein Android-Gerätetest.
- Neue Android-Regressionen: vollständiger DE/EN-Korpus und Öffnen des TTS-Modellpickers über Hilt.

## Prüfstatus

- Lokaler Abschlusslauf `:app:testDebugUnitTest :app:compileDebugAndroidTestKotlin --no-daemon`
  erfolgreich in **4m53s**, 149 Tasks (30 ausgeführt, 119 aktuell).
- **531 Unit-Tests in 13 Suites, 0 Fehler, 0 übersprungen**; DE202/EN198 Golden-Zeilen.
- Native **Host-ICU76**: **38 tatsächliche Muster** kompiliert, **5 Unicode-Matchfälle** bestanden,
  Kontrollmuster `(?U)word` wie erwartet abgelehnt. Ausgeführt mit `tools/dev/check-android-regex.py`.
- AndroidTest-Kotlin inklusive Korpus- und TTS-Navigationstest kompiliert; nicht am Gerät ausgeführt.
- Sprachmatrix `--check`, Workflow-YAML/integriertes Python und `git diff --check` erfolgreich.
- Zusammengeführtes Manifest geprüft: VoiceInputService=false, MarmaladeRecognitionService=false,
  MarmaladeKeepaliveService=false, interne MarmaladeTtsService=true.
- APK-Gesamtbuild/Signaturprüfung und Veröffentlichung werden im GitHub-Workflow durchgeführt;
  Download/Prüfsumme werden nach erfolgreicher Veröffentlichung ergänzt.
Kein Android-/Pixel-Gerät angeschlossen (`adb devices`: leer). Mikrofon, echte Audioausgabe,
Breezy-Roundtrip und Weckerauslösung dieser Fassung noch nicht auf einem Gerät bestätigt.
