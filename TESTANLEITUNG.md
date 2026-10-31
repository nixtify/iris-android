# Testanleitung – Pixel 9 mit GrapheneOS (Phase 1, ohne KI)

Stand 31.10.2026. Bitte jeden Punkt mit ✓ / ✗ und dem beobachteten Verhalten zurückmelden (bei ✗ am besten mit dem Logcat, wie bisher).
APK: `app-debug.apk`, Paket `app.iris.assistant.debug`, SHA-256 in `artifacts/README.md`. Kommt die Datei als `….apk.zip` an, `.zip` entfernen.
Wichtig: **Bitte erst deinstallieren** (alte Version mit Absturz), dann installieren.

## 1. Spracherkennung (Marmalade STT)

Beim ersten Start öffnet sich „Iris – Sprache und Persönlichkeit". „Spracherkennung (Marmalade STT)" öffnen → Modell wählen und laden (z. B. Parakeet),
Mikrofon erlauben. ✓/✗ **Kein Absturz mehr in der Modellauswahl** (das war der Fehler im letzten Log).

## 2. Sprachausgabe (Marmalade TTS)

„Sprachausgabe (Marmalade TTS)" → deutsche Stimme (bei dir „Thomas" bzw. die geladene) wählen, Testsatz abspielen. ✓/✗

## 3. Befehle (Mikrofon-Taste im Hauptbildschirm)

| Sage | Erwartet |
|---|---|
| „Wie spät ist es?" | Uhrzeit, sofort |
| „Wie wird das Wetter in Köln?" | Wetterkarte (aktuell, keine Vorhersage), braucht Internet |
| „Stell mir einen Wecker auf 17 Uhr." / „Timer für 17 Uhr" | Uhr-App stellt den Wecker. Iris sagt „bestätigt" nur, wenn Android den nächsten Wecker so meldet, sonst „an die Uhr-App übergeben" |
| „Wann klingelt mein nächster Wecker?" | nennt den nächsten Wecker |
| „Stell einen Timer auf zehn Minuten." | Timer läuft |
| „Mach die Taschenlampe an / aus." | Lampe schaltet |
| „Spiel das nächste Lied." / „Pause" | Medientaste (Player muss laufen) |
| „Öffne die Kamera." | App startet; unbekannte App → ehrliche Absage |
| „Was ist siebzehn mal dreiundzwanzig?" | Ergebnis |
| „Lies meine Benachrichtigungen vor." | braucht Benachrichtigungszugriff |

Zu melden: **Wie viele Sekunden** vom Ende deines Satzes bis zur gesprochenen Antwort (grob gestoppt), und ob das Mikrofon-Tippen die Ausgabe sofort stoppt.

## 4. Persönlichkeit

Einstellungen → Iris. Standard: **Sekretär (Jarvis)** („Sehr wohl.", „Verstanden."). Stile durchprobieren (z. B. Frech: „Ja, wie du willst, Chef.").
**Import:** „Vorlage für die KI kopieren" → in Lumo/ChatGPT/… einfügen, Persönlichkeit hinten beschreiben → Antwort in Iris einfügen → „Prüfen und importieren".
✓/✗ Import klappt; bei Fehlern: genaue Meldung von Iris notieren. Danach Befehle aus Punkt 3 erneut: Antworten klingen im neuen Stil, **Werte bleiben korrekt**.

## 5. Diktat in anderen Apps (optional)

Einstellungen → System → Tastatur → Bildschirmtastatur: „Marmalade voice typing" aktivieren und wählen. ✓/✗ (KI-Textkorrektur gibt es nicht.)

## 6. Fehlerfälle

Flugmodus + Wetter → ehrliche Fehlermeldung. Berechtigung verweigern → keine Erfolgsmeldung. Unverständlicher Satz → „nicht verstanden" statt Fantasieantwort.
