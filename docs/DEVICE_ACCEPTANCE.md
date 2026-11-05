# Geräteabnahme: Iris auf der AniSync-Basis

Neue Implementierung vom 5. November 2026. [Iris-Test-APK auf GitHub](https://github.com/madebycli/Iris/releases/tag/iris-anisync-e4cffe75):
unter **Assets → Iris-Pixel-arm64.apk** herunterladen (59,5 MB). Anmeldung mit Zugriff auf das
private Repository erforderlich. Temporäre Debugsignatur: bei Signaturkonflikt vor einer nötigen
Neuinstallation Daten/Modelle sichern. Quellstand `e4cffe75`,722 JVM-Tests grün, APK in CI gebaut
und signaturgeprüft. Auf dem Pixel noch nicht geprüft. Die automatischen Tests und der APK-Build ersetzen
keine Abnahme auf dem Pixel 9/GrapheneOS. Diese Anleitung enthält keine echten Konten,
Stundenpläne oder Zugangsdaten. Sprachmodelle und Stimmen werden weiterhin in Iris eingerichtet.

## Einzelne Untis-Stunde und Raum

Untis unter **Einstellungen → Dienste** einrichten. Zuerst mit Texteingabe prüfen, danach mit
Mikrofon, damit Spracherkennung und Interpretation getrennt geprüft werden können. Die Sätze
funktionieren unabhängig davon, ob die App auf Deutsch oder Englisch eingestellt ist.

| Eingabe | Erwartetes Ergebnis |
|---|---|
| „Was ist meine nächste Stunde?“ / “My next lesson.” | Eine große Einzelkarte: Fach, Datum, Beginn/Ende, Raum, Lehrkraft; kein vollständiger Stundenplan. |
| “What is my next lesson?” / “Show me my next hour.” | Dieselbe lokale Untis-Funktion, keine Anime-Anfrage und keine KI erforderlich. |
| „Meine aktuelle Stunde“ / “My current lesson.” | Laufende Stunde, falls vorhanden; sonst die kommende. |
| „Wo ist mein nächster Raum?“ / “Next room.” | Große Raumkarte der nächsten kommenden Stunde mit Fach und Zeit. |
| „Wo muss ich hin?“ / “Which room do I have to go to?” | Raum der nächsten kommenden Stunde; „jetzt“/“now” bezieht die laufende Stunde ein. |
| “My room.” | Raum der laufenden Stunde, sonst der nächsten. |
| “Show me my next groom.” | Enge Erkennungsvariante für “next room”; allein “groom” ist kein Schulbefehl. |
| “Time table for tomorrow.” | Vollständiger Stundenplan für morgen; die Schreibweise mit Leerzeichen wird erkannt. |
| “Show my next class test.” | Eine kommende Klausur, keine Anime-Liste. |
| „Stundenplan nächste Woche“ | Klausur-/Ausflugsblöcke ersetzen zeitlich überlappende normale Stunden. |
| „Welche Stunden hätte ich sonst nächste Woche?“ | Ersetzte Stunden neben dem jeweiligen Klausur-/Eventblock. |

„Nächste“ bedeutet einen noch nicht begonnenen Block; „aktuell“/„jetzt“ darf den laufenden
verwenden. Benachbarte Doppelstunden können ein gemeinsamer Unterrichtsblock sein. Nach
Schulschluss werden die nächsten sieben Tage geprüft; es werden keine Wochenendstunden erfunden.
Eine explizite Datumsangabe begrenzt die Suche auf diesen Zeitraum.

Zusätzlich am Gerät prüfen:

1. Vor Unterrichtsbeginn, während einer Stunde, in der Pause und nach Schulschluss fragen.
2. Raum-/Lehrerwechsel sowie Unterricht am nächsten Schultag mit Untis vergleichen.
3. Eine mehrteilige Klausur mit Pause prüfen: ein längerer Block, wiederholte Raumnamen nur einmal.
4. Bei einer Klausur/einem Ausflug darf die ersetzte Stunde nicht als Zielraum genannt werden.
5. „Untis gibt diesem Konto … keinen Zugriff“ bleibt ein Fehler; keine erfundene Stunde anzeigen.
6. “We have to go” unmittelbar nach einer Schulantwort darf als Raum-Nachfrage gelten; ohne
   kurzen Schulkontext nicht. Ein anderer erkannter Skill beendet diesen Kontext.

## Aufgaben aus Tasks.org

Tasks.org muss installiert sein. Unter **Dienste → Aufgaben** die Android-Leseerlaubnis erteilen;
ein CalDAV-Konto ist für den lokalen Zugriff nicht erforderlich.

- „Meine Aufgaben“, „Aufgaben für morgen“, “Tasks next week”: Titel, Fälligkeit und Listenname
  mit Tasks.org vergleichen. Erledigte/versteckte Aufgaben dürfen nicht erscheinen.
- Auf eine Aufgabe tippen: die richtige Aufgabe muss sich in Tasks.org öffnen.
- Neue Aufgabe per Sprache übergeben und in Tasks.org selbst speichern. Iris bestätigt nur die
  Übergabe; die öffentliche Schnittstelle bestätigt das Speichern nicht.
- Zugriff verweigern/widerrufen: verständlicher Hinweis, kein automatischer Netzwerk-Fallback.
- Die vorhandene optionale CalDAV-Anbindung bleibt verfügbar, wenn Tasks.org nicht installiert ist.

## Assistentengeste und Fenster über anderen Apps

Unter **Einstellungen → Dienste → Assistent** Iris als digitalen Assistenten wählen. Android bzw.
GrapheneOS bestimmt die verfügbare Geste: bei Dreitastennavigation normalerweise Home lange
halten; Gestennavigation über die unterstützte Assistentengeste. Kein dauerhafter Overlaydienst.

1. Aus einer anderen App aufrufen, Frage stellen, per Zurück und außerhalb der Karte schließen.
2. Mehrfach hintereinander aufrufen: Mikrofon darf beim erneuten Aufruf wieder starten.
3. Verlauf, Tastatur, große Schrift und Querformat prüfen. Schatten nur aus der unteren Hälfte
   aufsteigend, oben transparent; Verlauf nutzt mehr Höhe innerhalb der System-/Tastaturabstände.
4. Schließen/Wechseln zu einer anderen App muss Mikrofon und laufende Sprache/Antwort abbrechen.
5. Lumo nur nach expliziter Aktivierung/Zustimmung prüfen. Hauptansicht und Fenster dürfen nicht
   gleichzeitig einen aktiven Web-Host besitzen. Ohne Zustimmung kein Lumo-Host im Overlay.

## Kiyori auf beiden Seiten

Benötigt den neuen Kiyori-Testbuild vom Quellstand `c956190f`, nicht nur eine ältere stabile APK:
[GitHub-Artefakt](https://github.com/animine-ai/Anihyou/actions/runs/42003573750/artifacts/13403954325).
GitHub-Anmeldung erforderlich; Artefakt läuft am 19. November 2026 ab. Im ZIP für das Pixel die
ARM64-APK wählen. Paket `app.kiyori.debug` (separater Testbuild), Version `1.8-DEBUG-c956190f`.
Die Debugsignatur ist keine Zusage für ein Update der stabil signierten Installation.

1. Kiyori-Testbuild öffnen, anmelden und Watching-/Repeating-Liste normal vollständig laden.
2. In Iris unter **Dienste → Anime-Tracker** die lokale Android-Leseerlaubnis erteilen.
3. Nächste bekannte Ausstrahlungen und Rückstand mit der gespeicherten Liste vergleichen.
4. Zugriff widerrufen, in Kiyori abmelden und Konto wechseln: alte Daten dürfen nicht weiter
   freigegeben werden. Fehlender/unvollständiger Cache darf nicht „keine Serien“ bedeuten.
5. Der Provider liest nur lokale Snapshots. Ein Iris-Zugriff darf keinen Kiyori-Netzrefresh starten.
6. **Anime-Cover herunterladen** ist standardmäßig aus: Platzhalter statt Bildabruf. Erst nach
   bewusstem Einschalten dürfen HTTPS-Cover geladen werden; beim Ausschalten wieder Platzhalter.
   Diese Zustimmung ist unabhängig von Liedtexten/Übersetzungen. Fehlender Cache oder ein leerer
   Zeitraum muss als gespeicherter Wissensstand formuliert werden, nicht als vollständige Live-Auskunft.

Grenze: Der Cache enthält jeweils die **nächste bekannte** zukünftige Episode der gespeicherten
Watching-/Repeating-Liste. Er ist kein vollständiger Ausstrahlungskalender und belegt keine bereits
heute ausgestrahlten Episoden. Unbekannte Episodenzahlen bedeuten nicht „alles aufgeholt“.

## Rückmeldung

Bei Fehlern Eingabe, Sprache, Uhrzeit, erwartetes Ergebnis und sichtbare Antwort notieren. Bei
Untis zusätzlich sagen, ob die Stunde schon begonnen hatte. Protokolle/Screenshots vor öffentlichem
Teilen von Kontaktnamen, Schule, Terminen und Zugangsdaten bereinigen.
