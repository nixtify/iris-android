# Notizen

Teil der Design-Linie, ergänzt `docs/DESIGN.md`. Gilt für Paket 2.3 (a Ordner und Suche, b Lesen und Bearbeiten). Raster,
Farben, Bewegung und Zugänglichkeit stehen dort und werden hier nicht wiederholt. Markierungen wie dort; [vorläufig N]
verweist auf die Tabelle in Abschnitt 13. Die Bilder sind Compose-Renderings aus dem echten Theme; alle Notizen sind erfunden.

| Übersicht | Im Ordner, sortiert "Manuell" | Sortieren |
|---|---|---|
| ![](sketches/notes-light.png) | ![](sketches/notes-folder-light.png) | ![](sketches/notes-sort-light.png) |
| ![](sketches/notes-dark.png) | ![](sketches/notes-folder-dark.png) | ![](sketches/notes-sort-dark.png) |

## Ordner

- **Kopf** wie in J3, höchstens 128 dp offen, 64 dp zu. Suche, Sortierung und "⋮" sind Symbole in der Leiste und kosten
  keine eigene Zeile. Im Menü "⋮" stehen "Neuer Ordner" und "Auswählen", im Ordner dazu "Umbenennen", "Verschieben" und "Löschen".
- **Unter dem Kopf** stehen 48 dp, die stehen bleiben: ganz oben im Baum die Reiter, in einem Ordner der **Pfad**. Der
  Ordner selbst ist der Titel, der Pfad nennt nur, was darüber liegt. Jeder Teil ist ein Knopf (mindestens 48 dp hoch).
  Passt er nicht, bleibt der direkte Elternordner ganz, der Rest wird "…"; ein Tipp darauf zeigt die ausgelassenen Ordner.
- **Drei Gruppen** mit 12 dp Abstand, ohne Überschriften: Ordner, Angepinntes, Notizen. Leere Gruppen fehlen. Dass eine
  Notiz angepinnt ist, zeigt die Nadel rechts, für TalkBack als Wort. Angepinnt wird in der offenen Notiz, oben neben dem
  Löschen, und das gilt sofort [vorläufig 16].
- **Ordnerzeile:** Ordner-Symbol im Ton der Seite (Violett), Name, Anzahl der Notizen samt allen Unterordnern ("Keine
  Notizen" bei null), Pfeil. Der Kopf zählt genauso.
- **Notizzeile:** Titel (`titleMedium`, höchstens zwei Zeilen), erste Textzeile ohne Markdown-Zeichen (eine Zeile), dann
  Datum und Schlagworte. Das Datum ist das, nach dem sortiert wird: bei "Erstellt" das der Anlage, sonst das der Änderung.
- **Datum in Worten:** heute mit Uhrzeit ("Heute, 14:20"), dann "Gestern", davor bis sechs Tage zurück der Wochentag
  ("Montag"), sonst Tag und Monat ("17. Dezember"), in einem anderen Jahr mit Jahreszahl. Tage zählen nach dem Kalender der
  Person, nicht nach 24 Stunden.
- **Wischen nach links** löscht eine Notiz sofort, wie heute (`OrionSwipeRow`) [Bestand], mit "Rückgängig" in der Snackbar.
  Bei einem Ordner auch, nur fragt ein voller vorher, mit der Anzahl; bis zur Antwort steht seine Zeile wieder da.
- **Anlegen:** Der Knopf "Neue Notiz" legt im offenen Ordner an und öffnet gleich das Bearbeiten.
- **Leerer Ordner:** `OrionEmptyState` mit "Hier ist noch nichts" und dem Knopf.
- **Nicht änderbar:** Sind alte Notizen noch nicht umgezogen oder lässt sich der Speicher nicht öffnen, steht oben eine Karte mit
  dem Grund, darunter alles, was lesbar ist, ohne Ordner. Suche, Menü, Wischen und der Knopf fehlen dann.

**Sortieren** öffnet unten ein Fenster: wonach, darunter die Richtung in Worten, die zur Wahl passen ("Neueste zuerst" /
"Älteste zuerst", "A bis Z" / "Z bis A"). Bei "Manuell" fehlt die Richtung. Eine Wahl wirkt sofort und gilt für diesen
Ordner. Ganz oben im Baum gibt es keinen Ordner, der sie speichern könnte: Dort merkt sie sich die App, anfangs "Geändert, neueste
zuerst". Wer neu wählt, beginnt bei Name mit "A bis Z", bei Erstellt und Geändert mit "Neueste zuerst". Griffe zum Ziehen erscheinen nur bei "Manuell"; TalkBack hat dort "Nach oben" und "Nach unten".

| Suche | Auswahl | 320 dp, 160 % Schrift |
|---|---|---|
| ![](sketches/notes-search-light.png) | ![](sketches/notes-select-light.png) | ![](sketches/notes-320dp-160pct-light.png) |
| ![](sketches/notes-search-dark.png) | ![](sketches/notes-select-dark.png) | ![](sketches/notes-320dp-160pct-dark.png) |

**Suche** ersetzt den Kopf durch ein Feld und sucht immer in allen Ordnern. Jeder Treffer zeigt Titel, Fundstelle mit
hervorgehobenem Wort (`tertiaryContainer`) und den Ordner, ganz oben im Baum "Notizen". Stehen alle Wörter im Titel, fehlt die
Fundstelle. Der Core liefert die ersten 50; sind es mehr, heißt die Zeile darüber "Die ersten 50 von 212 Treffern". Ohne
Treffer: "Nichts gefunden für …".

**Kurze Wörter** mit ein oder zwei Zeichen findet der Core in Texten nur neben einem längeren Wort und nur am Wortanfang:
"arzt am montag" findet eine Notiz mit genau diesem Text. Besteht die Eingabe nur aus kurzen Wörtern, steht unter dem Feld
"So kurze Wörter werden nur in Titeln gesucht.", auch neben Treffern und unter "Nichts gefunden für …". Nennt der Core in
`left_out` Wörter, die er nicht mitgesucht hat, steht über den Treffern "Ohne „am“ gesucht."

**Auswahl** beginnt mit langem Drücken oder über "⋮". Die Leiste nennt die Anzahl und bietet Verschieben, Schlagworte und
Löschen, ✕ und Zurück beenden sie. Gewählte Zeilen haben Haken und Farbe. Ordner lassen sich genauso wählen. Danach meldet eine Snackbar mit
"Rückgängig" den ganzen Schritt ("2 Notizen gelöscht"). Nur ein voller Ordner fragt vorher, mit der Anzahl.

**Fenster:** Neuer Ordner und Umbenennen öffnen unten ein Fenster mit einem Feld, Verschieben eine Liste der Ordner mit
Einrückung, Schlagworte eine Liste zum Anhaken mit "Neues Schlagwort". Lehnt der Core etwas ab, steht der Grund als Satz am
Feld und das Fenster bleibt offen: "Hier gibt es schon einen Ordner Mathe." Einen Ordner in sich selbst zu verschieben geht nicht:
Er und seine Unterordner sind in der Auswahl gesperrt.

## Lesen und Bearbeiten

| Lesen | Bearbeiten | Gleichzeitig geändert | 320 dp, 160 % Schrift |
|---|---|---|---|
| ![](sketches/note-read-light.png) | ![](sketches/note-edit-light.png) | ![](sketches/note-conflict-light.png) | ![](sketches/note-edit-320dp-160pct-light.png) |
| ![](sketches/note-read-dark.png) | ![](sketches/note-edit-dark.png) | ![](sketches/note-conflict-dark.png) | ![](sketches/note-edit-320dp-160pct-dark.png) |

- **Eine Seite, zwei Zustände.** Titel und Text behalten beim Wechsel Schriftgröße und linken Rand. Beim Bearbeiten
  verschwinden Ordner, Datum und Schlagworte, damit über der Tastatur mehr Text steht.
- **Zum Bearbeiten** führt ein Tipp in den Text, der Cursor steht dann an dieser Stelle, oder der Stift unten rechts
  [vorläufig 12]. Den Stift braucht es für TalkBack und für kurze Notizen. Ein Tipp auf einen Haken hakt nur ab, ein Tipp
  auf einen Link öffnet ihn.
- **"Fertig"** und Zurück beenden das Bearbeiten, ein zweites Zurück verlässt die Notiz. Einen Knopf zum Speichern gibt es
  nicht. Neben dem Pfeil steht "Gespeichert", beim Schreiben "Speichert …". Bei einem Fehler steht "Nicht gespeichert" mit
  "Erneut" in `error` in einer eigenen Zeile darunter: Neben Pfeil und "Fertig" ist bei 320 dp und 160 % Schrift kein Platz.
- **Gespeichert wird** eine Sekunde nach dem letzten Tippen, ohne Pause spätestens nach fünf, am Ende des Schreibens, beim
  Verlassen und wenn die App in den Hintergrund geht. Ein Schreiben bis "Fertig" ist ein Schritt, ein Haken beim Lesen auch.
  Lässt sich etwas beim Verlassen nicht speichern, fragt ein Fenster: "Speichern" oder "Verwerfen".
- **Text:** `bodyLarge`, Titel `headlineMedium`, Überschriften in drei Größen (`headlineSmall`, `titleLarge`,
  `titleMedium`), tiefere Ebenen wie die dritte; `titleSmall` wäre kleiner als der Text darunter. Zitat mit 3-dp-Strich in `primary`, Code in `surfaceContainerHigh`.
- **Markdown-Zeichen** stehen beim Bearbeiten blass da (`outline`). Eine Ausnahme sind Haken: `- [ ]` bleibt im Text und
  behält seine Breite, darüber wird ein Kästchen gezeichnet. So springt der Cursor nicht, und niemand liest eckige
  Klammern. Eine lange Zeile einer Liste läuft beim Bearbeiten unter dem Zeichen weiter, erst beim Lesen steht sie
  eingerückt: Das Textfeld von Compose setzt nach jedem Absatz mit eigenem Einzug eine leere Zeile. Ein einzelner
  Zeilenumbruch bleibt auch beim Lesen einer, anders als im strengen Markdown.
- **Lange Notizen:** Ab 12.000 Zeichen ist beim Bearbeiten nur der Abschnitt um den Cursor (etwa 8.000 Zeichen) ein Textfeld,
  der Rest bleibt gerendert; ein Tipp dorthin verschiebt den Abschnitt. Ein Feld mit 100 KB brauchte je Buchstabe 60 bis 100 ms (gemessen auf einem Rechner, nicht auf einem Handy).
- **Haken** haben beim Lesen eine 48 dp hohe Zeile. Beim Bearbeiten richtet sich die Zeile nach dem Text, die Tippfläche
  bleibt mindestens 48 dp breit. Erledigtes ist durchgestrichen und `onSurfaceVariant`.

**Leiste über der Tastatur** [neu: 2.3b, `FormatBar`]: 52 dp, Knöpfe mit 48 dp Tippfläche in dieser Reihenfolge: Überschrift,
fett, kursiv, Haken, Aufzählung, Nummern, Einrücken, dann fest am rechten Rand Rückgängig. Was an der Schreibstelle gilt,
ist hinterlegt (`secondaryContainer`). Passt sie nicht, scrollt der linke Teil seitlich, Rückgängig bleibt stehen. Mehrmaliges
Tippen auf Überschrift geht durch die drei Größen und zurück zu Text.

- **Einrücken** ist ein Kreislauf: eine Stufe tiefer, solange der Punkt darüber es erlaubt, dann zurück an den Rand. Ein
  eigener Knopf zum Ausrücken fehlt deshalb.
- **Fett und Kursiv** gelten für die Auswahl, ohne Auswahl für das Wort am Cursor. Ist nur ein Teil der Auswahl schon fett,
  wird alles fett; ist alles fett, wird es zurückgenommen, auch bei einer Auswahl mitten in fetten Wörtern für diese ganz.
- **Haken** auf gemischten Zeilen macht aus jeder einen Punkt mit Kästchen; was schon abgehakt ist, bleibt es.
- **Rückgängig** reicht bis zu der Stelle zurück, an der das Schreiben begann, nicht weiter.

**Ohne Titel:** Der Core verlangt einen Titel. Bleibt das Feld leer, wird beim Verlassen die erste Textzeile ohne
Markdown-Zeichen zum Titel, höchstens 200 Zeichen lang. Im Text bleibt sie stehen. In der Übersicht steht sie trotzdem nur
einmal: Ist die Textzeile einer Notiz gleich dem Titel, bei langen Zeilen gleich seinem Anfang, fehlt sie, und unter dem
Titel folgt gleich das Datum. Eine Notiz ohne Titel und ohne Text wird nicht angelegt.

Beim Lesen steht ohne eigenen Titel keiner da, die erste Textzeile sagt dasselbe. Ein Tipp auf den Titel beginnt dort zu
schreiben; so lange fehlt die Leiste, denn sie gilt nur für den Text.

**Gleichzeitig geändert:** Wer nur liest, sieht die neue Fassung sofort. Wer schreibt, wird gefragt. Unter der Leiste steht eine Fläche in `tertiaryContainer`: "Iris hat diese Notiz gerade
geändert." mit "Meine behalten" und "Neue laden". Der Text darunter bleibt, wie er ist, und das Schreiben geht weiter.
Beides lässt sich rückgängig machen. TalkBack sagt die Zeile an, der Fokus bleibt im Text. Wurde
die Notiz inzwischen gelöscht, heißt es "Diese Notiz wurde gelöscht." mit "Wiederherstellen" und "Schließen".
"Schließen" fragt nach, wenn hier etwas steht, das nicht gespeichert ist.

Gefragt wird nur, wenn beide dasselbe geändert haben. Gibt Iris nur einen Titel, während am Text geschrieben wird, steht er
einfach da. Schließt das Menü von außen, solange die Frage offen ist, kann niemand mehr antworten: Dann bleibt die neue
Fassung, und der eigene Text wird eine zweite Notiz im selben Ordner.

**Links:** Zeigt der Text eine andere Adresse als das Ziel, fragt ein Fenster "Diese Adresse öffnen?" und nennt das Ziel
ganz. Gesucht wird die Adresse überall im Text, auch direkt neben anderen Zeichen; nennt er einen Pfad, muss das Ziel darin
liegen. Im Zweifel fragt Iris, auch bei unsichtbaren Zeichen, weiteren Empfängern einer Mail und Nummern mit `*` oder `#`.

## Was aus dem Core kommt

Erste Textzeile (`preview`), Anzahl je Ordner (`notes`) und Fundstelle je Treffer (`hits`) liefert Paket 2.12 (core PR 52),
ohne dass die App ganze Notizen lädt. Mehr Angaben brauchen diese Seiten nicht.
