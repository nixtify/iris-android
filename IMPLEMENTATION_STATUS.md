# Tatsächlicher Stand (31.10.2026)

Legende: ✅ gebaut **und** automatisch getestet · 🔨 gebaut, nicht getestet · ⏳ nur teilweise · ❌ fehlt

## Gebaut und geprüft

- ✅ **Gesamtbuild**: Dicio + Marmalade STT + Marmalade TTS + LLM in **einer** ARM64-APK (`./gradlew :app:assembleDebug`
  erfolgreich, `reports/iris-build-debug-apk-success.log`). Paket `app.iris.assistant.debug`, Debug-signiert, 16-KB-ausgerichtet.
  Enthalten: sherpa-onnx (STT), espeak-ng + ONNX Runtime (TTS), MediaPipe LLM, LiteRT-LM, Vosk (Dicio-Altbestand).
- ✅ **Unit-Tests**: 52 grün (`reports/unit-tests-result.txt`), davon 31 neu für den Agenten
  (Tool-Schleife, Validierung, Schutzmechanismen, Parser, Streaming, Zahlenprüfung) und 21 bestehende von Dicio.
- ✅ **Modellverhalten** auf einer x86-CPU gemessen (`docs/LLM_TEST_REPORT.md`): Gemma 4 E2B 19/20, Qwen2.5-1.5B 16/20 direkt.

## Architektur (neu, LLM-first)

```
Mikrofon → Marmalade STT (Parakeet u. a.) ──Final──▶ IrisAssistant/Agent
                                                       │ wählt pro Anfrage 0–6 passende Tools (Stichwörter + Dicio-Hinweis)
                                                       ▼
                                  LLM (Gemma 4 E2B via LiteRT-LM · oder Qwen via MediaPipe · oder optionale Cloud)
                                     │ Tool-Aufruf (strukturiert)            ▲ Ergebnis
                                     ▼                                        │
                          ToolRegistry: Whitelist, Typ-/Bereichsprüfung, precheck gegen Nutzerwortlaut
                                     ▼
              Dicio-Skills (typisierte Daten, kein Satz-Matching) + Android-Aktionen (Wecker, Kalender, Notizen, Tasks.org)
                                     │
   Satz für Satz ◀── ClaimGuard / NumberGuard ◀── Antworttext des Modells (gestreamt)
        ▼
  Marmalade TTS (Android-TextToSpeech mit eigener Paket-ID), Satz 1 spricht, während das Modell Satz 2 schreibt
```

- Das Modell **führt nichts selbst aus**; es kann nur Werkzeuge aus der Liste vorschlagen. Schreibende Aktionen
  (Wecker, Kalender, Notiz, Aufgabe, Timer) werden im Chat als „✓ set_alarm(hour=7, minute=30)" protokolliert.
- Dicios Satz-Matcher ist nur noch (a) optionaler „Schnellbefehl"-Pfad ohne KI (Taschenlampe, Musik, Uhrzeit; per Schalter,
  Standard aus), (b) Hinweisgeber für die Tool-Auswahl, (c) Fallback, wenn **kein** Modell eingerichtet ist.

## Tools für das Modell (19)

Dicio-Skills als typisierte Tools: `get_weather`, `open_app`, `media_control`, `flashlight`, `set_timer`, `web_search`,
`navigate`, `song_lyrics`, `read_notifications`. Eigene: `calculate` (exp4j), `get_time`, `set_alarm`, `get_next_alarm`,
`open_alarm_list`, `get_calendar_events`, `add_calendar_event`, `add_note`, `list_notes`, `add_task` (Tasks.org).

## Was nicht funktioniert / fehlt (ehrlich)

| Punkt | Stand |
|---|---|
| **Gerätetest Pixel 9 / GrapheneOS** | ❌ nie ausgeführt. Alles Laufzeitverhalten (Download, Audio, GPU, Berechtigungen, Selbstbindung an Marmalade TTS) ist unbestätigt. |
| LiteRT-LM auf Android / Tensor-G4-GPU | 🔨 kompiliert, auf dem Gerät ungetestet. Fallback auf CPU eingebaut. Keine NPU-Nutzung. |
| Latenz, Speicherbedarf, Akku, Wärme | ❌ nicht gemessen (nur x86-CPU-Zahlen). |
| **Assistant-Pop-up** (kompakte Overlay-Oberfläche wie Google Assistant) | ❌ nicht gebaut. Der Assist-Aufruf öffnet Dicios Vollbild-Chat. Marmaldes Aufnahme-Sheet existiert nur für Diktat/Erkennungsdienst. |
| Live-Transkription im Chat | ⏳ Dicio zeigt Teilergebnisse an, soweit der Marmalade-Adapter sie liefert (`MarmaladeInput`); ungetestet. |
| Automatisches Unterbrechen beim Sprechen (Barge-in) | ⏳ Mikrofon-Tippen bzw. neue Teil-/Endergebnisse stoppen Sprachausgabe und Generierung. Während Iris spricht, ist das Mikrofon aus (sonst hört sie sich selbst), also kein echtes Dazwischenreden. |
| Gesprächsmodus (Mikrofon öffnet nach Rückfrage) | ⏳ nur wenn die Antwort mit „?" endet; ungetestet. |
| STT-Sprache | ⏳ `MarmaladeInput` fragt fest `de` an. Weitere Sprachen nur über Marmalades eigene Einstellungen im Diktat. |
| Dicio-Skills ohne Tool | ❌ Telefon/Kontakte, Übersetzung, Witz, „Zuhören an/aus" (Witz kann das Modell selbst). Sie laufen nur im Klassik-Modus ohne Modell. |
| Deutsche Dicio-Sätze | ⏳ ergänzt: Taschenlampe, Benachrichtigungen, Witz (kompiliert, mit Dicios Sentence-Compiler geprüft, nicht im Betrieb). Weitere Skills hatten bereits Deutsch. |
| Weckerliste | ⏳ Android erlaubt nur den *nächsten* Wecker (`AlarmManager`), keine Liste. |
| Kalender: ändern/löschen, Notizen löschen, Tasks.org-Aufgaben direkt speichern | ❌ bewusst nicht (Datenverlust-Risiko bzw. keine API-Bestätigung). Notizen sind eine app-interne Liste. |
| Intelligente Textkorrektur beim Diktat | ❌ |
| Wetter-Vorhersage | ❌ Dicio liefert nur aktuelles Wetter (OpenWeatherMap `/weather`); Tool sagt das ausdrücklich. Ohne Stadt: Standardstadt, sonst IP-Ortung über ipinfo.io (Dicio-Altverhalten). |
| Cloud-KI | ⏳ nur OpenAI-kompatible Endpunkte, Standard AUS, Antworten gekennzeichnet; API-Schlüssel liegt unverschlüsselt in app-privaten Einstellungen. Ungetestet. |
| Wake-Word, Sprecher-/Gerätesteuerung u. a. Dicio-Funktionen | unverändert von Dicio übernommen, nicht geprüft. |
| STT-JNI-Bibliotheken | ⏳ `libsherpa-onnx-jni.so`/`libmarmalade-cpu.so` stammen aus dem Original-Marmalade-STT-Build der Vorgänger-KI, nicht aus einem Quell-Build im Gradle. ONNX Runtime: STT 1.28.0 und TTS (ursprünglich 1.26.0) laufen jetzt gemeinsam auf 1.28.0. Verträglichkeit unbestätigt. |
| Release-Signatur, CI | ❌ Debug-Schlüssel; keine Workflows. |
| Lizenzprüfung | ⏳ nur gesichtet (`UPSTREAMS.md`); Gesamtwerk ist wegen Dicio (GPL-3.0) und espeak-ng (GPL-3.0-or-later) GPL-3.0. Modell- und Stimmenlizenzen separat. |
| Modell „Thomas" (TTS-Stimme) | ❓ im Quelltext nicht bestätigt; abhängig vom Marmalade-Katalog. |

## Bekannte Umgebungsfallen (für den Nachbau)

- Maven Central liefert über geteilte Egress-IPs HTTP 429. Lösung: `tools/dev/gradle-init-maven-mirror.gradle` nach
  `~/.gradle/init.d/` kopieren (Google-Mirror), plus `systemProp.org.gradle.internal.repository.max.tentatives=10`.
- Dicio braucht JDK 17 *und* 21 (Toolchain). `org.gradle.java.installations.paths` setzen.
- `marmalade-tts/third_party/espeak-ng` enthielt wegen einer verschachtelten `.gitignore` (`*.txt`) keine `CMakeLists.txt`;
  jetzt per `git add -f` im Repo. Bei neuen Snapshots wieder beachten.
- `litertlm-android` ist mit Kotlin 2.4 gebaut: `-Xskip-metadata-version-check` und feste `kotlin-stdlib`-Version in `dicio/app/build.gradle.kts`.
