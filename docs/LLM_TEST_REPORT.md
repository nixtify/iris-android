# LLM-Testbericht: Welches Modell, welcher Prompt?

> **Hinweis 31.10.2026:** Der KI-Teil ist aus der APK ausgebaut (`dicio/app/src/ai-disabled/`), siehe `PLAN.md`. Dieser Bericht bleibt als Entscheidungsgrundlage für Phase 3. Auf dem Pixel 9 lief Gemma 4 E2B auf der GPU, der Kaltstart dauerte rund 40 Sekunden (Log des Nutzers); die Warm-Antwortzeit wurde nicht gemessen.

Alle Zahlen stammen aus tatsächlich ausgeführten Läufen (Rohprotokolle in `reports/llm-*.log`, Skripte in
`tools/llm-eval/`). **Kein Lauf fand auf dem Pixel 9 statt.** Gemessen wurde auf der x86-CPU der Cloud-Umgebung
(4 Kerne, ohne GPU). Die Zeiten sind daher nur untereinander vergleichbar, nicht als Pixel-Werte zu lesen.

Aufgabe: 20 deutsche Alltagsanfragen (Wetter in Köln in zwei Formulierungen, Wecker mit und ohne Uhrzeit, Uhrzeit,
Taschenlampe, Musik, App öffnen, Rechnen, Kalender, Aufgabe, Notiz, Timer, Navigation, Smalltalk, Wissensfrage …).
Richtig heißt: das erwartete Tool wird aufgerufen, oder (bei Smalltalk bzw. fehlender Uhrzeit) es wird **kein**
Tool aufgerufen. Die Prompts stammen aus dem Kotlin-Code der App (`PromptDumpTest` exportiert sie nach
`reports/llm-prompts-exported-from-kotlin.json`), nicht aus einer Python-Nachbildung.

## Ergebnis in einer Tabelle

| Modell / Prompt | richtig | Prompt-Tokens | Zeit je Anfrage (x86-CPU) |
|---|---|---|---|
| Qwen2.5-1.5B, alle 19 Tools, deutscher Tool-Block (erster Entwurf, wie vorherige KI) | 3/13 | 1666 | ~7 s |
| Qwen2.5-1.5B, alle 19 Tools, natives Qwen-Toolformat | 8/13 | 1779 | 7,6 s |
| Qwen2.5-1.5B, natives Format + 1 Beispiel-Dialog | 8/13 | 1874 | 7,9 s |
| Qwen2.5-1.5B, natives Format + **Tool-Auswahl per Stichwort** | 10/13 | ~100 | 3,6 s |
| Qwen2.5-1.5B, App-Prompt mit höflicher Regel („rufe es auf") | 7/20 | 515 | 3,4 s |
| Qwen2.5-1.5B, Regel „MUSST … NUR mit dem Tool-Aufruf" (R1 → R3) | 15 → 16 → 17/20 | ~450 | 3,3–3,6 s |
| Qwen2.5-1.5B, finaler App-Prompt, **direkt** | 16/20 | 544 | 3,8 s |
| Qwen2.5-1.5B, finaler App-Prompt **+ ein Korrekturversuch** der App | 20/20 | 544 | 3,8 s (+1 Aufruf) |
| **Gemma 4 E2B, natives Tool-Calling (LiteRT-LM)** | **19/20** | – | **1,7 s** |

Zur Gemma-Zeile: Der eine „Fehler" ist „Wie spät ist es?". Gemma antwortete korrekt „Es ist 09:05 Uhr" direkt
aus dem Datum im System-Prompt, ohne Tool. Das ist inhaltlich richtig. Bei „Weck mich morgen früh" fragte
Gemma selbstständig „Wann genau soll ich dich morgen früh wecken?", Qwen erfand dagegen „07:00 Uhr".

## Was daraus folgt (und im Code steht)

1. **Gemma 4 E2B ist das Standardmodell** (`ModelCatalog.DEFAULT`). Es ist beim Tool-Calling genauer, erfindet
   keine Erfolge, antwortet in sauberem Deutsch und war auf derselben CPU etwa doppelt so schnell. Qwen2.5-1.5B
   bleibt als leichte Notlösung im Katalog; seine deutschen Antworten enthalten Fehlbildungen („Präsicht!",
   „Weatherdaten").
2. **Nie alle Tools anbieten.** Kleine Modelle werden von 19 Tools überfordert und halluzinieren Erfolge. Die App
   bietet pro Anfrage nur die passenden Tools an (`ToolSelector`: Stichwörter je Tool, Tools der letzten Runde bei
   kurzen Folgesätzen, Hinweis des klassischen Dicio-Matchers). Das spart ~1200 Prompt-Tokens, also auch Zeit.
3. **Wortlaut des Prompts zählt.** Beim Qwen-Prompt hob „… MUSST du es aufrufen und antwortest NUR mit dem
   Tool-Aufruf" die Trefferquote von 7/20 auf 17/20. Das native Hermes/Qwen-Toolformat (englischer Block) war
   deutlich besser als ein deutscher Tool-Text.
4. **Schutzmechanismen sind nötig, auch bei guten Modellen** (`ClaimGuard`, `NumberGuard`, `precheck`):
   - Jeder Satz wird *vor* dem Sprechen geprüft. Behauptet er eine Aktion („Wecker ist gestellt", „Ich werde dich
     wecken"), ohne dass ein Tool `ok` gemeldet hat, wird er nicht gesprochen; das Modell bekommt einen
     Korrekturversuch, danach eine ehrliche Meldung.
   - Verweigert das Modell („Das kann ich leider nicht"), obwohl ein passendes Tool angeboten war, wird der Satz
     ebenfalls zurückgehalten und das Modell einmal aufgefordert, das Tool zu nutzen.
   - Nach Tool-Nutzung müssen alle Zahlen (Ziffern und deutsche Zahlwörter wie „zwölf") im Satz im Tool-Ergebnis
     oder in der Nutzereingabe vorkommen, sonst wird der Satz durch den Tool-Text ersetzt.
   - Wecker und Timer laufen nur, wenn der Nutzer selbst eine Zahl/Zeit genannt hat („Weck mich morgen früh" wird
     zur Rückfrage statt zu einem erfundenen 07:00-Wecker).
5. **Persönlichkeit wirkt** (`reports/llm-gemma4-persona.log`, `tools/llm-eval/gemma4_persona.py`): Dieselbe Wetterabfrage
   liefert „Na klar, Max. Köln hat gerade leichten Regen und es sind zwölf Grad. Klingt nach einem typischen
   Samstag, oder?" (frech), „… Wir haben eine gute Chance, das Wochenende produktiv zu gestalten. Hast du einen
   Plan für den Tag?" (Coach) und „Sehr geehrter Max das Wetter in Köln ist derzeit leicht regnerisch mit 12 Grad
   Celsius. Möchten Sie weitere Informationen oder eine andere Anfrage?" (Jarvis, Zitat unverändert). Die Zahlen blieben in allen Stilen korrekt.

## Grenzen dieser Messung

- Nicht auf dem Pixel 9 (Tensor G4) gemessen: weder Geschwindigkeit noch Speicherbedarf noch Wärme noch Akku, weder
  mit GPU noch mit CPU. Der GPU-Pfad von LiteRT-LM auf Tensor G4 ist **ungetestet**. Die App fällt bei GPU-Fehler
  automatisch auf CPU zurück und zeigt das im Modelltest an.
- Qwen wurde mit den HF-Originalgewichten (bf16) getestet, nicht mit dem 8-Bit-`.task`-Bundle der App.
  Quantisierung kann das Verhalten verändern.
- Gemma wurde mit der Python-Fassung der LiteRT-LM-Bibliothek (gleiche native Engine, x86) getestet; die
  Android-Anbindung (`LiteRtLmBackend`) ist kompiliert und mit Unit-Tests der Agentenschleife abgesichert, aber
  nicht mit dem echten Modell auf Android gelaufen.
- 20 Anfragen sind eine Stichprobe, keine Statistik. Mehrdeutige oder sehr umgangssprachliche Anfragen,
  Dialekte und STT-Fehler wurden nicht getestet.
- Die Sprachaufnahme ist dabei nicht beteiligt: Der Test beginnt mit sauberem Text.

## Reproduktion

```sh
python3 -m venv venv && ./venv/bin/pip install torch transformers litert-lm
# Prompts aus dem Kotlin-Code exportieren:
cd dicio && ./gradlew :app:testDebugUnitTest --tests "org.stypox.dicio.iris.agent.PromptDumpTest"
# Modelle: Qwen/Qwen2.5-1.5B-Instruct (HF), litert-community/gemma-4-E2B-it-litert-lm (gemma-4-E2B-it.litertlm)
./venv/bin/python tools/llm-eval/gemma4_tool_routing.py
```
