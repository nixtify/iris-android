# Dialog- und Fähigkeitsausbau (02.11.2026)

Branch `codex/iris-dialogue-expansion`, von `codex/iris-essential-setup`; main unberührt.
Ausbauplan: `docs/roadmap/IRIS_EXPANSION.md`; echte Befehle/Abgrenzung: `docs/CAPABILITIES.md`.

## Umgesetzt

- Kontextgebundene volle Ja-/Nein-Antworten einschließlich Y-A, Yeah/ya/yep; mehrdeutige Zustimmung
  autorisiert keine Aktion. DE/EN-Zahlen-/Ordinalauswahl für Kontakte, konservative Namensrangfolge,
  identische Nummerierung in Sprache/UI/Aktion. Gleiche Namen mit mehreren Nummern brauchen Auswahl.
- Unklare Antworten behalten Slot-/Kandidatenkontext. Abbruch löscht ihn; lazy Ablauf nach fünf Minuten,
  kein Worker/Timeoutdienst. Neue klare Aufgaben beenden alte Zustimmung. Anruf-/Kalenderbestätigung
  gegen doppelte Ausführung derselben Entscheidung geschützt. Echte Kontakt-Auswahlkette mit negativem
  Abschluss im JVM-Test geprüft; tatsächlicher Android-Anruf nicht ausgeführt.
- Home ohne Beispielknöpfe; Fallback ohne Wetter-/Timer-Beispielblock. Wettertemperaturen als
  sprechbare Werte/Einheiten (z. B. „sechs bis elf Grad Celsius“).
- Rechner: explizite/beschränkte Grammatik für Operatoren, Klammern, Wurzel/Potenzen, Prozent-von,
  negative Zahlen/Dezimalkomma. Kein unbekannter Operator wird still als Addition behandelt;
  ungültige/infinite Werte abgelehnt, Rundung benannt.
- Sieben Suchanbieter (Standard in Skill-Einstellungen, explizite Einzelwahl), HTTP/S-Webseiten,
  echte Akku-/Ladeinformationen, Android-Musiksuche und aktive MediaSession-Steuerung/Metadaten.
  Benachrichtigungszugriff ist für Medien erforderlich. Übergabe ist kein bestätigter Playbackwechsel
  und kein Suchtreffer. App-gefilterte aktive Benachrichtigungen; keine privaten Extratexte mehr loggen.
- Kalender: Android-Provider lesen, sichtbare/lesbare Kalender unterscheiden, Datum/Zeit/Titel rückfragen,
  Kalenderwahl, vollständiger Entwurf, explizite Zustimmung vor WRITE_CALENDAR/Insert; zurückgelesene
  Werte vor Erfolg. Leere/verweigerte Provider sind nicht gleich freie Zeit. Null-Cursor/Fehler melden.
  Standarddauer eine Stunde; Titelwörter beeinflussen die Datums-/Absichtserkennung nicht.
- Google Clock als Ziel neuer Wecker, Liste öffnen, nächster Systemwecker/Datumsgrenze; kein stiller
  Wechsel zu nativen Iris-Weckern. Vorhandene native Wecker bleiben löschbar erhalten. Keine wöchentlichen
  Wecker als Ersatz für nicht darstellbare einmalige Daten. Passende nächste Uhrzeit allein belegt keine
  vollständige Weckerliste und keinen zusätzlich angelegten zweiten Wecker.
- Benannte Timer und Listenfragen an bestehenden Dicio-Timer weitergegeben. **Timer bleiben
  prozessgebunden**; eine belastbare Sperr-/Prozess-/Neustartlösung ist nicht implementiert.

## Tatsächliche lokale Prüfung

- Abschlusslauf `:app:testDebugUnitTest :app:compileDebugAndroidTestKotlin --no-daemon`: erfolgreich
  in **2m03s**, 149 Tasks (13 ausgeführt, 136 aktuell).
- **627 Unit-Tests, 0 Fehler, 0 übersprungen.** Enthält bestehende 400 DE/EN-Golden-Befehle plus
  Ja-/Nein-/Auswahl-/Kontaktkette, Sprachpaar-, Rechner-, Kalenderentwurf-, Datums-/DST-/Clock- und
  Regressionstests. Sprachmatrix `--check` erfolgreich.
- Native **Host-ICU76: 39 reale Muster, fünf Unicode-Fälle**, negative Kontrolle abgelehnt.
- AndroidTest-Kotlin für sauberes Home, gemeinsamen Settings-Host, TTS-Setup und Android-RegEx
  einschließlich neuer Dialog-/Adapterfälle kompiliert, nicht auf einem Gerät ausgeführt.
- Kein Gerät angeschlossen. Keine tatsächlichen Mikrofon-/TTS-/Anruf-/MediaSession-/Kalenderprovider-
  Schreib-/Breezy-/Clock-/Sperr-/Neustart-/Pixel-Latenz-Tests. Keine NPU-/Akku-/Nullverbrauchsbehauptung.
- Anschließend tatsächlich gebaut/veröffentlicht: CI41540342450, Release iris-test-3-74cfd813,
  216911423Bytes, SHA7328acd364a60d05375452c6f53efae81c0d0dadcf509cfd964a8752095e1282.
  Alle öffentlichen Assets/Hash geprüft. Dieser627er-Build ist Vorgänger, nicht die neue Musik-/Shortcut-APK.

## Recherche und ausstehende Schnittstellen

- AI Usage/Kiyori ausschließlich gelesen, **keinen Code dort geändert**. Geprüftes AI-Usage-Manifest
  exportiert keine Nutzungsdaten-API. Kiyori bietet App-/AniList-Links, keine geprüfte persönliche
  Chat-Datenschnittstelle. Tokens/private App-Dateien werden nicht übernommen.
- Tasks.org: aktuelle v0-ContentProvider-API konkret gefunden; installierte Version/Rechte/Datumsvertrag
  vor Umsetzung testen. Kein fingierter Tasks-Dialog in dieser APK.
- Untis: Kontotyp/Server und eine freigegebene Quelle fehlen. Schul-/Firmen-/Bekanntenkonten getrennt.
- Audile GPL-3.0, RecognitionControlService nicht exportiert, geprüfte Links nur Activity-Navigation.
  Nutzer hat Einbettung/Erkennung ausdrücklich **zurückgestellt: nur planen**. Kein Audile-Code,
  kein Start einer Erkennungs-App, kein Audio-Upload. Keine Änderungen am Audile-Repository.
- Vollständiger Zielkatalog, Extension-/Antwortpaket-Architektur und Abnahmen im Ausbauplan.
