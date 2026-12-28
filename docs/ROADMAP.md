# Iris Roadmap: ein persönlicher KI-Assistent auf dem Handy

Entscheidungen dazu: [`iris-core/docs/adr/0008-agent-workspace-memory-mcp.md`](https://github.com/nixtify/iris-core/blob/main/docs/adr/0008-agent-workspace-memory-mcp.md).
Stand des Plans: 21.12.2026 (dritte Fassung). Mobile zuerst, Desktop später.

## Leitbild

Iris ist ein persönliches System, kein Befehlsempfänger. Sie kennt mich, erinnert sich an frühere Gespräche, verwaltet
meine digitalen Dinge auf dem Handy und spricht dabei wie eine Person mit eigenem Charakter. Vorbild im Ton ist ein
Assistent wie Jarvis: ruhig, kompetent, trocken. Andere Charaktere, auch eine Anime-Variante, sind später
austauschbare Pakete auf demselben Unterbau.

Was sie von einem Sprachassistenten alter Art unterscheidet:

- Sie versteht Anfragen mit mehreren Teilen und kombiniert dafür mehrere Werkzeuge.
- Sie formuliert jede Antwort selbst aus den Daten. In der KI-Betriebsart gibt es keine festen Standardsätze.
- Sie redet, während sie arbeitet: ein kurzer Satz vorab, Zwischenstände bei echtem Fortschritt, am Ende ein Ergebnis.
  Ich kann dazwischenreden, umlenken oder abbrechen.
- Sie hat ein Gedächtnis, das lokal liegt, das ich einsehen kann und das sie selbst pflegt.

Grenzen dieser Roadmap: Iris handelt auf Anfrage. Sie schlägt innerhalb eines Gesprächs von sich aus etwas vor (etwa
eine Erinnerung), arbeitet aber nicht unbeaufsichtigt im Hintergrund. Avatar, 3D-Modell und Stimme mit Gefühl stehen
unter "Später".

## Abnahmeszenarien

Fünf erfundene Fälle, an denen jede Phase gemessen wird:

1. **Einkauf:** "Ich gehe morgen einkaufen, erinnere mich um 16 Uhr. Ich brauche 15 Brötchen, 6 Eier und 13 Marmeladen.
   Marmelade ist bei Netto im Angebot, trenn die Liste nach Läden." Ergebnis: eine Erinnerung morgen 16:00, die auf die
   Einkaufsliste zeigt; Abschnitte pro Laden, Mengen als Zahlen, Marmelade unter Netto mit Vermerk "im Angebot". Den
   Laden für Brötchen und Eier nimmt Iris aus dem Gedächtnis oder fragt einmal nach.
2. **Schule:** "Was habe ich morgen, und welche Hausaufgaben sind dafür fällig? Schreib mir die offenen als Aufgaben
   auf." Ergebnis: Stundenplan und Hausaufgaben abgefragt, zusammen beantwortet, die offenen Hausaufgaben als Einträge
   in einer Iris-Liste, rückgängig machbar. In Tasks.org landen sie nur, wenn ich es nenne oder es in den
   Einstellungen als Standard gewählt habe (core ADR 0009, Q2).
3. **Musik:** "Mach aus den Liedern in meiner Notiz 'Roadtrip' eine Playlist und spiel sie." Ergebnis: Notiz lesen,
   Lieder in Metrolist suchen, Playlist anlegen, abspielen.
4. **Wetter:** "Brauche ich morgen auf dem Schulweg eine Jacke?" Ergebnis: Stundenplan plus Stundenwetter, eine selbst
   formulierte Antwort.
5. **Arbeiten und reden:** "Räum mal meine Notizen auf." Ergebnis: Iris antwortet sofort in eigenen Worten, sieht sich
   die Notizen an, baut die neue Ordnung in einem Entwurf und meldet pro Abschnitt, was darin fertig ist. Meine Notizen
   bleiben dabei unverändert. Sage ich mittendrin "den Schulordner lässt du in Ruhe", hält sie sich ab dem nächsten
   Schritt daran. Am Ende zeigt die Vorschau den ganzen Umbau als Vorschlag, und erst mein Ja übernimmt ihn. Löscht
   der Umbau etwas, muss das Ja das Löschen nennen ("ja, löschen"), oder ich setze den Haken; "sieht gut aus" reicht
   dann nicht (core ADR 0009, Entscheidung 5). Danach steht eine kurze Zusammenfassung mit Rückgängig. Höchstens ein Zwischensatz pro
   Abschnitt, kein Kommentar zu jedem Werkzeug.

## Stand

Zuletzt geprüft am 21.12.2026 gegen `main` von `nixtify/iris-core` und `nixtify/iris-android`. **Erster Schritt jeder
neuen Session: diese Tabelle gegen `main` prüfen und korrigieren.** Der PR, der ein Arbeitspaket abschließt, trägt es
hier ein.

| Baustein | Stand 21.12. |
|---|---|
| Aktionen als typisierte Tools, `iris-agent` (Provider, Tool-Schleife, Bestätigung), Router mit 5 Modi, FFI `agent_turn` | auf core-`main` (Stapel-PR core #11); die App nutzt ihn |
| Brain-Test deterministisch, 600-Zeilen-Regel | auf `main` (core #4 und #6, android #3) |
| Module (`modules/<id>/`), Wörter in Moduldaten, Tool-Auswahl mit `load_module`, Streaming | auf core-`main` (Stapel-PR core #11) |
| Eingebaute Spracherkennung entfernt (APK 80,2 auf 61,8 MiB) | auf android-`main` (#4) |
| Android an den Agent angeschlossen (A1, Teil 1) | jede Anfrage läuft über `agent_turn`, die Rückfrage vor einer Aktion steht im Vorschau-Panel, Zustimmung gilt pro Anbieter; der alte JSON-Plan ist entfernt. Die Capability-Registry steht (0.3): alle Aktionen des Handys sind Klassen unter `app.iris.capabilities` (0.4) |
| Streaming im Chat (A1) | die Antwort wächst in ihrer Zeile, während das Modell schreibt, im Chat und im Assistentenfenster; vorgelesen wird sie Satz für Satz schon dabei, und was gesprochen wurde, bleibt stehen. Noch offen: wie es auf einem Handy klingt, und ob ein Modell sein Denken als normalen Text schickt (erster echter Lauf) |
| Ereignisstrom und Vorab-Satz (B1, B2, 1.9) | der Core meldet der App jeden Satz und jeden Schritt einzeln. Ein Satz vor der Arbeit bleibt als eigene Blase stehen und wird gleich gesprochen, darunter dreht sich der Kringel mit dem Wort des Schritts aus dem Core, die Antwort kommt zuletzt. Höchstens vier Zwischensätze je Zug. Endet die Antwort mit einer Frage, geht nach einer gesprochenen Bitte das Mikrofon wieder auf. Nicht gemessen: ob das echte Modell das Maß hält (erster echter Lauf) |
| Dazwischenreden und Stopp (B3, 1.10) | was du schreibst oder sagst, während Iris arbeitet, gehört noch zu diesem Zug: Aktionen, die noch nicht begonnen haben, laufen dann nicht mehr, und das Modell entscheidet neu. Ist das Feld leer, wird Senden zu Stopp; ein gesagtes "Stopp" wirkt genauso. Eine laufende Aktion wird fertig, eine Abfrage endet sofort, danach beginnt nichts mehr. Iris sagt, was erledigt ist; fehlt ihr Text, zeigt die App es als kurze Liste. Das Mikrofon hält nur das Vorlesen an. Nicht gemessen: wie das echte Modell mit Einwürfen umgeht (erster echter Lauf) |
| Gespräch ohne Hände (K1) | ein Knopf neben dem leeren Textfeld, danach hört Iris nach jeder Antwort wieder zu, bis man beendet, sich verabschiedet, 10 Minuten schweigt oder die App verlässt. Das Mikrofon schaltet stumm, "Jetzt senden" schickt die erkannten Wörter auch dann, wenn der Erkenner nicht mehr antwortet. Mit einem nachgestellten Erkenner getestet, auf keinem Gerät geprüft. Reinreden per Stimme kommt mit K3 |
| Modi in den Einstellungen (Paket 0.7) | vier Modi zur Auswahl, Standard "Nur KI"; wer den alten Regler je bewegt hat, behält seine Wahl. Ohne Verbindung steht ein Hinweis über der Antwort des Handys, ein Fehler führt zur Einstellung. Standardmodell bei Venice ist `qwen-4-35b-a3b`, solange der Katalog es führt. Noch offen: ob "Und übermorgen?" nach einer Antwort des Handys mit einem echten Modell zuverlässig klappt; bis dahin bleibt es in "Ausgewogen" beim Handy |
| Mehrere Tool-Aufrufe pro Runde (A2) | im Core (#20), lesende Aktionen laufen gleichzeitig, und in der App; ob ein echtes Modell seine Aufrufe bündelt, zeigt erst ein Lauf mit Schlüssel |
| Modelle, die nur reden (Lumo, Ende-zu-Ende-verschlüsselte, solche ohne Tools) | das Handy antwortet, Gespräch und Wissensfragen gehen nach den Schaltern in den Einstellungen an das Modell; handeln können sie nicht |
| Design-Spec (J0) | `docs/DESIGN.md` mit Skizzen (22.12.); acht Punkte darin gelten vorläufig, bis sie einzeln bestätigt sind |
| Messenger-Layout (J1) | Blasen, Karten und der Kringel stehen in Gruppen je Seite, gleich im Chat und im Assistentenfenster; auf breiten Fenstern höchstens 560 dp. TalkBack nennt Sprecher und Uhrzeit. Farbe der eigenen Blasen und Kartenbreite gelten vorläufig (`docs/DESIGN.md`, Abschnitt 13). Auf einem Gerät und mit TalkBack selbst noch nicht geprüft |
| Einklappender Kopf (J2) | der Tag steht oben im Chat, klappt beim Scrollen, per Tipp und für neue Zeilen zur Leiste ein und am oberen Ende wieder auf; Bewegung in drei Stufen. Auf einem Gerät noch nicht geprüft |
| Leerer Start und ältere Nachrichten (J6b1) | gebaut und mit erfundenem Verlauf getestet, aber noch nicht zu sehen: Der Chat startet nach 30 Minuten außer Sicht leer mit dem offenen Tag, Ziehen am oberen Ende holt das vorige Gespräch mit Trenner, ein Knopf und eine TalkBack-Aktion tun dasselbe, eine offene Frage wartet als Streifen. Eingeschaltet wird es, wenn `ChatHistory` mit J6a2 am Core hängt (`HistoryBindings`); bis dahin leert sich nichts. Auf einem Gerät und mit TalkBack noch nicht geprüft |
| Themenliste (J6b2) | gebaut und mit erfundenen Themen getestet, aber noch nicht zu sehen: Liste mit Suche, Umbenennen, Anpinnen, Verschieben und Löschen mit Rückfrage, ein Thema lesen, "Hier weitermachen" und im Chat "Weiter bei: …" mit "Rückgängig". Eingeschaltet wird es, wenn `Topics` mit J6a3 am Core hängt (`HistoryBindings`); bis dahin führt nichts dorthin. Offen für J6a3: was mit dem laufenden Gespräch geschieht, wenn sein Thema gelöscht wird, und die Frage beim Anbieterwechsel. Auf einem Gerät und mit TalkBack noch nicht geprüft |
| Kompaktere Menüs (J3) | der Kopf ist halb so hoch und klappt beim Scrollen ein, die Tabs bleiben stehen, jede Seite behält ihre Stelle. Der Schnell-Timer ist eine Zeile Chips: ein Tipp startet, Rückgängig stoppt genau diesen. Auf einem Gerät noch nicht geprüft |
| Briefing "Heute" (J4) | erster Teil (J4a): Der Kopf zeigt, was als Nächstes kommt, aus Stundenplan, Kalender, Aufgaben, Erinnerungen, Timern und Wecker, abends schon den Morgen. Die Daten sind dieselben wie in Iris' Antworten, und was nicht gelesen werden konnte, steht da. Offen: der ganze Tag in der Vorschau und Hausaufgaben (J4b). Auf einem Gerät und mit einem echten Schulserver noch nicht geprüft |
| Timer-Abfolgen (2.11) | mehrere Timer nacheinander sind einer: per Satz mit Modell oder im Editor angelegt, mit Runden und Schritten, die auf "Weiter" warten. Sie schalten selbst weiter, auch bei gesperrtem Handy; Karte, Timer-Seite und Benachrichtigung zeigen Schritt und Runde. Gemessen im Emulator, höchstens 0,3 Sekunden zu spät. Auf einem Handy noch nicht geprüft: 8 Runden 20/10 Sekunden, gesperrt und ohne Ladekabel |
| Timer und Erinnerungen (1.15) | klingeln ab Android 13 ohne Nachfrage auf die Minute und werden nach Neustart, Update, Uhr- und Zonenwechsel neu geplant. Ausnahme: Ist der Akku für Iris eingeschränkt, kommen sie vielleicht zu spät, ab Android 13 nach einem Neustart erst, wenn Iris geöffnet wird. Iris meldet nur als gestellt, was sie zeigen darf, sonst steht eine Karte mit dem Weg zur Einstellung unter der Antwort. Ist der Kanal nur stumm, wird gestellt, und die Karte sagt es einmal (1.23). Auf einem echten Gerät noch nicht geprüft |
| Nur das Bestätigte (1.17c) | Anrufen, Vergessen, Anime-Fortschritt und -Status und Favoriten mit "vorher fragen" handeln nur bei genau einem Ziel mit genau dem bestätigten Namen, das Ergebnis nennt es. Iris sieht vor der Frage nach, was gemeint ist, und fragt gleich mit dem richtigen Namen; bei mehreren ähnlichen bietet sie die Auswahl an. Gleichnamige Nummern mit gleicher Bezeichnung unterscheiden die letzten vier, sonst neun Ziffern. Mit echtem Modell und Gerät noch nicht geprüft |
| Anrufen ohne Modell (1.32) | Iris ruft nur dann ohne Frage an, wenn der einzige Treffer genau so heißt, wie gesagt wurde. Klingt der Name nur ähnlich, fragt sie. Bei mehreren Nummern zählen Name und Bezeichnung zusammen und in ganzen Wörtern, und gewählt wird nur, wenn genau eine übrig bleibt. "Nein" bricht eine Auswahl ab. Auf einem Gerät noch nicht geprüft |
| Klingeln nach einem Neustart (1.19) | Timer und Erinnerungen klingeln auch vor dem ersten Entsperren, dann ohne Titel; danach wird der Titel lautlos nachgetragen und nichts klingelt doppelt. Mehr als eine Minute Verspätetes nennt seine eigentliche Zeit. Für den eingeschränkten Akku gilt dieselbe Ausnahme wie bei 1.15. Auf einem echten Gerät noch nicht geprüft |
| Offene Bestätigung (0.5a) | eine Frage bleibt offen, während man weiterredet, bis man zustimmt, ablehnt, etwas ändert, etwas Neues an ihre Stelle tritt oder die Zeit abläuft. Der Core hält sie, das Modell ordnet den Satz ein, die App wertet ihn nicht selbst aus. Die Stimme allein genügt immer. Löschen, Senden und Bezahlen brauchen ein Ja, das die Aktion nennt. Ohne Modell lehnt ein einfaches Nein ab, ein Ja tut nichts und sagt das. Ein Nein mit der Aktion darin („Nein, lösch … nicht“) ändert ohne Modell nichts, die Frage kann dabei offen bleiben. Schließt die Antwort auf eine Rückfrage der App etwas aus („nicht die erste“), fragt sie noch einmal. Nur eine Frage, die gezeigt oder vorgelesen wurde, nimmt ein Ja an: Endet die Zeile vorher, ist die Frage zu. Mit echtem Modell und Gerät noch nicht geprüft |
| Vorschau-Panel, Grundform (J7, 0.5b) | was Iris tun will, steht zwischen Chat und Eingabeleiste: die geprüften Argumente, ✓ und ✕, im Chat und im Assistentenfenster. Haken und ✕ zählen sofort, auch während Iris noch antwortet. Mit Tastatur ein Streifen, größer und kleiner per Ziehen. Wer spricht, hört die Frage und braucht keinen Tipp. Diff und zwei Vorschauen zugleich kommen mit 2.2. TalkBack und ein echtes Gerät sind noch nicht geprüft |
| Namen und Orte ersetzen (I1, Pakete 2.8 und 2.9a) | Schalter unter Einstellungen, KI-Assistent, ab Werk aus. An: Das Modell liest `[Kontakt 1]`, `[Ort 1]` und `[Nummer 1]` statt der Namen aus den Kontakten (nur mit Berechtigung), der Wetter-Orte und der Nummern; der Core setzt sie ein und wieder zurück. Ein kleines Extra, keine Anonymisierung: Termine, Aufgaben, Listen, Erinnerungen und Schule gehen im Klartext, die Recherche bekommt den echten Namen. „Einträge aufräumen“ ruht so lange, weil es das Modell ohne den Core fragt. Modelle, die nur reden, bekommen immer Klartext. Mit echtem Modell noch nicht geprüft |
| Wecker ausschalten (1.17d) | die Frage nennt Tag und Uhrzeit, und das Ja gilt nur für diesen Wecker: Ist er inzwischen aus, bleibt der nächste an. Gestellt wird in Googles Uhr, sonst in der Uhr-App, die Android dafür kennt; einen Wecker einer anderen App schaltet Iris nicht aus. Ob gerade etwas klingelt, erkennt sie am laufenden Alarmton, einen nur vibrierenden Wecker nicht. Auf einem echten Gerät noch nicht geprüft |
| Genaue Schul- und Kalenderdaten (1.3) | eine Vertretung nennt die Stunde darunter, freie Tage stehen als leer im Stundenplan, nicht lesbare Klausuren und ein zu voller Kalender werden genannt, fällt die nächste Stunde aus, steht die danach dabei. Ein Test vergleicht die Felder mit der Tabelle im Core. Offen: ob eine echte Schule bei den Hausaufgaben nur Kürzel liefert |
| Willkommen und Einrichtung (J5) | fünf Seiten, die Online-KI zuerst: Schlüssel, Ja, Prüfung des Schlüssels ohne Modellaufruf, Modell, Modus. "Ohne Online-KI" ist gleichwertig. Einrichtung merkt sich ihre Seite und lässt sich in den Einstellungen wieder öffnen. Kalender, Kontakte und Direktanruf fragt sie noch selbst, weil im Chat keine Karte dafür kommt. Der Chat beginnt leer, ohne festen Begrüßungssatz. Offen: die Datenschutz-Stufe |
| Notizen | liegen im Core (2.1), mit Titel und Text ohne die alte Grenze von 200 Zeichen. Alte Notizen ziehen beim ersten Öffnen um; bis das ganz gelungen ist, sind sie nur lesbar, und verloren geht keine (2.1e). Die Notiz-Tools des Modells, der Offline-Weg und die Seite arbeiten auf denselben Notizen, ein "Rückgängig" nimmt auch sie zurück, und das lässt sich wieder umkehren. Zurück mit ungespeichertem Text fragt nach, ebenso Speichern, wenn Iris dieselbe Stelle inzwischen geändert hat. Die Seite zeigt sie in Ordnern, mit Schlagworten, Anpinnen, vier Sortierungen und einer Suche in allen Ordnern (2.3a); alles, was man dort tut, lässt sich zurücknehmen. Alte Notizen liegen danach zusammen in einem Ordner. Der Editor mit Markdown fehlt noch (2.3b). Auf einem Gerät noch nicht geprüft |
| Listen | liegen im Core (2.4), mit Abschnitten, Mengen, Vermerken, Unterpunkten, Datum, Priorität und Schlagworten. Alte Listen ziehen beim ersten Öffnen um wie die Notizen, mit Haken, Zeit und Reihenfolge (2.4c); bis das gelungen ist, sind sie nur lesbar. Das Modell, der Offline-Weg und die Seite arbeiten auf denselben Listen, und „Rückgängig“ nimmt auch sie zurück. Die Seite und die Karte im Chat zeigen Menge, Vermerk und Abschnitt als Text; Datum, Priorität, Schlagworte und das Bearbeiten davon kommen mit der neuen Seite (2.5). „Ordnen“ ohne Modell-Werkzeuge gibt es nur noch für Erinnerungen, eigene Regeln für Listen gehen mit jeder Anfrage ans Modell. Mit echtem Modell und auf einem Gerät noch nicht geprüft |
| Gedächtnis | einzelne Fakten bis 200 Zeichen, bis 8 KiB im Prompt |
| Rückgängig nach dem Löschen (1.24) | auf den Seiten Gedächtnis und Favoriten holt "Rückgängig" den Eintrag an seine alte Stelle zurück, auch nach "Alles vergessen". Was inzwischen dazukam, bleibt; ist der Name inzwischen anders vergeben, sagt die Seite das. Auf einem Gerät noch nicht geprüft |
| Rückgängig im Gespräch (2.1d1) | nimmt alles zurück, was die letzte Bitte geändert hat, mit und ohne Modell, auch was nach einem Ja geschah. Was keinen Rückweg hat, wird genannt, und nichts Älteres geht an seiner Stelle. Hat der Nutzer einen Eintrag seitdem geändert, bleibt alles, wie es ist. Auch was die App ohne Modell selbst ausführt (Anruf, Karte, Musik), zählt als letzte Bitte. Das gilt auch für Notizen (2.1e) und Listen (2.4c) im Speicher des Cores. Auf einem Gerät noch nicht geprüft |
| Wiederholungen ohne Modell (1.25) | "jeden Tag außer Sonntag" lässt den Sonntag aus, "jeden Montag" und "montags" wiederholen sich. Ein Rhythmus, den Iris nicht stellen kann, stellt nichts und wird genannt |
| Fremder Text und das Gedächtnis (1.18) | "Merk dir …" läuft ohne Rückfrage. Hat Iris in diesem Gespräch schon etwas nachgesehen oder hat das Handy geantwortet, fragt sie vor dem Merken, auch noch Züge später (Core #43, #48, #51, App 1.18b). Fällt das Modell nach einem Nachsehen aus, übernimmt das Handy; nur nach einer Änderung nicht. Was Iris sich merken soll, ersetzt, kürzt und verdrängt nichts mehr: Zu langes (über 140 Zeichen) und ein volles Gedächtnis (40 Einträge) meldet sie, ebenso die Gedächtnis-Seite (1.18c). Ob ein echtes Modell einem Satz aus einer Nachricht folgt, ist nicht gemessen |
| Persönlichkeit (1.13) | Charakter-Pakete im Core (Iris und Tilvar), jedes mit eigenen Reglern in benannten Stufen. Einstellungen › Persönlichkeit baut sich aus dem Paket: Charakter, Regler (darunter der Eigenwille), Anrede, Text ansehen, Zurücksetzen. Dazu eigene Charaktere als eine Textdatei oder aus der Zwischenablage (1.21): Die Vorschau zeigt vorher jedes Wort in jeder Sprache, beim Ersetzen mit dem alten Text daneben; Fehler stehen als Liste da, mit Regler und Stufe. Ein importierter Charakter ändert nur Worte. Rechte, Bestätigungen und Werkzeuge bleiben, und solange er spricht, fragt Iris immer nach, bevor sie sich etwas merkt. Die Wahl geht mit jeder Frage an das Modell und wirkt ab der nächsten Nachricht. Modelle, die nur reden, lesen den Charakter nicht; die Seite sagt das. Offline spricht weiter `PersonaPack.kt` mit festen Sätzen. Es fehlen Export und Haltung (C4). Wie deutlich ein echtes Modell die Stufen trifft und die Seite auf einem Gerät sind noch nicht geprüft |
| Ein Modell mit Denkstufe (A6, 1.6) | ein Modell-Platz, keine Tiers mehr. "Denken" ist ab Werk aus; zur Wahl stehen Automatisch, Aus und, was der Katalog für das Modell nennt: An oder seine Stufen. Der bisherige Wert zieht einmal um. Eine Stufe, die ein neues Modell nicht hat, wird sofort Aus, und die Seite sagt es. Die Recherche behält ihre eigene Einstellung. Nicht gemessen: ob "Automatisch" besser antwortet als "Aus", und ob `qwen-4-35b-a3b` ohne Angabe wirklich denkt; der Eval kann beides vergleichen (`--level off,auto`), gelaufen ist er nicht |
| Recherche | Tool `research.ask`, führt die App aus (bisher Lumo) |
| Tasks.org | nur lesen über die alte Schnittstelle, anlegen über Teilen-Intent |
| Musik | Mediensteuerung des Systems |
| Anime (Kiyori) | eigener Provider-Vertrag `TrackerContract` |

## Grundsatzentscheidungen

1. **Alles läuft direkt in der App.** Rust-Core im App-Prozess, Werkzeuge sind native Android-Fähigkeiten. Keine
   Linux- oder Android-VM, kein Claude Code oder OpenCode auf dem Handy. Nur das Sprachmodell kommt per API.
2. **Zustand liegt lokal.** Notizen, Listen, Gedächtnis, Verlauf und Persönlichkeit liegen in der App. Zum Modell geht
   pro Anfrage nur der Ausschnitt, den es braucht.
3. **Standardmodus ist "Nur KI".** Das Brain antwortet nur ohne Verbindung, mit Hinweis. Die anderen Modi bleiben
   wählbar, werden aber nicht ausgebaut.
4. **Ein Modell für den Assistenten.** Genau ein Modell führt das Gespräch und die Werkzeuge: Qwen 4 35B A3B über
   Venice, ohne Ende-zu-Ende-Verschlüsselung. Keine Tiers, kein zweites Modell fürs Plaudern. Statt des Modells
   wechselt nur die Denkstufe. Einzige Ausnahme ist die Recherche: Sie ist ein Werkzeug mit eigenem, wählbarem Modell
   und eigenem Kontext.
5. **Kontext kostet.** Jede Schicht hat ein festes Budget (Charakter, Profil, Gespräch, Werkzeuge, Tool-Ergebnisse),
   und was älter wird, wird verdichtet statt mitgeschleppt.
6. **Neue Fähigkeiten sind zuerst Tools fürs Modell.** Ein Brain-Label nur für das, was offline gehen muss.
7. **Daten rein, Formulierung vom Modell.** Karten in der Oberfläche entstehen aus den Daten, nicht aus dem Text.
8. **Persönlichkeit ändert den Ton, nie die Tat.** Was getan wird, entscheiden Werkzeuge, Prüfung und Bestätigung.
   Iris behauptet nie, etwas getan zu haben, das kein Werkzeug bestätigt hat. Der Kern des Charakters ist fest: Das
   Modell kann ihn nicht umschreiben, und keine Zusammenfassung fasst ihn an.
9. **Ein Modul pro Feature**, 600 Zeilen pro Datei als Grenze.
10. **Fremde Apps über ihre öffentliche Schnittstelle:** MCP-Server der App (Metrolist, Kiyori), sonst öffentlicher
   Provider (Tasks.org), sonst Intents.
11. **Andere Projekte sind Inspiration und Steinbruch, nicht Basis.** Ideen und einzelne Teile unter MIT oder Apache
   werden übernommen (Eintrag in `NOTICE.md`); der Unterbau bleibt der eigene Core.

## Was das Modell können wird

| Bereich | Werkzeuge (Auswahl) | Woher |
|---|---|---|
| Gespräch | Zwischensatz sagen, eine Rückfrage stellen, Bestätigung einholen, Auftrag abbrechen | Core |
| Über mich | Profil und Themen-Dateien lesen und pflegen, alte Gespräche durchsuchen, Tagebuch der letzten Tage | Core, lokal |
| Notizen | Ordnerbaum, lesen, anlegen, Textstellen ändern, verschieben, taggen, suchen, löschen | Core, lokal |
| Listen | Listen mit Abschnitten, viele Einträge auf einmal, Mengen, verschieben, abhaken | Core, lokal |
| Zeit | Erinnerungen mit Verweis und Wiederholung, Timer und Timer-Abfolgen, Wecker, Kalender | Core und Android |
| Aufgaben in Tasks.org (nur auf Wunsch, eigene stehen unter Listen) | anlegen, ändern, erledigen, suchen, Unteraufgaben, Tags | Tasks.org |
| Schule | Stundenplan, Hausaufgaben, Klausuren, Ausfälle, Nachrichten | Android (Untis) |
| Musik | suchen, Playlists lesen und bauen, abspielen, steuern, was läuft | Metrolist per MCP |
| Anime | Listen, Sendeplan, Rückstand, Fortschritt und Status setzen | Kiyori per MCP |
| Gerät | Apps öffnen, Lautstärke, Helligkeit, Licht, Einstellungen, Navigation, Anruf, Benachrichtigungen | Android |
| Welt | Wetter; Rechnen, Übersetzen und Erklären macht das Modell selbst | Android, Modell |
| Recherche | eine Frage ans Recherche-Modell geben, Antwort mit Quellen zurückbekommen und selbst ausformulieren | eigenes Modell, eigener Kontext |
| Erweiterung | jeder weitere MCP-Server, den ich in den Einstellungen eintrage | MCP |

## Arbeitspakete

### A. Agent-Fundament (Core + Android)

- A1. Android-Anschluss fertigstellen: Capability-Registry (eine Klasse pro Fähigkeit unter
  `app.iris.capabilities.<modul>`), `agent_turn`, Bestätigung im Vorschau-Panel (J7, Grundform), Streaming im Chat, Modi-UI mit Standard "Nur KI",
  `Assistant.kt` zerlegen. Voraussetzung für alles Weitere.
- A2. Zusammengesetzte Anfragen: mehrere Tool-Aufrufe pro Runde (parallel, wo unabhängig), eine gemeinsame Antwort.
- A3. Neue Argument-Art für Listen von Objekten in `module.toml`, damit ein Aufruf viele Einträge anlegen kann.
- A4. `SKILL.md` pro Modul, wo es Regeln braucht (Einkauf nach Läden, Notizen ablegen, Aufräumen nur nach Vorschlag).
- A5. **Kontext-Budget:** Ab einer Schwelle wird der ältere Teil des Gesprächs zu einer Zusammenfassung verdichtet,
  die letzten Wechsel bleiben im Wortlaut. Nach einer Pause (Richtwert 30 Minuten) beginnt ein neues Gespräch, das nur
  Profil und letzten Tagebuch-Eintrag mitbekommt; setze ich ein gespeichertes Thema fort (J6), bekommt es dessen
  Zusammenfassung und die letzten Wechsel im Wortlaut, innerhalb desselben Budgets für das Gespräch. Große Tool-Ergebnisse werden gekürzt und sind per ID nachladbar.
  Einstellungen zeigen Token pro Anfrage und Kosten pro Tag.
- A6. **Ein Modell, Denkstufe statt Tiers:** Die vier Tiers entfallen; es gibt einen Modell-Platz. Die Einschätzung
  des Routers (leicht, normal, schwer) wählt nicht mehr ein Modell, sondern die Denkstufe. Einstellung "Denken":
  - Automatisch (Vorschlag): aus bei leichten und normalen Anfragen; die niedrigste Stufe, die der Katalog für das
    Modell nennt, bei schweren (mehrere Teile, Daten kombinieren, Aufräumen planen); an bei der Gedächtnispflege.
  - Aus: immer schnell.
  - Feste Stufe aus dem Katalog.
  Die Stufen kommen aus dem Venice-Katalog, nicht aus dem Code. Solange das Modell denkt, zeigt die App das als
  Zustand an, nicht als Satz. Ob "Automatisch" besser ist als "Aus", entscheidet der Eval (A7): beide Einstellungen
  über die fünf Szenarien, verglichen nach Trefferquote und Sekunden bis zum ersten Satz.
- A7. **Eval-Lauf mit echtem Modell** (`iris-cli eval`): Szenarien mit Ausgangsdaten, Satz und erwartetem Endzustand.
  Läuft von Hand und nennt Trefferquote, Token, Kosten und Sekunden bis zum ersten Satz, je Denkstufe. Die fünf
  Abnahmeszenarien sind die ersten Fälle.

### B. Gesprächsführung: reden und arbeiten (Core + Android)

Ein Zug ist kein Paar aus Frage und Antwort mehr, sondern ein Strom von Ereignissen: `say` (Text an mich, gestreamt),
`step` (ein Werkzeug läuft oder ist fertig), `ask` (Rückfrage), `confirm`, `done`.

- B1. **Vorab-Satz.** Bei Arbeit mit mehr als einem Schritt sagt das Modell zuerst in eigenen Worten, was es vorhat,
  und ruft im selben Zug die ersten Werkzeuge auf. Der Satz erscheint sofort, die Arbeit läuft weiter. Zwei Wege, weil
  Modelle sich hier unterscheiden: Text neben den Tool-Aufrufen, und zusätzlich ein Werkzeug `say`, das einen Satz
  mitten in der Arbeit ausgibt.
- B2. **Zwischenstände mit Maß.** Regel in der Systemanweisung, nach dem Muster der Prompting-Leitfäden für
  Tool-Preambles: ein Zwischensatz nur, wenn ein neuer Abschnitt beginnt oder sich der Plan ändert, und er nennt ein
  konkretes Ergebnis. Kein Satz pro Werkzeug. Einfache Anfragen bekommen direkt die Antwort. Die App fasst Sätze
  zusammen, die schneller als etwa zwei Sekunden aufeinander folgen.
- B3. **Dazwischenreden.** Die Tool-Schleife hat einen Eingang. Schreibe oder sage ich etwas, während Iris arbeitet,
  landet es vor der nächsten Modellrunde im Gespräch: Sie kann antworten, den Plan ändern oder weitermachen. "Stopp"
  bricht nach dem laufenden Schritt ab und sagt, was schon erledigt ist.
- B4. **Aufträge.** Längere Arbeit läuft als Auftrag mit Live-Karte im Chat (Schritte, Fortschritt, Abbrechen) und
  als Android-Vordergrunddienst, damit sie weiterläuft, wenn ich die App verlasse. Am Ende Zusammenfassung,
  Rückgängig und eine Benachrichtigung.
- B5. **Sprach-tauglich von Anfang an.** `say`-Ereignisse sind ganze Sätze, damit eine Sprachausgabe sie einzeln
  sprechen kann, sobald sie da sind.
- Kein zweites Modell, das plaudert, während das erste arbeitet (Grundsatz 4).

### K. Gespräch ohne Hände (Android, Teile im Core)

Mikrofon einmal an, dann dauerhaft reden, ohne Senden und ohne Tippen; stumm schalten und "Jetzt senden" bleiben.
Iris bringt keine eigene Spracherkennung mit: Der Erkenner des Handys bekommt ab K2 das Audio von Iris, und Iris
entscheidet, was er hört und wann ein Satz zu Ende ist.

- K1. **Gesprächsschleife.** Nach jeder Antwort hört Iris wieder zu; Mikrofon stumm, Jetzt senden, Beenden.
- K2. **Eigenes Mikrofon.** Echo- und Rauschunterdrückung, Satzende nach Pegel, leises Gerede daneben zählt nicht;
  eine Probe zeigt, was Handy und Erkenner können.
- K3. **Reinreden** während Iris spricht.
- K4. **Kurze Reaktionen** ("mhm") starten keinen Auftrag; der Core merkt, bis wohin die Antwort gehört wurde.
- K5. **Gesprächston** und Umgang mit Gerede anderer im erkannten Text.
- K6. **Bildschirm aus, Headset**, Vordergrunddienst mit Benachrichtigung, Akkuverbrauch gemessen.
- K7. **Stimmprofil** auf dem Gerät sortiert fremde Stimmen aus. Kein Ausweis: Bestätigungen bleiben.
- K8. Satzende nach Klang, nur wenn K2 nicht reicht.

Nicht sicher trennbar: zwei Leute, die gleichzeitig und ähnlich laut sprechen.

### C. Persönlichkeit (Core-Daten, Android-UI)

- C1. **Charakter-Paket** statt fester Satzvorlagen: ein Ordner mit `persona.md` (wer sie ist, wie sie spricht, was sie
  lässt; steht vorn in der Systemanweisung) und `persona.toml` (Name, Anrede, Eigenwille, später Stimme und Avatar).
  Vorbild sind `SOUL.md` bei Hermes Agent und die Charakter-Konfiguration im Riko-Projekt.
- C2. **Standard-Charakter "Iris":** eine weibliche persönliche Assistentin, kompetent und ernsthaft bei der Sache, im
  Ton freundlich, heiter und natürlich. Sie duzt, hat eine eigene Meinung und ab und zu einen trockenen Witz, aber
  kein Assistenten-Sprech und keinen Butler-Ton. Bei Fehlern, Zeitdruck und riskanten Aktionen geht Klarheit vor. Dazu
  ein zweites Paket als Beweis, dass der Wechsel ohne Codeänderung geht.
- C3. **Eigenwille in drei Stufen** (Einstellung): 0 sachlich; 1 widerspricht, neckt und sagt ihre Meinung, erledigt
  es aber (Standard); 2 darf Spielereien ablehnen, für die es kein Werkzeug gibt (Witz, Geschichte, Rollenspiel), und macht
  sie beim zweiten Fragen. Auf jeder Stufe gilt: Was ein Werkzeug hat, wird sofort ausgeführt, und ein Nein wird
  ausgesprochen, nie vorgetäuscht. Der Eigenwille ist ein Regler des Pakets wie Humor und Ausführlichkeit; welche Regler es
  gibt, sagt das Paket.
- C4. **Zwei Schichten.**
  - Kern (`persona.md`): fest. Nur ich ändere oder importiere ihn. Das Modell hat kein Werkzeug, das ihn schreibt,
    und die Gedächtnispflege liest ihn nicht einmal.
  - Haltung: ein kleiner Zustand, der sich daran anpasst, wie ich mit ihr umgehe. Wenige Werte (etwa Vertrautheit,
    Laune, Geduld) plus zwei, drei Sätze. Nur der Lauf nach dem Gespräch ändert ihn, höchstens einen Schritt pro
    Gespräch; ohne Anlass wandert er über Tage zum Ausgangswert zurück. Das Charakter-Paket legt die Grenzen fest,
    damit eine Figur nie unbrauchbar wird: Die Haltung färbt den Ton, verweigert aber keine Arbeit über die
    Eigenwille-Stufe hinaus. In den Einstellungen sichtbar, zurücksetzbar, abschaltbar.
  - Dazu das Beziehungsgedächtnis (gemeinsame Geschichte, Running Gags) als Gedächtnis-Datei. Stimmung als
    optionales Feld an `say` für den späteren Avatar, nicht als Text in der Antwort.
- C5. `PersonaPack.kt` mit den festen Sätzen bleibt nur für die Offline-Antworten des Brain.
- C6. Einstellungen › Persönlichkeit: Paket wählen, Regler, Anrede, Text ansehen, Zurücksetzen (1.13), Pakete als Datei
  importieren, ersetzen und löschen (1.21). Es fehlen: Text ändern, Haltung, Pakete exportieren.

### D. Arbeitsbereich: Notizen, Listen, Erinnerungen, Timer (Core-Daten, Android-UI)

Speicher ist die SQLite-Datei des Cores (`iris-store`), mit Volltextsuche (FTS5).

- D1. **Notizen v2:** Ordner beliebig tief, Notiz mit Titel, Markdown-Text ohne Längengrenze, Tags, angepinnt. Tools
  nach dem Muster von Datei-Werkzeugen: `note.tree`, `note.read`, `note.create`, `note.edit` (Textstelle ersetzen),
  `note.append`, `note.move`, `note.rename`, `note.tag`, `note.search`, `note.delete`, Ordner-Aktionen. Löschen fragt
  nach. Alte Notizen wandern in einen Ordner "Eingang". Sortierung frei wählbar (manuell, Name, erstellt, geändert).
  Auf Anfrage ordnet Iris Notizen: in Ordner einsortieren, zusammenführen, neu formulieren, als sauberes Markdown
  formatieren. Größere Umbauten laufen über das Vorschau-Panel mit Diff (J7) und lassen sich rückgängig machen.
- D2. **Listen v2 sind Aufgabenlisten,** mit Tasks.org als Vorbild (Feldliste vor dem Bau mit dessen Datenmodell
  abgleichen). Aufgabe: Titel, Beschreibung, Fälligkeit (Datum, optional Uhrzeit), Priorität, Schlagworte, Ort,
  Unteraufgaben, erledigt, Position; Liste mit Farbe und Abschnitten (Einkauf: Abschnitt pro Laden); Einkaufseintrag
  zusätzlich mit Menge, Einheit, Vermerk. Eine Aufgabe kann eine Erinnerung tragen. Viele Einträge in einem Aufruf,
  Verschieben zwischen Abschnitten und Listen. Erinnerung, Timer und Aufgabe bleiben drei getrennte Dinge; die
  Tasks.org-Anbindung (F5) bleibt daneben bestehen.
- D3. **Erinnerungen v2:** Verweis auf Liste, Notiz oder Aufgabe, Wiederholungen, Vorwarnung, Schlummern. Timer:
  mehrere benannte, dazu Abfolgen (2.11, fertig).
- D4. **Oberfläche (Skill `ui`):** Bereich "Notizen" mit Ordnerbaum, Suche und einem Editor, der Markdown gerendert
  zeigt und direkt bearbeiten lässt: Checkboxen zum Antippen (`- [ ]`), fett, kursiv, Überschriften, Aufzählungen,
  nummerierte Listen. Aufgabenlisten mit Abschnitten, Mengen, Fälligkeit und Priorität; Änderungskarte im Chat mit
  Rückgängig.
- D5. Export und Import als Markdown-Ordner über die Android-Dateiauswahl.

### E. Gedächtnis v2 (Core, lokal)

Vorbild: Hermes Agent (begrenzte Markdown-Dateien plus Volltextsuche über alte Gespräche) und das Memory-Tool von
Anthropic (Dateibefehle). Riko zeigt die Untergrenze: Dort ist das Gedächtnis der gespeicherte Chatverlauf.

- E1. **Schichten:**
  - Profil: wer ich bin und was ich mag. Immer im Prompt, hart begrenzt (Richtwert 1.500 Token).
  - Themen-Dateien: `einkaufen.md`, `schule.md`, `beziehung.md`. Werden bei Bedarf gelesen.
  - Tagebuch: pro Gespräch zwei bis drei Sätze mit Datum ("was wir gemacht haben").
  - Verlauf: alle Gespräche im Wortlaut, durchsuchbar mit `history.search`. Der Speicher dafür entsteht schon mit J6
    in Phase 1 (nach Themen); E1 baut darauf die Suche und das Tagebuch.
  - Arbeitsgedächtnis: was gerade gezeigt wurde, mit IDs, für "der zweite davon".
- E2. **Wann sie sich etwas merkt:**
  - sofort, wenn ich es sage ("merk dir");
  - während des Gesprächs, wenn sie etwas Dauerhaftes erfährt (Regel in der Systemanweisung, Werkzeug-Aufruf);
  - nach dem Gespräch: ein günstiger Modell-Lauf liest das Gespräch, schreibt den Tagebuch-Eintrag und bringt Profil
    und Themen-Dateien auf Stand. Widersprüche ersetzen Altes, Einträge tragen ein Datum.
  Was neu gemerkt wurde, zeigt der Chat als kleinen Hinweis mit Rückgängig.
  Offen: Heute fragt die App vor jedem Merken. Der Core verlangt die Frage seit iris-core #43 nur, wenn Iris im selben
  Zug schon etwas nachgesehen hat, sonst könnte eine fremde Nachricht ins Gedächtnis schreiben. Das gilt,
  bis entschieden ist, wann ein Hinweis mit Rückgängig reicht. Der Lauf nach dem Gespräch braucht denselben Schutz.
- E3. **Erinnerungen vorschlagen:** Nenne ich ein Vorhaben mit Zeitpunkt ("ich muss Freitag zum Zahnarzt"), bietet
  Iris im selben Gespräch eine Erinnerung an. Einstellung: fragen (Standard), selbst setzen, aus.
- E4. **Kontrolle:** Einstellungen › Gedächtnis zeigt jede Datei, lässt sie bearbeiten und löschen; Schalter "nichts
  merken"; Export. Alte Fakten wandern ins Profil.
- E5. **Gedächtnispflege,** damit drei Monate Nutzung den Prompt nicht füllen:
  - Tagebuch: 14 Tage im Detail, danach eine Zusammenfassung pro Woche, nach drei Monaten eine pro Monat. Erledigtes
    ohne Bedeutung (der Gang zum Bäcker vor zwei Monaten) fällt dabei weg.
  - Themen-Dateien und Profil haben eine Obergrenze; wird sie überschritten, schreibt das Modell die Datei kürzer neu.
  - Auslöser: automatisch im Lauf nach dem Gespräch, sobald eine Grenze überschritten ist, und ein Knopf
    "Gedächtnis aufräumen" in den Einstellungen mit Vorher und Nachher und Rückgängig.
  - Der Wortlaut alter Gespräche bleibt lokal und kostet nichts, solange niemand darin sucht; wahlweise löscht er
    sich nach einer einstellbaren Zeit.
  - Die Pflege ändert nur Gedächtnis-Dateien, nie den Kern des Charakters.
- Nicht in dieser Runde: Vektorsuche. Erst wenn die Volltextsuche im Eval nachweislich nicht reicht.

### F. Integrationen

- F1. **MCP-Client im Core** (`iris-mcp`): `initialize`, `tools/list`, `tools/call`, `ping` über Streamable HTTP, auf
  dem bestehenden `Http`-Callback. Das Token hängt die App an, nur für den Host des Servers. Tools eines Servers
  erscheinen als dynamisches Modul und laufen durch dieselbe Auswahl, Prüfung und Bestätigung. Unbekannte Tools fragen
  nach, bis ich sie als lesend freigebe.
- F2. **Einstellungen › Integrationen:** Server hinzufügen (Name, Adresse, Token), Verbindung testen, Tools ansehen und
  einzeln schalten, zuletzt benutzt, entfernen. Geführte Einrichtung pro bekannter App.
- F3. **Metrolist:** `http://127.0.0.1:8765/mcp`, Bearer-Token pro Client. Geführte Schritte (in Metrolist:
  Integrationen › Remote API an, MCP-Adapter an, Client "Iris" anlegen, Token kopieren; in Iris einfügen, testen).
  Tools: `search_songs`, `list_playlists`, `get_playlist`, `create_playlist`, `add_to_playlist`, `play`,
  `playback_control`, `now_playing`. Am Gerät zu klären: Der Server läuft laut Metrolist-Doku nur, solange die
  Metrolist-Oberfläche existiert; Iris startet Metrolist bei Bedarf und versucht es erneut, die Mediensteuerung bleibt
  als Rückfall. Klartext-HTTP nur für 127.0.0.1.
- F4. **Kiyori (eigenes Projekt):** MCP-Server in Kiyori nach dem Vorbild von Metrolist: nur Gerät, Token pro Client,
  aus per Standard, Einstellungsseite "Integrationen". Tools: Listen lesen, Sendeplan, nächste Folge, Rückstand,
  Suche, Details, Fortschritt setzen, Status setzen. Danach ersetzt MCP den `TrackerContract` in Iris. Eigene PRs im
  Kiyori-Repo; die Session dafür braucht dieses Repo als Quelle.
- F5. **Tasks.org vollständig:** Umstieg auf `content://org.tasks.api/v0` (ab Tasks.org 15.12) mit Lese- und
  Schreibrecht. Die Schnittstelle ist als v0 und instabil markiert, also hinter einem Adapter mit Versionsprüfung.
  Abgrenzung fürs Modell: neue Aufgaben gehen in Iris-Listen, Tasks.org nur, wenn ich es nenne oder als
  Standard gewählt habe (core ADR 0009, Q2).
- F6. **Schule:** Nachrichten mit Volltext als eigenes Tool.
- F7. **Recherche als Werkzeug mit eigenem Modell:** `research.ask` startet einen getrennten Modell-Aufruf mit
  Websuche und Quellenangaben (bei Venice `enable_web_search` und `enable_web_citations`), wartet auf das Ergebnis und
  gibt Antwort plus Quellen als Daten zurück; der Assistent formuliert daraus. Der Such-Kontext landet nie im Gespräch.
  Einstellung "Recherche-Modell": dasselbe Modell (Standard), ein stärkeres Modell, oder Lumo wie bisher. Die
  Anweisung ans Recherche-Modell verlangt Quellen und ein klares "weiß ich nicht" statt Vermutungen.

### G. Sprache über API (optional)

Zusätzlich zur Systemsprache wählbar: Spracherkennung und Sprachausgabe über einen OpenAI-kompatiblen Dienst
(`/audio/transcriptions`, `/audio/speech`): Venice oder ein eigener Server mit derselben Schnittstelle, etwa
Faster-Whisper auf dem Heimserver (Adresse, Schlüssel und Modell einstellbar). Aufnahme per Taste, Datei senden, Text zurück; Antwortsätze
einzeln sprechen (B5). Eigene Zustimmung, weil Audio das Handy verlässt. Die Stimme gehört zum Charakter-Paket.

### H. Weitere Fähigkeiten (je ein Modul, nach Bedarf)

Kalender schreiben und verschieben, Kontakte nachschlagen, Dateien suchen, Zwischenablage, Web-Recherche mit Quellen,
Benachrichtigungen zusammenfassen.

### I. Datenschutz

- I1. **Pseudonyme für Kontakte und Orte** (Einstellung: Klartext oder Pseudonyme). Mit Pseudonymen ersetzt Iris
  Kontakte und Orte vor dem Senden durch stabile Platzhalter wie `[Kontakt 1]` oder `[Ort 2]`; die Zuordnung bleibt
  auf dem Gerät. Tool-Aufrufe mit Platzhaltern werden vor der Ausführung aufgelöst, die Antwort wird für die Anzeige
  zurückübersetzt, auch während des Streamings. Ein Platzhalter landet nie als Inhalt in Notizen, Aufgaben oder
  Gedächtnis. Schule, Hausaufgaben, Termine und Aufgaben gehen im Klartext, damit Kombinationsfragen funktionieren.

### J. Oberfläche: Chat als Arbeitsfläche

Gemeinsame Linie für alle UI-Pakete ist `docs/DESIGN.md` (J0). Das Gesamtdesign (Material 3 Expressive,
Orion-Bausteine) und seine Philosophie bleiben, das Layout darf umgebaut werden, um Platz zu schaffen. Größere
Designentscheidungen treffen wir später gemeinsam.

- J0. **Design-Spec** `docs/DESIGN.md`: Komponenten, Abstände, Bewegung, Begriffe, Muster für Panels und Diffs. Kein
  Code. Sie ist die Quelle für das *Wie es aussieht*; der Skill `ui` bleibt die Arbeitsanleitung und verweist auf
  sie, `docs/ORION_UI.md` bleibt die Herkunftsliste der übernommenen Orion-Teile.
- J1. **Messenger-Layout:** Nachrichten der Person rechts, Iris links; Karten gehören zur Iris-Seite.
- J2. **Einklappender Kopfbereich:** Der Kopf oben (in Phase 0 die heutige Übersichtskarte, ab J4 das Briefing)
  schrumpft beim Scrollen nach unten zu einer kompakten Leiste und klappt beim Zurückscrollen wieder auf, an den
  Scroll gekoppelt, ohne Sprung.
- J3. **Kompaktere Menüs** für Erinnerung/Timer und Listen/Notizen.
- J4. **Briefing "Heute":** Wetter, heutige Termine, Stundenplan mit Ausfällen, fällige Aufgaben und Hausaufgaben,
  laufende Timer und Erinnerungen, nächster Wecker. Ersetzt die heutige Übersichtskarte (Wetter, Termine, Wecker).
- J5. **Willkommen und Einrichtung** überarbeitet: Modell und Schlüssel, Zustimmungen, Modus "Nur KI", Konten. Die
  Datenschutz-Stufe (I1) kommt mit Phase 2 dazu.
- J6. **Verlauf bleibt:** Gespräche dauerhaft im Core gespeichert, nach Themen gegliedert; ein Thema lässt sich mit
  Kontext fortsetzen (Budget nach A5). J6 zieht dafür die Verlaufs-Schicht aus E1 in Phase 1 vor. Die App startet
  leer mit dem Briefing; ältere Nachrichten holt man mit einer Zieh-Geste nach unten mit spürbarem Widerstand.
- J7. **Vorschau-Panel für Bestätigungen.** Es ersetzt die Bestätigungskarte. Es öffnet sich unten, der Chat bleibt
  sichtbar, und man kann weiter tippen oder sprechen.
  - Grundform (Phase 0): Panel mit dem, was das Tool tun will; Bestätigen per Haken oder per Satz ("sieht gut aus"),
    Ablehnen oder Ändern ebenso per Satz.
  - Diff (Phase 2, mit D1): Änderungen als Diff, hinzugefügt grün mit Plus, entfernt rot mit Minus, nie nur über
    Farbe; Verschobenes animiert.
  - **Core-Anteil:** Heute verwirft `agent_turn` einen Zug, der auf Bestätigung wartet, und `agent_confirm` kennt nur
    Ja oder Nein. Der Core muss die offene Bestätigung über eine neue Nachricht hinweg halten und das Modell
    entscheiden lassen, ob die Nachricht zustimmt, ablehnt, ändert oder etwas anderes ist. Die App wertet den Satz
    nicht selbst aus. Riskante Aktionen laufen weiter nur nach einer Zustimmung, die aus einer Nachricht der Person
    stammt, nie aus einem Tool-Ergebnis.
- J8. **Ansichten aus dem Chat öffnen:** Iris öffnet die passende Notiz, Liste oder den Kalender, statt nur Text zu
  schreiben (ein Host-Tool, keine Textauswertung).

Entschieden am 21.12.2026:
- Beim leeren Start (J6) bleiben ein laufender Auftrag (B4) und eine offene Bestätigung sichtbar: als Leiste über
  dem Eingabefeld, ein Tippen springt in das Thema. Begründung: Ein leerer Bildschirm darf keine Arbeit verstecken,
  die noch auf mich wartet.
- Der nächste Wecker bleibt im Briefing (J4), wie in der heutigen Übersichtskarte. Begründung: Er ist die eine
  Angabe für morgen früh, die man abends sucht, und die Karte zeigt ihn schon.

## Reihenfolge

| Phase | Inhalt | Fertig, wenn |
|---|---|---|
| 0 | Stand prüfen, offene PRs und Branches auf `main`, A1, J0 bis J3, J7 (Grundform) | App nutzt den Agent, Standard "Nur KI", neues Chat-Layout mit einklappendem Kopf, Bestätigung im Vorschau-Panel auch per Satz; Preview läuft auf dem Gerät |
| 1 | A2 bis A7, B1 bis B3, C1 bis C3, J4 bis J6 | Szenario 4 besteht; Vorab-Satz und Dazwischenreden funktionieren; Iris klingt wie ihr Charakter; Denkstufe per Eval entschieden; Briefing "Heute" zeigt meinen Tag; ein Thema lässt sich nach dem Neustart der App fortsetzen |
| 2 | D1 bis D4, parallel F1 bis F3 und F7, B4, I1, J7 (Diff), J8 | Szenario 1, 2, 3 und 5 bestehen im Eval und am Gerät; ein Notiz-Umbau zeigt den Diff im Vorschau-Panel; Iris öffnet Notiz oder Liste aus dem Chat |
| 3 | E1 bis E5, C4, F5 | Tasks.org-Aufgaben lassen sich anlegen, ändern und erledigen; Iris kennt meine Läden, schlägt Erinnerungen vor, und das Gedächtnis bleibt unter seinem Budget |
| 4 | F4, F6, D5, C6 | Anime läuft über MCP |
| 5 | G, H | nach Entscheidung |

Phase 2 und 3 lassen sich auf parallele Sessions verteilen (Arbeitsbereich, Integrationen, Gedächtnis), weil sie
verschiedene Module anfassen. Jede arbeitet in gestapelten PRs von `main`; Änderungen an der FFI-Grenze werden vorher
abgesprochen, weil sie alle treffen.

## Entscheidungen vom 21.12.2026

1. Notizen: Datenbank im Core als Wahrheit, Export als Markdown-Ordner in derselben Struktur (D1, D5).
2. Einkauf: eine Liste mit Abschnitten, etwa pro Laden, als Ausbau der Listen; Listen werden Aufgabenlisten (D2).
3. Denken: Einstellung mit "Automatisch" als Ziel-Standard; bis der Eval es bestätigt, bleibt "Aus" voreingestellt (A6).
4. Datenschutz: Tool-Ergebnisse, Notizen und Gedächtnis-Ausschnitte gehen ans Modell. Kontakte und Orte wahlweise als
   Pseudonyme (I1). Der Privat-Schalter entfällt.
5. Sprache über API: erst nach Phase 4.
6. Eval-Läufe mit echtem Modell über Venice: ja, aber erst nach Absprache zu Umfang und Kosten; bis dahin läuft der
   Eval gegen aufgezeichnete Antworten (A7).
7. Kleine Pakete mit einer gemeinsamen Design- und Architekturlinie; vor den UI-Paketen steht die Design-Spec (J0).
8. Der Chat wird Arbeitsfläche: Messenger-Layout, Vorschau-Panel mit Diff und Bestätigung per Haken oder Satz,
   Ansichten aus dem Chat öffnen (J1, J7, J8).
9. Platz schaffen: einklappender Kopfbereich, kompaktere Menüs; Design und Philosophie bleiben, größere
   Designentscheidungen gemeinsam (J2, J3).
10. Briefing "Heute" statt Wetter-Widget, Willkommen und Einrichtung überarbeitet (J4, J5).
11. Der Verlauf bleibt nach Themen erhalten, die App startet leer mit dem Briefing, ältere Nachrichten per Zieh-Geste
    (J6). Ein laufender Auftrag oder eine offene Bestätigung bleibt dabei als Leiste über dem Eingabefeld sichtbar.
12. Der nächste Wecker bleibt im Briefing (J4).

Noch offen: ob der Eigenwille ab Werk auf der mittleren Stufe stehen soll (so ist er jetzt, als Vorschlag), und vor C4, ob
sich die Haltung von Anfang an in engen Grenzen entwickelt.

## Später

- Avatar: ein 3D-Modell (VRM) in der App und auf dem Desktop, das auf Stimmung und Sprechen reagiert. Die Felder dafür
  (Stimmung, Stimme, Avatar-Datei im Charakter-Paket) sind ab Phase 1 vorgesehen, gebaut wird es nicht.
- Stimme mit Gefühl, Weckwort.
- Anime-Charakter-Pakete.
- Desktop (OpenCode als Modellschicht, Iris-Fähigkeiten als MCP-Server), Iris selbst als MCP-Server.
- Routinen und Zusammenfassungen ohne Anfrage.
- Vektorsuche im Gedächtnis.

## Referenzen

- Riko-Projekt (Sprach-Begleiterin mit Charakter, MIT): https://github.com/rayenfeng/riko_project
- Hermes Agent, Gedächtnis, Skills, SOUL.md: https://hermes-agent.nousresearch.com/docs,
  https://hermes-agent.nousresearch.com/docs/user-guide/features/personality
- Memory-Tool von Anthropic: https://platform.claude.com/docs/en/agents-and-tools/tool-use/memory-tool
- Tool-Preambles und Takt der Zwischenstände:
  https://agentpatterns.ai/patterns/agent-design/tool-preamble-status-update/
- Metrolist Remote API und MCP: https://github.com/MetrolistGroup/Metrolist/blob/main/docs/remote-api.md (PR #5475)
- Tasks.org Content Provider: https://github.com/tasks/tasks/blob/main/CONTENT_PROVIDER.md
- MCP Rust SDK (rmcp), falls der eigene Client nicht reicht: https://docs.rs/crate/rmcp
- Venice Audio: https://docs.venice.ai/guides/media/speech-to-text
- Venice Denkstufen: https://docs.venice.ai/guides/features/reasoning-models
- Venice Websuche: https://docs.venice.ai/guides/tools/web-retrieval
- Android-Assistenten zum Abgleich (nur aus der Beschreibung bekannt, Code nicht geprüft):
  https://github.com/outsidepro-arts/OAssist, https://github.com/atr7a/Lamsa,
  https://github.com/smartworldarafath/Local-AI
