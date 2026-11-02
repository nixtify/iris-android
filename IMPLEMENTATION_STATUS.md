## Neueste Parser-Erweiterung: natürliche Satzteile (02.11.2026)

**479 JVM-Tests / 0 Fehler**, APK-Build erfolgreich (1m56s); neue APK-Signatur/ZIP-Ausrichtung geprüft.
DE196/EN192 Golden-Zeilen plus 9 Kompositionstests. Keine Gerätetests dieser Fassung.
Explizite Ortsbezüge im selben Satz, variable Wetter-Satzreihenfolgen, Rückfragen bei widersprüchlichen
Orten/Uhrzeiten implementiert. Allgemeiner Fuzzy-Matcher und mehrturniger Standortkontext noch offen.
Aktuelle APK: `artifacts/README.md`; Details `reports/NATURAL_PHRASES_VERIFICATION.md`.

## Aktueller Stand: gemeinsame UI / Breezy / datierte Wecker (02.11.2026)

Der folgende Altbestand beschreibt frühere Builds. Für `codex/unified-voice-ui` gilt:

| Bereich | Implementiert | Tatsächlich am Gerät geprüft |
|---|---|---|
| Sprachchat Home (Du/Iris, Live-Text, Mikrofon/Text) | ja, ein NavHost/Marmalade-Theme | nein |
| Gemeinsames Menü inkl. Dicio-Skill-Einstellungen | ja; originale Marmalade-Ziele eingebettet | nein |
| STT/TTS-Einrichtung mit Gesamt-/Restseiten | ja; tatsächliche Originalschritte | nein |
| Marmalade-Modelle, Stimmen, Effekte, Reader, Diktat, Benchmarks | originale Seiten erhalten | nein |
| Zeit / deterministischer DE/EN-Router | ja, Dicio-Fallback erhalten | nein |
| Wecker morgen um 13 Uhr | AlarmManager + explizite Freigaben + ehrlicher Bestätigungsstatus | nein; gesperrt/Neustart/Ton offen |
| Wetter morgen in Paris | Breezy-Import, sofern Paris/Tag im frischen Snapshot vorhanden | nein; echte Breezy-Weitergabe offen |
| Wetterdienst/Geokodierung in Iris | bewusst keiner; Nutzerwunsch Breezy | entfällt |
| Wetter nach Stunde, nächste Stunden | noch nicht angebunden, meldet fehlenden Zeitraum | nein |
| Kalender/Notizen/Tasks.org | noch nicht aktiv | nein |
| LLM | aus aktiven Source-Sets entfernt; Altcode `ai-disabled` | kein LLM in dieser Pipeline |
| Dauerlauschen / TTS-Keepalive | deaktiviert, aus sichtbaren Einstellungen entfernt | Leerlaufverbrauch nicht gemessen |

Genaue automatische Ergebnisse: `reports/UNIFIED_UI_VERIFICATION.md`. Ältere Aussagen wie „null
Speicherverbrauch“, „läuft sofort“ oder Gerätemessungen früherer APKs sind **keine Messung dieser Fassung**.

# Tatsächlicher Stand (31.10.2026, Phase 1: „gute Alexa" ohne KI)

Legende: ✅ gebaut **und** automatisch getestet · 🔨 gebaut, nicht getestet · ⏳ teilweise · ❌ fehlt

## Was die App jetzt ist

Eine Android-APK (ARM64, Debug-signiert), die **Dicio** (Befehle/Skills), **Marmalade STT** (Spracherkennung, Diktat-Tastatur) und
**Marmalade TTS** (Sprachausgabe, Stimmen) zusammen enthält, mit einer **einstellbaren Persönlichkeit** namens „Iris". **Keine KI.** Alles
läuft sofort, offline (außer Wetter/Suche/Lyrics), ohne Hintergrunddienst und ohne Speicherverbrauch im Leerlauf.

```
Mikrofon → Marmalade STT ─Final─▶ SkillEvaluator
            ├─ Wecker-Befehle (ClassicIntents: "Wecker auf 17 Uhr", "Timer für 17 Uhr", "nächster Wecker") → AlarmActions (Uhr-App-Intent)
            └─ Dicio-Skills (Wetter, Zeit, Timer, Taschenlampe, Medien, App öffnen, Rechner, Suche, Navigation, Lyrics, Benachrichtigungen …)
                      │ Ergebnis (echte Werte)
                      ▼
           Persönlichkeit: importiertes Paket (Satzvorlagen + Wortbausteine) setzt die echten Werte in Sätze ein
                       oder eingebauter Stil (kurze Bestätigung + Dicios Text)
                      ▼
            Marmalade TTS spricht (Android-TextToSpeech mit der eigenen Paket-ID)
```

## Geprüft (automatisch)

- ✅ Gesamtbuild `:app:assembleDebug` erfolgreich, Paket `app.iris.assistant.debug`, Debug-signiert, 16-KB-ausgerichtet (`reports/`).
- ✅ **35 Unit-Tests grün** (`:app:testDebugUnitTest`): 9 Persönlichkeits-Format (Parser, Validierung, Rendering), 5 Wecker-/Satzmuster, 21 bestehende Dicio-Tests.
- ✅ Die KI-Modell-Messungen vom PC (Gemma 4 E2B, Qwen2.5) stehen in `docs/LLM_TEST_REPORT.md`; sie betreffen den ausgebauten KI-Teil.

## Aus dem Log des Nutzers (erster Gerätelauf, 31.10.2026)

- ✅ Installation und Start auf dem Pixel 9 (Android 17) liefen.
- ✅ Marmalade TTS spricht in der App: Stimme „thorsten" (Kokoro), Synthese in 714 ms.
- ✅ Gemma 4 E2B lief auf der Pixel-GPU (OpenCL), Kaltstart ~40 s – Grund für den KI-Ausbau.
- ❌ **Absturz** in der Marmalade-STT-Einrichtung (`NoSuchMethodError FlowRow`, Compose-Versionskonflikt). **Behoben im Quellcode** (Marmalade-Module nutzen jetzt die Compose-BOM der App), **auf dem Gerät noch nicht bestätigt**.

## Was fehlt oder ungeprüft ist

| Punkt | Stand |
|---|---|
| Gerätetest der aktuellen APK (STT-Einrichtung, Befehle, Persönlichkeit-Import) | ❌ steht aus (`TESTANLEITUNG.md`) |
| **Pop-up über allen Apps** | ❌ Plan in `docs/POPUP_DESIGN.md`, nächste große Aufgabe |
| Antwortzeit Ende-Sprechen → Antwort | ❌ nie gemessen |
| Wecker-Befehle | 🔨 `ClassicIntents` getestet; Uhr-App-Verhalten auf dem Gerät ungeprüft; Bestätigung nur über `getNextAlarmClock` |
| Persönlichkeit importieren | ✅ Parser/Rendering getestet; 🔨 Oberfläche (Einfügen, Datei, Kopieren der KI-Vorlage) ungetestet |
| Wetter „morgen" | ❌ Dicio liefert nur aktuelles Wetter |
| Deutsche Dicio-Sätze | ⏳ ergänzt: Taschenlampe, Benachrichtigungen, Witz (kompiliert); sonst Dicios vorhandene Deutsch-Muster |
| Kalender, Notizen, Tasks.org | ⏳ Code liegt im ausgebauten KI-Ordner (`ai-disabled/…/AndroidTools.kt`), noch nicht als Befehle verdrahtet |
| Diktat in anderen Apps (Marmalade „voice typing") | 🔨 enthalten, ungetestet; ❌ KI-Textkorrektur |
| Freie Gespräche / KI | ❌ ausgebaut, siehe `PLAN.md` Phase 3 |
| STT-JNI-Bibliotheken | ⏳ `libsherpa-onnx-jni.so`/`libmarmalade-cpu.so` stammen aus dem Original-Marmalade-STT-Build der Vorgänger-KI, nicht aus einem Quell-Build; ONNX Runtime einheitlich 1.28.0 (TTS war 1.26.0), Verträglichkeit unbestätigt |
| APK-Größe 258 MB | ⏳ Marmalade-TTS-Start-Modelle (Assets) und unkomprimierter Debug-Code; Release-Build mit R8 offen |
| Release-Signatur, CI | ❌ |
| Lizenzen | ⏳ nur gesichtet (`UPSTREAMS.md`): Gesamtwerk GPL-3.0 (Dicio, espeak-ng); Stimmenlizenzen separat prüfen |
| Stimme | Der Nutzer nutzt die Stimme „Thomas" (älterer, seriöser Mann); Persönlichkeit soll dazu passen: Standard-Stil „Sekretär (Jarvis)" |

## Bekannte Umgebungsfallen (Nachbau)

- Maven Central liefert über geteilte IPs HTTP 429: `tools/dev/gradle-init-maven-mirror.gradle` nach `~/.gradle/init.d/` kopieren.
- Dicio braucht JDK 17 und 21 (`org.gradle.java.installations.paths`).
- `marmalade-tts/third_party/espeak-ng`: verschachtelte `.gitignore` (`*.txt`) hatte alle `CMakeLists.txt` entfernt → `git add -f`.
- Marmalade-Module müssen mit derselben Compose-BOM kompiliert werden wie die App (`platform(libs.compose.bom)`), sonst `NoSuchMethodError` zur Laufzeit.

## Update 02.11.2026: M0

Automatischer Ausgangsstand bestätigt: Build erfolgreich, 35 Tests / 0 Fehler. Details und Umgebungsparameter: `reports/M0_BASELINE.md`. Sprachmatrix durch `tools/dev/generate-language-matrix.py` erzeugt und mit `--check` geprüft. M0 bleibt hinsichtlich der STT-Einrichtung auf dem Pixel offen; keine Geräteprüfung in dieser Sitzung. M1 wird unabhängig davon entwickelt.

## Update 02.11.2026: M1 Verstehen v1

IntentRouter und sechs reine DE/EN-Parser unter `iris/nlu/`. IntentBridge bindet Wetter/Zeit/Timer typisiert an Dicio an; Kalender und datierte Wecker bleiben M3. Rückfragen und Follow-ups sowie DE/EN-Standardvorlagen in PersonaPack ergänzt. Kein LLM. Wetter-Zeitwörter werden vor der Ortserkennung entfernt; Vorhersagen werden bis M2 ausdrücklich als nicht verfügbar gemeldet, statt aktuelle Daten vorzutäuschen.

Geprüft: 402 Unit-Tests / 0 Fehler, Build erfolgreich (2m27s), darunter 178 deutsche und 177 englische Golden-Zeilen. Siehe `reports/M1_VERIFICATION.md` und JUnit-XML. Keine Gerätetests, keine Zielgerät-Latenzmessung. M0-Geräteabnahme weiterhin offen. M2-Wetterdienstwahl beim Nutzer angefragt (Open-Meteo: Konditionen gelesen, API-Logs bis 90 Tage); noch kein neuer Dienst eingebaut.

Für die Weiterarbeit: `IntentRouter` → `IntentBridge` → vorhandener SkillEvaluator-Ergebnispfad. Der frühere classicIntent-Aufruf ist aus dem aktiven Pfad entfernt; ClassicIntents bleibt als historische, getestete Vorlage erhalten. Neue Antwortsituationen stehen zentral in PersonaPack/PersonaDefaults und im Persönlichkeits-Workflow.

Letzter geprüfter M1-Stand: **407 Unit-Tests / 0 Fehler**, APK-Build erfolgreich in 2m04s. Zusätzlich abgesichert: übergroße/ungültige Zeiträume und explizite Wetter-Uhrzeiten. Aktuelle JUnit-Berichte/Prüfsumme in reports/M1_VERIFICATION.md. M0-Pixel-Abnahme und M2-Wetterdienstwahl weiterhin offen.

Aktuelle automatische Prüfung: **437 Tests / 0 Fehler**, APK-Build grün, AndroidTest-Kotlin kompiliert; Signatur und 16-KB-ZIP-Ausrichtung erfolgreich. Kein Gerät angeschlossen. APK-SHA-256 `45a76286eefbf999ec5dd4f8d2ac8b7371296cf563f8fbcfceff741ffead4ef2`.
