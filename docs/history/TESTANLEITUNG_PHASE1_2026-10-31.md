> Historisch und überholt. Aktuelle Einrichtung/Tests: ../../TESTANLEITUNG.md.
> Keine Anleitung für die aktuelle APK. Frühere Systemrollen-/Wetterdienst-Angaben gelten nicht mehr.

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

## M0/M1 – zusätzliche Abnahme (02.11.2026)

1. **M0 offen:** STT-Einrichtung und Modellauswahl öffnen. Stürzt sie weiterhin ab? Ohne echten Gerätetest wird der Punkt nicht als bestanden markiert.
2. „Wetter morgen in Köln“ und „Wie wird das Wetter morgen in Hamburg?“: M1 nennt Ort und morgen, meldet aber noch fehlende Vorhersage (M2). Es darf keine Stadt namens „morgen in Köln“ angefragt und kein aktueller Wert als Prognose gesprochen werden.
3. „Wetter Berlin“: aktueller Dicio-Wetterabruf für Berlin. „Was sagt das Wetter heute?“ ohne Ort: Rückfrage nach Stadt; danach „Köln“ sagen. Noch kein automatischer Standardort im neuen Router.
4. „Stell einen Wecker auf halb sieben“: Zielzeit 06:30 an Uhr-App; „bestätigt“ nur nach dem vorhandenen Android-Nachweis. „Wecker morgen früh“: Rückfrage nach Uhrzeit; datierte Ausführung bleibt M3.
5. „Timer für zehn Minuten“, Rückfrage „Timer“ → „zehn Minuten“, Timer abfragen/stoppen. Dicios bestehende Timer-Bestätigungen bleiben bestehen.
6. App-Sprache Englisch wählen: „Weather tomorrow in London“, „set an alarm for 6:30“, „set a timer for ten minutes“. **Noch offen bis M6:** STT-/TTS-Sprache folgt noch nicht durchgängig der App-Sprache; englische Befehle nötigenfalls tippen.
7. „Habe ich morgen Zeit?“/„When do I have to get up tomorrow?“ werden als Kalender-/datierte Weckerfrage erkannt, aber nur im bereits nachweisbaren Umfang beantwortet; keine Termine oder Wecker erfinden.
8. Eine neue klare Frage während einer Rückfrage ersetzt den offenen Dialog („Wetter morgen“ → „Wie spät ist es?“). Unverständliches bekommt Beispielsätze.

Keine Neuinstallation/Deinstallation pauschal nötig. Beim Wechsel von Signaturen Installation nicht erzwingen; im Zweifel Fehlermeldung melden. Keine dieser Geräteprüfungen wurde hier ausgeführt.

