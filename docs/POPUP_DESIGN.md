# Pop-up über allen Apps (Phase 2)

Ziel: Wie beim Google Assistant eine **kompakte schwebende Karte** über der gerade offenen App. Kein Vollbild, kein Wechsel der App.

## Verhalten

1. Start: Assist-Geste/Power-Taste halten (Standard-Assistent), Schnellkachel oder Verknüpfung.
2. Die Karte erscheint sofort (< 300 ms) am unteren Rand, App dahinter bleibt sichtbar, leicht abgedunkelt.
3. Das Mikrofon öffnet automatisch (Marmalade STT, kurze Befehle). Live-Transkript in der Karte.
4. Nach dem Endergebnis: Befehl ausführen (Dicio-Skill), Antwort als Text in der Karte **und** gesprochen (Marmalade TTS, Persönlichkeit).
5. Karte schließt nach der Antwort von selbst (einstellbar), Tippen außerhalb oder Zurück schließt sofort; Mikrofon-Tippen unterbricht die Sprachausgabe.
6. Fehler ehrlich anzeigen („Das habe ich nicht verstanden", „Wecker an Uhr-App übergeben, nicht bestätigt"). Berechtigungen nur bei Bedarf erfragen.

## Technischer Weg (empfohlen, ohne Overlay-Berechtigung)

- Eine eigene `Activity` mit transparentem Fenster (`Theme.Translucent`, `windowIsFloating`, unten ausgerichtet, abgerundete Compose-Karte) als Ziel
  des `ASSIST`/`VOICE_COMMAND`-Intents. Das ist **kein** Systemfenster, braucht kein `SYSTEM_ALERT_WINDOW`, und funktioniert auf GrapheneOS.
- Vorlage im Repo: Dicios `SttPopupActivity` mit `SttPopupTheme` (heute für `RECOGNIZE_SPEECH`, in `AndroidManifest.xml`) und Marmalades
  Erkennungs-Sheet `app.marmalade.stt.recognizer.RecognizeSpeechSheet`.
- Datenfluss: `MarmaladeInput` → `SkillEvaluator.processInputEvent` → `SkillEvaluator.state` (Flow) → Karte. Die Skill-Ausgabe (z. B. Wetter-Karte) wird
  in der Karte wiederverwendet (`SkillOutput.GraphicalOutput`).
- Kaltstart-Ziel: Prozess läuft nur, solange die Karte offen ist. Kein Dienst im Leerlauf.

## Offene Fragen

- Marmalade-STT-Modell lädt beim ersten Mal wie lange auf dem Pixel? (Messen, bevor das Pop-up als „sofort" beworben wird.)
- Karte auch über dem Sperrbildschirm? (`showOnLockScreen` existiert in Dicios `MainActivity`; Datenschutz abwägen.)
- Soll der bestehende Vollbild-Chat erhalten bleiben (Verlauf)? Vorschlag: ja, über Antippen der Karte öffnen.
