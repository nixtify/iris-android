# Prompt für die umsetzende KI (kopierbar)

Kopiere alles unterhalb der Linie in eine neue KI-Sitzung mit Zugriff auf das Repository `madebycli/Iris` (Branch `claude/iris-llm-first`, dort ist der aktuelle Stand).

---

Du setzt das Android-Projekt **Iris** weiter um: ein sprachgesteuerter Assistent „Alexa 2.0" **ohne Sprachmodell**. Repository: `https://github.com/madebycli/Iris`, Branch `claude/iris-llm-first`
(dort weiterarbeiten, neue Arbeit auf einem eigenen Branch davon, nicht direkt auf `main`). Nutzer spricht Deutsch; antworte dem Nutzer auf Deutsch, Code und Kommentare dürfen Englisch sein.

## Lies zuerst, in dieser Reihenfolge

1. `README.md`, `.ai/CONTEXT.md`
2. **`docs/ALEXA2_PLAN.md`** – das aktuelle Ziel, die Architektur, die Meilensteine M0–M7 mit Abnahmekriterien. **Das ist deine Aufgabenbeschreibung.**
3. `PLAN.md` (Gesamtvision, Regeln), `HANDOFF.md` (wo was im Code liegt, Build), `IMPLEMENTATION_STATUS.md` (was geprüft ist), `docs/PERSONALITY_WORKFLOW.md`, `docs/POPUP_DESIGN.md` (später), `TESTANLEITUNG.md`.
4. Nur bei Bedarf: `docs/LLM_TEST_REPORT.md` und `dicio/app/src/ai-disabled/` (ausgebauter KI-Code; Vorlagen für Kalender-/Notizen-/Tasks.org-Zugriffe in `…/tools/AndroidTools.kt`).

## Kurzfassung des Auftrags

- **Kein LLM.** Verstehen über deterministische Regeln (neue `IntentRouter`-Schicht mit Slot-Extraktoren für Ort, Datum, Uhrzeit, Dauer; Dicios Satzmuster nur als Fallback).
- **Deutsch und Englisch erstklassig**, danach Französisch und weitere. Fehlende Dicio-Skills/Sätze für Deutsch/Englisch ergänzen bzw. portieren.
- **Wetter reparieren und erweitern**: „Wetter morgen in Köln" scheitert heute, weil `dicio/app/src/main/sentences/de/weather.yml` das Muster `wetter .where.` hat und „morgen in Köln" als Stadt nimmt;
  `WeatherSkill` kennt nur das aktuelle Wetter. Ziel: heute/morgen/Wochentag/nächste Stunden, Ort wird erst nach Entfernen von Datums-/Zeitwörtern bestimmt, Geokodierung, Regel „Jacke/Schirm" aus den Daten, Antworten nennen Ort und Zeitraum.
- **Wecker/Timer/Kalender** für DE+EN verbessern („Wann muss ich morgen aufstehen?", „Habe ich morgen Zeit?", Termin anlegen mit Bestätigung).
- **Neue Oberfläche im Marmalade-Design** (eine Activity, ein NavHost, ein Theme; Bausteine aus `marmalade-ui`, Bildschirme aus `marmalade-stt`/`marmalade-tts`); Dicios Oberfläche (`ui/home`, `ui/nav`) wird nicht mehr angezeigt.
  Hauptansicht: Mikrofon-Knopf + Chatverlauf (Du / Iris) + Live-Transkript. **Einstellungen zusammengeführt**: die Marmalade-STT- und -TTS-Bildschirme als Unterseiten derselben Navigation, nicht als eigene Activities, damit es nicht nach „zwei Apps ineinander" aussieht.
- **Marmalade STT und TTS bleiben der Ein-/Ausgang** und behalten ihre Original-Funktionen (Modelle, Stimmen, Einstellungen, Diktat-Tastatur). Sprache der Erkennung/Stimme folgt der App-Sprache (heute fest `"de"` in `MarmaladeInput`).

## Harte Regeln (aus dem Projekt)

1. **Ehrlichkeit.** Nie Erfolg melden, den die App nicht bestätigen kann (Wecker: nur „bestätigt", wenn `getNextAlarmClock()` es zeigt). Keine erfundenen Werte. Gerätetests nur als bestanden melden, wenn sie wirklich liefen. Keine Benutzeroberfläche, die etwas vortäuscht.
2. **Kein Hintergrunddienst, kein Dauerverbrauch.** Der Nutzer will im Leerlauf null Verbrauch. Nichts vorladen, wenn die App nicht offen ist.
3. **Android only** (Pixel 9, GrapheneOS, **keine Google-Dienste**, minSdk 28). Keine Abhängigkeit von Google Play Services.
4. **Marmalade-Originalfunktionen nicht verlieren.** Einbetten statt neu schreiben; wo etwas wegfällt, im Plan begründen.
5. **Persönlichkeit** läuft über `iris/agent/PersonaPack.kt` (Situationen + Platzhalter); der Router liefert Situation + echte Werte, nie Fließtext. Neue Situationen dort und in `docs/PERSONALITY_WORKFLOW.md` ergänzen, Parser-Tests anpassen.
6. **Keine Schlüssel, Zugangsdaten oder APKs committen** (APK > 100 MB; Prüfsumme in `artifacts/README.md`).
7. **GPL-3.0** respektieren (Dicio, espeak-ng); Lizenzdateien nicht entfernen. Bedingungen externer Dienste (z. B. Open-Meteo) vor dem Einbau lesen und im Repo festhalten.
8. Kleine, markierte Eingriffe in Dicio-Dateien („Iris:"); neuer Code unter `dicio/app/src/main/kotlin/org/stypox/dicio/iris/`.

## Arbeitsweise

- Meilensteine in der Reihenfolge M0 → M7 abarbeiten. Nach jedem: `cd dicio && ./gradlew :app:testDebugUnitTest :app:assembleDebug --no-daemon`, committen, pushen, `IMPLEMENTATION_STATUS.md` und `HANDOFF.md` aktualisieren (Was geprüft ist, was nicht). Tests zuerst, wo möglich (Golden-Korpus `src/test/resources/nlu/{de,en}.tsv`).
- **Build-Umgebung** (aus `IMPLEMENTATION_STATUS.md`): JDK 21 und 17 (`org.gradle.java.installations.paths`), Android SDK 36/NDK 26.3.11579264/CMake 3.22.1, bei Maven-429 `tools/dev/gradle-init-maven-mirror.gradle`. Marmalade-Module müssen dieselbe Compose-BOM wie die App nutzen.
  Erstbuild ~8 Minuten, danach ~1 Minute. Lange Befehle im Hintergrund starten.
- Wenn du ein Gerät nicht hast: nichts als „getestet auf dem Pixel" ausgeben. Liste stattdessen für den Nutzer genau auf, was er testen soll (ergänze `TESTANLEITUNG.md`).
- Bei echten Entscheidungen, die der Nutzer treffen muss (z. B. Wetterdienst, Datenschutz), kurz mit Optionen nachfragen; sonst sinnvolle Standardwerte wählen und dokumentieren.
- Der Nutzer möchte keine langen Erklärungen, sondern lauffähige Teilergebnisse. Gib nach jedem Meilenstein eine kurze Zusammenfassung: was geändert, was getestet (mit Zahlen), was offen ist, was der Nutzer auf dem Handy prüfen soll.

## Erste Schritte (M0 und M1)

1. Repo klonen, Branch auschecken, Build und Tests ausführen (35 Tests müssen grün sein). Ergebnis in `reports/` festhalten.
2. `docs/LANGUAGE_MATRIX.md` per Skript erzeugen (Skill × Sprache aus `sentences/*/` und `skill_definitions.yml`).
3. `iris/nlu/` anlegen: `Normalizer`, `DateExtractor`, `TimeExtractor`, `PlaceExtractor`, `DurationExtractor`, `IntentRouter` (DE/EN), Golden-Korpus mit mindestens 150 Zeilen je Sprache (alle Beispiele des Nutzers: „Was sagt das Wetter heute?", „Wetter morgen in Köln", „Wie wird das Wetter morgen in Hamburg?", „Wetter Berlin", „Brauche ich eine Jacke, soll es in den nächsten Stunden regnen?", „Habe ich morgen Zeit?", „Wann muss ich morgen aufstehen?", „Stell einen Wecker auf halb sieben", „Timer für zehn Minuten" und englische Entsprechungen).
4. `SkillEvaluator.evaluateMatchingSkill` so erweitern, dass zuerst der `IntentRouter` greift, danach Dicios `SkillRanker`, zuletzt „nicht verstanden" mit Vorschlägen.
5. Weiter mit M2 (Wetter v2) wie in `docs/ALEXA2_PLAN.md`.

Fertig ist ein Meilenstein erst, wenn seine Abnahmekriterien in `docs/ALEXA2_PLAN.md` Abschnitt 5 erfüllt, die Tests grün, die Doku aktualisiert und alles gepusht ist.
