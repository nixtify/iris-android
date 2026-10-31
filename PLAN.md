# Plan (Stand 31.10.2026)

## Entscheidungen

| Frage | Entscheidung | Grund |
|---|---|---|
| Codebasis | **Dicio-Fork als Hülle** (`dicio/`), Marmalade STT/TTS als Android-Library-Module im selben Manifest, neuer Agent-Code in `iris/` | Dicio liefert Skills, Assistent-Einstieg, Berechtigungsfluss und Chat-UI. Marmalades Oberflächen bleiben original (Nutzerwunsch). Eine Neuentwicklung hätte Wochen gekostet, ohne dass der Nutzer mehr hat. |
| Wer entscheidet? | **Das Sprachmodell** (Dicio-Matcher nur noch Hinweis/Fallback/optionaler Schnellpfad) | Nutzerwunsch „KI first"; Messungen zeigen, dass das mit passendem Prompt zuverlässig geht. |
| Modell | **Gemma 4 E2B** (LiteRT-LM, nativ Tool-Calling), austauschbar: Gemma 4 E4B, Qwen2.5-1.5B (MediaPipe), eigene `.litertlm`/`.task`, optional Cloud | `docs/LLM_TEST_REPORT.md` |
| Sicherheit | Whitelist-Tools, Typprüfung, `precheck` gegen Nutzerwortlaut, Satz-Wächter vor dem Sprechen | kleine Modelle erfinden Erfolge und Zahlen |
| Latenz | Sätze streamen zur Sprachausgabe; nur 0–6 Tools im Prompt; niedrige Temperatur | Prompt von ~1700 auf ~100–550 Tokens |
| Persönlichkeit | 5 Stile + freie Anweisungen, Sicherheitsregeln bleiben unveränderlich im Prompt | Nutzerwunsch Jarvis/Coach/frech |

## Erledigt

1. Gesamtbuild + Unit-Tests lauffähig (Fehlerursachen in `HANDOFF.md`).
2. Agent, 19 Tools, Wächter, drei Backends, Modellkatalog mit Prüfsummen und Download, Einstellungen, Modelltest-Button.
3. Modellvergleich mit reproduzierbaren Skripten.
4. Deutsche Dicio-Sätze für Taschenlampe, Benachrichtigungen, Witz.

## Offen (Reihenfolge)

1. Pixel-9-Test (`TESTANLEITUNG.md`), Zahlen zu Latenz/Speicher/Akku, GPU vs. CPU.
2. Assistant-Pop-up (kompakte Overlay-Oberfläche).
3. Echtes Dazwischenreden mit Echo-Unterdrückung; Wake Word mit dem Agenten verdrahten und testen.
4. Fehlende Tools (Telefon mit Bestätigung, Übersetzung, Kalender ändern/löschen mit Bestätigung, Kontakte).
5. Diktat-Textkorrektur per KI, STT/TTS-Einrichtung in einen geführten Erststart überführen.
6. STT-JNI aus Quellen bauen, ONNX-Runtime-Vereinheitlichung prüfen, Release-Signierung, CI.
