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
- GitHub-Gesamtbuild einschließlich `:app:assembleDebug` und AndroidTest-Kotlin erfolgreich:
  https://github.com/madebycli/Iris/actions/runs/41515212852 (Quell-Commit a6a6a866).
- CI: 531 Tests / 0 Fehler / 0 übersprungen, native Host-ICU-Prüfung bestanden.
- ARM64-APK v2-signiert, minSdk28 / targetSdk36 und 16-KB-ZIP-Ausrichtung geprüft.
- Öffentliche Release-Assets vollständig heruntergeladen (APK nur gestreamt), Byteanzahl und
  SHA-256 gegen GitHub-Digest und SHA256SUMS verifiziert. APK 216762955 Bytes.
- Release: https://github.com/madebycli/Iris/releases/tag/iris-test-2-a6a6a866
- APK: https://github.com/madebycli/Iris/releases/download/iris-test-2-a6a6a866/iris-test-arm64.apk
- SHA-256: `24750e48f0cd3618288ca7a0d88f0bf2765953a4f070e989d3896eea481dfac8`.
- CI-Debugsignatur: eine abweichende bisherige Signatur verhindert ein direktes Update;
  bei Neuinstallation werden App-Daten gelöscht. Kein dauerhaft verwalteter Signierschlüssel
  verfügbar, keine Schlüssel/APKs im Git. Reproduzierbare Quellen/Prüfskripte im PR #4.
Kein Android-/Pixel-Gerät angeschlossen (`adb devices`: leer). Mikrofon, echte Audioausgabe,
Breezy-Roundtrip und Weckerauslösung dieser Fassung noch nicht auf einem Gerät bestätigt.

## Öffentliche Prüf-Assets

```text
tests: 531, failures: 0, errors: 0, skipped: 0
No device tests were run.
ICU_74: 38 actual patterns compiled, 5 Unicode cases passed; negative control rejected. No device test.
Verifies
Verified using v1 scheme (JAR signing): false
Verified using v2 scheme (APK Signature Scheme v2): true
Verified using v3 scheme (APK Signature Scheme v3): false
Verified using v3.1 scheme (APK Signature Scheme v3.1): false
Verified using v4 scheme (APK Signature Scheme v4): false
Verified for SourceStamp: false
Number of signers: 1
package: name='app.iris.assistant.debug' versionCode='19' versionName='4.2-debug' platformBuildVersionName='16' platformBuildVersionCode='36' compileSdkVersion='36' compileSdkVersionCodename='16'
sdkVersion:'28'
targetSdkVersion:'36'
native-code: 'arm64-v8a'
bytes=216762955
sha256=24750e48f0cd3618288ca7a0d88f0bf2765953a4f070e989d3896eea481dfac8
Static checks passed; device runtime, STT/TTS and alarm delivery not verified here.
```
