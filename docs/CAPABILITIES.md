# Optionales Lumo vor den vorhandenen Funktionen

Der neue Nutzerauftrag ersetzt den früheren LLM-Ausschluss. Einstellungen → KI / Lumo aktiviert
den normalen Lumo-Webclient direkt in Iris, ohne zusätzliche API-Server. Lumo kann native Requests
für die tatsächlich aktivierten unten beschriebenen Funktionen stellen; Ausführung/Rechte/echte
Antworten bleiben bei Iris. Klassischer Modus bleibt ohne Aktivierung erhalten. Wetter nur Breezy,
private Ergebnisse bleiben lokal. Pro Turn eine Funktion. Details: [LUMO_INTEGRATION.md](LUMO_INTEGRATION.md).

# Iris: Fähigkeiten und Sprachbeispiele

Stand 02.11.2026, Branch `codex/iris-shortcuts-music`. **Implementiert** bedeutet Code und
Automatikprüfungen vorhanden; die tatsächliche Pixel-/Provider-/Audioabnahme bleibt offen.
Der große Zielkatalog mit künftigen Varianten steht in [IRIS_EXPANSION.md](roadmap/IRIS_EXPANSION.md).

## In dieser Erweiterung implementiert

| Bereich | Deutsche Beispiele | Englische Beispiele | Ergebnis/Grenze |
|---|---|---|---|
| Bestätigen | Ja; Y-A; Yeah; Ja bitte; Mach das | Yes; Yeah; Yep; Yes please | Nur bei offener passender Bestätigung. „Ja, aber nicht …“ führt nichts aus |
| Ablehnen/Abbrechen | Nein; Nee; Nicht machen; Abbrechen | No; Nope; No thanks; Cancel | Keine ausstehende Aktion ausführen; Abbruch löscht den Dialog |
| Kontaktwahl | Ruf Anna an → den ersten → Y-A | Call Anna → the first one → yeah | Worttreffer vor Präfix/kleinem Tippfehler; gleiche Nummerierung in Sprache/Chat/Aktion; gleiche Namen brauchen Nummer |
| Fehlversuch | Auswahlfrage → unklare Antwort → den zweiten | Selection → unclear reply → number two | Kandidaten bleiben erhalten, maximal fünf Minuten; neue explizite Aufgabe beendet alten Bestätigungszustand |
| Ruhiger Chat | Freie Eingabe über Mikrofon oder Text | Microphone or text input | Keine Beispielknöpfe und keine wiederholte Wetter-/Timer-Werbung im Fallback |
| Rechner | Berechne zwei plus drei mal vier; (2+3)*4; Wurzel aus neun; 20 Prozent von 80 | Calculate two plus three times four; square root of nine; 20 percent of 80 | Explizite Operatoren, Dezimalkomma, Potenzen, Prozent-von; ungültige Rechnung wird nicht als Addition geraten; Rundung benannt |
| Suche | Suche nach Pixel 9; suche mit Brave nach Kotlin; suche nach Android mit Startpage | Search for Pixel 9; search with Brave for Kotlin | Browserübergabe, keine erfundenen/vorgelesenen Suchtreffer. Google/Bing/Brave/Startpage/DuckDuckGo/Ecosia/Qwant |
| Suchanbieter | Einstellungen → Fähigkeiten → Suche | Settings → Capabilities → Search | Standardanbieter wählen; explizit genannter Anbieter gilt für die einzelne Anfrage |
| Webseiten | Öffne example.org; öffne https://example.org/path | Open example.org | Nur gültige HTTP/HTTPS-Adressen; Übergabe an Browser, kein heimlicher Webabruf |
| Akkustand | Wie viel Akku habe ich? Wie viel Prozent Akku hat mein Handy noch? | What is my battery level? | Echter OS-Wert und gemeldeter Ladezustand; keine erfundene Restlaufzeit |
| Musik anfordern | Spiele Musik; spiele Bohemian Rhapsody | Play music; play Bohemian Rhapsody | Android-Musiksuche an kompatible App; keine behauptete Wiedergabebestätigung |
| Medien | Pause; pausiere die Musik; weiter; nächstes Lied; voriges Lied; welches Lied läuft? Wie heißt das aktuelle Lied? | Pause music; resume music; next song; previous song; what is playing? | Echte aktive MediaSession, expliziter Benachrichtigungszugriff; Controller muss Aktion anbieten; Steuerung wird als gesendet benannt |
| Benachrichtigungen | Lies meine WhatsApp-Benachrichtigungen; lies Benachrichtigungen von WhatsApp | Read my WhatsApp notifications | Filter auf tatsächlich aktive Meldungen, keine Gruppenzusammenfassungen doppelt; Nachrichtentexte werden nicht mehr geloggt |
| Kalender lesen | Habe ich morgen Termine? Habe ich morgen Zeit? Termine am Donnerstag | Do I have appointments tomorrow? | Reale sichtbare Kalender/Instanzen nach Leserecht; leer heißt keine gemeldeten Termine, keine garantierte freie Zeit |
| Kalender anlegen | Erstelle einen Termin am Donnerstag um 18:30 für 90 Minuten mit dem Namen Training | Create an appointment on Thursday at 18:30 for 90 minutes named Training | Fehlen Datum/Zeit/Titel, Rückfrage; Standarddauer eine Stunde im Entwurf sichtbar; mehrere Kalender → Auswahl; erst nach Bestätigung Schreibrecht und Insert, danach Rücklesen |
| Wecker | Stelle einen Wecker um 13 Uhr; wann ist der nächste Wecker? Wann werde ich morgen geweckt? | Set an alarm at 13:00; when is my next alarm? | Übergabe ausdrücklich an Google Clock; bestätigt nur bei gleichem nächsten Alarm und Google-Clock-Herkunft. Datum nur für die nächste tatsächliche Vorkommnis |
| Weckerliste | Welche Wecker habe ich gestellt? Welche Wecker laufen? | Which alarms are set? Show all alarms | Öffnet Google-Clock-Liste; Android stellt Iris keine vollständige Liste bereit |
| Timer benennen | Timer für zehn Minuten namens Nudeln; welche Timer laufen? Stoppe Timer namens Nudeln | Timer for ten minutes named Pasta; which timers are running? | Bestehender Dicio-Timer, Name wird durch den Router weitergegeben. **Noch prozessgebunden**, keine Zuverlässigkeitszusage nach Prozessende/Neustart |
| Wetter vorlesen | Wie wird das Wetter morgen in Paris? | What will the weather be tomorrow in Paris? | Weiterhin reale Breezy-Daten. Temperaturen jetzt „vier bis zehn Grad Celsius“ statt Symbolkette |

## Neu: Sprachhülle, Musik und eigene Aktionen

| Bereich | Beispiele | Tatsächliches Verhalten |
|---|---|---|
| Freundliche Formulierungen | Hallo Iris, kannst du bitte Spotify öffnen?; Could you please open Spotify? | Höflichkeits-/Fragehülle entfernen, dann denselben Skill auswerten. Nutzdaten und Anzeige bleiben erhalten |
| Begrenzte ASR-Korrektur | Wettr morgen in Köln; Weckre morgen um 13 Uhr; Kalender / calender | Nur eindeutige kleine Wortfehler im geschlossenen Befehlsvokabular, keine allgemeine Bedeutungsrekonstruktion. Namen, Suchtexte, Titel und Ortsdaten bleiben geschützt |
| Verneinte Aktionen | Rufe Anna nicht an; Do not call Anna | Keine positive Aktion aus der verneinten Bitte machen; kein unscharfes Ja/Nein-Raten |
| Musik erkennen | Welches Lied ist das?; Wie heißt dieses Lied?; Kannst du das Lied hier erkennen?; What song is this? | Sichtbare 8-Sekunden-Aufnahme, Fingerabdruck lokal, optional Shazam-kompatibler Online-Abgleich erst nach Zustimmung. Abbruch/Verlassen beendet die Sitzung |
| Ergebnis im Chat | Titel, Interpret, Cover, Musik-App-Knöpfe | Nur echte Anbieterdaten. YouTube Music/Spotify/YouTube/Deezer/Amazon Music/Apple Music als **Suchlinks**. Installierte Logos, sonst neutraler Platzhalter. Keine erfundene Wiedergabebestätigung |
| Eigene Sprachaktionen | Manga weiterlesen; Meine Mangas weiterlesen; Führe die Aktion Manga weiterlesen aus | Unter Einstellungen → Eigene Aktionen selbst auf App, Webseite oder öffentlichen App-Kurzbefehl abbilden. Tippfehler-Treffer verlangen immer Bestätigung; exakte Treffer nach eigener Einstellung |
| Android-Schalter | Schalte WLAN aus; mobile Daten aus; Flugmodus an; open Bluetooth settings | Öffnet passendes Android-Panel. **Iris selbst darf diese geschützten Schalter nicht setzen.** Kein Root/Shizuku/Accessibility-Missbrauch |
| Echte Systemzustände | Ist WLAN an?; Ist Flugmodus an?; Is battery saver on? | Tatsächlichen OS-Zustand lesen, wenn die API ihn freigibt |

ComiQ-/Manga-„Weiterlesen“ wird nicht erfunden: Es funktioniert als selbst eingerichtete Aktion,
wenn die betreffende App einen öffentlichen statischen Kurzbefehl, alten CREATE_SHORTCUT-Ersteller
oder veröffentlichten Deep Link anbietet. Private/dynamische Launcher-Shortcuts brauchen oft die
Standard-Launcher-Rolle; Iris fordert diese Rolle nicht. Keine fremden privaten Datenbanken lesen.
Mehrstufige Automationen, Download von ausführbaren Erweiterungen und allgemeines Verstehen beliebiger
Sätze sind keine fertigen Funktionen. Technischer Vertrag: [MUSIC_RECOGNITION.md](MUSIC_RECOGNITION.md).

## Bestehende Dicio-Funktionen

App öffnen, Taschenlampe an/aus, Uhrzeit, Timerabfrage/-abbruch, Navigation, Liedtexte,
Übersetzungen, Witze und Benachrichtigungen bleiben erhalten. Eigene Rechte/Netzanforderungen je
Skill gelten weiter. „Eingebaut“ bedeutet keine vollständige Geräteabnahme sämtlicher Satzvarianten.

## Noch nicht als fertige Funktion enthalten

- Erfolgreiche Musikerkennung auf dem Pixel ist noch nicht abgenommen. Der neue Nutzerauftrag hat die
  vorherige Zurückstellung aufgehoben; der GPL-Fingerprint-Kern ist jetzt eingebettet. Kein Audile-Fork
  oder Wechsel zu einer separaten Erkennungs-App. Netzwerk-/Gerätefehler werden ehrlich angezeigt.
- Tasks.org-Datenadapter. Konkreter neuer Upstream-Vertrag gefunden: `content://org.tasks.api/v0/tasks`,
  eigene READ_TASKS/WRITE_TASKS-Rechte. Installierte Version, Datumssemantik, Listen und Bestätigungs-
  Abläufe müssen vor einer Fertigmeldung mit der installierten Version getestet werden.
- Persönliche AI-Usage-Kontingente und Reset-Prognosen: die gelesene App veröffentlicht im geprüften
  Manifest keinen solchen Datenprovider. Keine privaten Tokens/App-Dateien übernehmen. Quelle/Account/
  Datenstand und persönliche Werte versus öffentliche Schätzungen müssen getrennt bleiben.
- Kiyori- und Untis-Abfragen: keine Änderungen an deren Apps/Repositories. Öffentliche Anime-Daten,
  private Listen und Schul-/Firmenkonto brauchen jeweils einen echten freigegebenen Datenvertrag.
- Benachrichtigungsantworten/WhatsApp-RemoteInput, tiefe Chatfolgefragen, Kalenderänderungen/-löschung,
  langlebige Timer, vollständiger Fuzzy-Matcher, GitHub-Erweiterungsupdates und freies Weltwissen.

Tests/aktuelle APK: [IMPLEMENTATION_STATUS.md](../IMPLEMENTATION_STATUS.md),
[TESTANLEITUNG.md](../TESTANLEITUNG.md). Beispiele außerhalb dieser Tabelle sind im Ausbauplan als Ziele markiert.
