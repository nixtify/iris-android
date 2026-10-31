# Testanleitung – Pixel 9 mit GrapheneOS

Stand 31.10.2026. **Diese APK wurde noch auf keinem Gerät ausgeführt.** Gebaut, signiert (Debug-Schlüssel) und die
Agentenlogik per Unit-Tests geprüft ist; ob Installation, Modell-Download, GPU-Betrieb, Mikrofon, Sprachausgabe
und Berechtigungen auf dem Pixel funktionieren, zeigt erst dieser Test. Bitte jeden Punkt mit ✓ / ✗ und dem
beobachteten Verhalten zurückmelden, besonders ✗.

APK: `app-debug.apk` (257 MB), Paket `app.iris.assistant.debug`, SHA-256 siehe `artifacts/README.md`.

## 0. Installation

1. Dateiquelle (z. B. „Dateien") das Installieren erlauben, APK installieren. Oder per USB: `adb install -r app-debug.apk`.
2. Beim ersten Start öffnet sich automatisch „Iris – KI, Stimme, Persönlichkeit". (Später: Einstellungen → oberster Eintrag.)

## 1. Spracherkennung (Marmalade STT, original Oberfläche)

1. Im Iris-Menü „Spracherkennung (Marmalade STT)" öffnen. Dort Modell wählen und herunterladen, z. B. **Parakeet**
   (deutsch möglich, ca. 670 MB). Mikrofonberechtigung erlauben.
2. ✓/✗ Modell lädt, Download lässt sich pausieren/fortsetzen, Einstellungen verhalten sich wie in der Original-App.

## 2. Sprachausgabe (Marmalade TTS, original Oberfläche)

1. „Sprachausgabe (Marmalade TTS)" öffnen, eine **deutsche Stimme** herunterladen. Der Auftrag nennt „Thomas"; ob diese Stimme im Katalog steht, ließ sich im Quelltext nicht bestätigen. Bitte notieren, welche deutschen Stimmen angezeigt werden.
2. Testsatz in der Marmalade-Oberfläche abspielen. ✓/✗ Ton kommt, Stimme klingt wie in der Original-App.
3. Wichtig: Iris spricht ausschließlich über diese in der App eingebaute Engine (sie bindet sich per Paketnamen).
   Falls Iris stumm bleibt, nur Text zeigt oder „Toast" erscheint → das melden (Selbstbindung ist ungetestet).

## 3. KI-Modell

1. „KI-Modell (lokal)": **Gemma 4 E2B** herunterladen (2,6 GB, WLAN, ~10 Min.), dann „Verwenden".
   Die App prüft die SHA-256-Prüfsumme; bei Fehler wird die Datei verworfen.
2. **„Modell testen"** drücken und die ausgegebene Zeile notieren („erstes Wort nach … ms, gesamt … ms",
   Backend „GPU" oder „CPU, GPU nicht verfügbar").
3. Falls GPU abstürzt oder sehr langsam ist: Schalter „GPU verwenden" aus, erneut testen. Beide Werte melden.
   (Es wird keine NPU genutzt.)

## 4. Persönlichkeit (optional)

Name, dein Name, Stil (Sachlich / Freundlich / Frech / Coach / Jarvis) und eigene Anweisungen setzen, dann Befehle
unten erneut stellen. ✓/✗ Ton ändert sich, Zahlen/Ergebnisse bleiben korrekt.

## 5. Sprachbefehle (Mikrofon-Taste im Hauptbildschirm)

| Sage | Erwartet |
|---|---|
| „Wie wird das Wetter in Köln?" / „Kannst du mir sagen, wie das Wetter in Köln wird?" | Wetterkarte erscheint (aktuell, keine Vorhersage), Antwort nennt nur diese Werte. Braucht Internet. |
| „Stell mir einen Wecker auf 7 Uhr 30." | Uhr-App stellt den Wecker; Iris sagt „bestätigt" nur, wenn Android den nächsten Wecker so meldet, sonst „an die Uhr-App übergeben". |
| „Weck mich morgen früh." | Rückfrage nach der Uhrzeit, **kein** Wecker. |
| „Wann klingelt mein nächster Wecker?" | Nennt den nächsten Wecker (Android liefert keine ganze Liste). |
| „Wie spät ist es?" | Uhrzeit. |
| „Stell einen Timer auf zehn Minuten." | Dicio-Timer läuft. „Stell einen Timer" ohne Dauer → Rückfrage. |
| „Mach die Taschenlampe an / aus." | Lampe schaltet, Bestätigung. |
| „Spiel das nächste Lied." / „Pausiere die Musik." | Medientaste; braucht laufenden Player. |
| „Öffne die Kamera." | App startet; unbekannte App → ehrliche Absage. |
| „Was ist 17 mal 23?" | 391 über den Rechner-Tool. |
| „Welche Termine habe ich morgen?" | fragt Kalender-Berechtigung, liest Termine. |
| „Trag morgen um 15 Uhr Zahnarzt in den Kalender ein." | speichert direkt (mit Berechtigung) oder öffnet den Kalender-Editor („erst gespeichert, wenn du bestätigst"). |
| „Schreib auf: Milch kaufen." | Notiz in der Iris-Notizliste (app-intern). |
| „Setz Milch auf meine Aufgabenliste." | öffnet Tasks.org mit vorbereitetem Titel (falls installiert); Speichern musst du dort. |
| „Lies meine Benachrichtigungen vor." | braucht Benachrichtigungszugriff (Dicio führt dich dorthin). |
| „Erzähl mir kurz, warum der Himmel blau ist." / Smalltalk | normale Antwort ohne Tool. |
| Wetter bei Flugmodus | ehrliche Fehlermeldung, kein erfundenes Wetter. |

Mitzumelden: Zeit vom Ende des Sprechens bis zum ersten gesprochenen Wort (grob gestoppt), ob Sätze schon
gesprochen werden, während das Modell weiterschreibt, und ob die Mikrofon-Taste während der Ausgabe sofort
unterbricht.

## 6. Diktat in anderen Apps

Einstellungen → System → Tastatur → Bildschirmtastatur: **Marmalade voice typing** aktivieren und in einem Textfeld
wählen. Außerdem unter „Spracheingabe" bzw. Standard-Apps die Marmalade-Erkennung wählen. ✓/✗ Diktat funktioniert.
(Intelligente Textkorrektur per KI ist **nicht** gebaut.)

## 7. Fehlerfälle

Flugmodus, Berechtigung verweigern, Mikrofon verweigern, App „Tasks.org" nicht installiert, Modell löschen und
Befehl sprechen (dann fällt Iris auf die klassische Dicio-Erkennung zurück, ohne Persönlichkeit). Kein Fehler darf
als Erfolg gesprochen werden.
