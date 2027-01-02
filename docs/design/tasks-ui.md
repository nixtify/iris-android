# Aufgaben

Teil der Design-Linie, ergänzt `docs/DESIGN.md`. Gilt für Paket 2.5 (a Listen und Einträge, b Einzelheiten). Raster,
Farben, Bewegung und Zugänglichkeit stehen dort und werden hier nicht wiederholt. Markierungen wie dort; [vorläufig N]
verweist auf die Tabelle in Abschnitt 13. Die Bilder sind Compose-Renderings aus dem echten Theme; alle Listen sind
erfunden. Tasks.org ist Vorbild für die Felder, Gestaltung und Code stammen nicht von dort.

| Übersicht | Liste mit Fälligkeit | Einkauf | Hinzufügen |
|---|---|---|---|
| ![](sketches/tasks-light.png) | ![](sketches/tasks-list-light.png) | ![](sketches/tasks-shopping-light.png) | ![](sketches/tasks-add-light.png) |
| ![](sketches/tasks-dark.png) | ![](sketches/tasks-list-dark.png) | ![](sketches/tasks-shopping-dark.png) | ![](sketches/tasks-add-dark.png) |

## Übersicht

Kopf und Reiter wie in J3. Je Liste eine Zeile: Form `Gem` in der Farbe der Liste, Name, offene Einträge, überfällige nur,
wenn es welche gibt. Unteraufgaben zählen mit, wie im Core. Ist nichts offen, steht dort "Alles erledigt",
in einer Liste oder einem Abschnitt ohne Einträge "Leer". Reihenfolge durch langes Drücken und Ziehen, TalkBack hat
"Nach oben" und "Nach unten". Der Knopf heißt "Neue Liste".
Die Suche steht in der Leiste.

## Eine Liste

- **Kopf** in der Farbe der Liste, mit offenen und überfälligen Einträgen. Suche, Sortierung und "⋮" (umbenennen, Farbe, neuer
  Abschnitt, auswählen, abgehakte entfernen, löschen) sind Symbole in der Leiste. Das Sortierfenster hat denselben Aufbau
  wie bei den Notizen, die Auswahl steht unter "Sortieren".
- **Aufbau:** Einträge ohne Abschnitt, dann jeder Abschnitt mit Name und offenen Einträgen, ganz unten "Erledigt",
  eingeklappt. Eine Abschnittszeile ist 48 dp hoch und klappt als Ganzes. Ein leerer Abschnitt bleibt sichtbar.
- **Es gibt keine eigene Einkaufsansicht.** Der Einkauf ist dieselbe Liste, in der Menge und Vermerk gesetzt sind und die
  Abschnitte Läden heißen.

### Ein Eintrag [neu: 2.5a, `TaskRow`]

- **Nur, was gesetzt ist.** Ein nackter Eintrag ist eine Zeile mit Haken und Titel (`bodyLarge`, 52 dp hoch).
- **Menge und Einheit** stehen vor dem Titel in derselben Schrift: "2 kg Mehl". So liest man es auf einem Zettel.
- **Zweite Zeile** (`bodySmall`) in fester Reihenfolge: Vermerk, Fälligkeit, Priorität, Schlagworte. Sie bricht um statt
  abzuschneiden. Erledigte Einträge behalten sie. Hat der Eintrag eine Erinnerung (ab 2.6), ersetzt die Glocke das Kalender-Symbol.
- **Fälligkeit** in Worten, solange sie kurz sind ("Heute", "Morgen, 08:00", Wochentag bis sechs Tage), sonst als Datum, in
  einem anderen Jahr mit Jahreszahl.
- **Überfällig** heißt es auch: eigenes Symbol, das Wort "Überfällig" und `error`.
- **Priorität** hat Zeichen, Wort und Farbe: doppelter Pfeil hoch, "Hoch" (Orange); Pfeil hoch, "Mittel" (Gelb); Pfeil
  runter, "Niedrig" (Blau). Die Farbe trägt nur das Zeichen. Rot bleibt Überfälligem vorbehalten, sonst sähen zwei
  verschiedene Dinge gleich aus.
- **Unteraufgaben** sind eingeklappt, rechts steht "1 von 3" als Knopf. Ein Tipp klappt sie eingerückt darunter auf, dort
  lassen sie sich abhaken [vorläufig 13]. Erledigte bleiben bei ihrer Aufgabe und wandern nicht nach unten. Der
  Core erlaubt Unteraufgaben von Unteraufgaben: Die Zahl zählt alle darunter, eingerückt wird höchstens zweimal (je 32 dp),
  damit auf 320 dp Platz für den Titel bleibt.
- **Tippflächen:** Der Haken hat 48 × 48 dp, der Rest der Zeile öffnet die Einzelheiten.
- **Wischen nach links** löscht sofort (`OrionSwipeRow`) [Bestand], ohne Frage, denn "Rückgängig" holt alles zurück.
  Unteraufgaben gehen mit, und die Snackbar sagt es: "Referat über Gezeiten und 3 Unteraufgaben gelöscht". Der Core verlangt das ausdrücklich
  (`with_subtasks`). Dasselbe gilt für Löschen in der Auswahl und in den Einzelheiten.
- **TalkBack** liest eine Zeile als einen Satz: "Vokabeln Unit 4, überfällig seit 18. Dezember, Priorität hoch, nicht
  erledigt". Aktionen an der Zeile selbst: Verschieben nach …, Löschen, Unteraufgaben zeigen.

### Abhaken

Der Haken wirkt sofort, der Titel wird durchgestrichen. Die Zeile bleibt zwei Sekunden stehen und gleitet dann zu "Erledigt"
[vorläufig 14]. Hakt die Person weiter ab, beginnen die zwei Sekunden für alle neu: Solange sie tippt, bewegt sich nichts.
Eine Snackbar mit "Rückgängig" fasst zusammen ("3 erledigt").

### Ordnen und auswählen

- Griffe zum Ziehen gibt es wie bei den Notizen nur bei "Manuell"; gezogen wird auch in einen anderen Abschnitt. Ziehen hat kein "Rückgängig", denn man sieht es und zieht zurück. TalkBack
  nimmt dafür "Verschieben nach …".
- Langes Drücken oder "⋮" beginnt die Auswahl, mit derselben Leiste wie bei den Notizen: Abhaken, Verschieben, Löschen.
- Eine Liste mit Einträgen wird erst nach einer Frage mit Anzahl gelöscht. Ein gelöschter Abschnitt löscht nichts: Seine
  Einträge rücken nach oben, und das Fenster sagt es vorher.
- Ist der Name einer Liste oder eines Abschnitts vergeben, steht das als Satz am Feld.
- Leer: `OrionEmptyState`, in der Übersicht "Noch keine Liste", in einer Liste "Hier ist noch nichts" über dem Feld.

### Sortieren

| Wonach | Zuerst | Umgekehrt |
|---|---|---|
| Manuell | keine Richtung | |
| Fällig | "Früheste zuerst" | "Späteste zuerst" |
| Priorität | "Wichtigste zuerst" | "Unwichtigste zuerst" |
| Titel | "A bis Z" | "Z bis A" |
| Erstellt | "Neueste zuerst" | "Älteste zuerst" |

Die mittlere Spalte gilt, wenn man neu wählt. Einträge ohne Fälligkeit oder Priorität stehen in beiden Richtungen am Ende, so
sortiert der Core. Die Wahl gilt für diese Liste, in jedem Abschnitt und bei Unteraufgaben. Die Abschnitte behalten ihre Reihenfolge.

### Hinzufügen

Das Feld sitzt fest unten und ersetzt den schwebenden Knopf. Beim Tippen steht darüber, **wohin** der Eintrag kommt; ein
Tipp darauf wechselt den Abschnitt. Vorgewählt ist der zuletzt benutzte. Enter und "+" legen an, das Feld wird leer und bleibt offen. Der
neue Eintrag scrollt ins Bild. Ohne Abschnitte in der Liste fehlt der Chip. Mehrere eingefügte Zeilen werden mehrere
Einträge, ein Schritt.

| 320 dp, 160 % Schrift | Neue Liste | Einzelheiten | Fällig | 320 dp, 160 % Schrift |
|---|---|---|---|---|
| ![](sketches/tasks-list-320dp-160pct-light.png) | ![](sketches/tasks-new-list-light.png) | ![](sketches/task-detail-light.png) | ![](sketches/task-due-light.png) | ![](sketches/task-detail-320dp-160pct-light.png) |
| ![](sketches/tasks-list-320dp-160pct-dark.png) | ![](sketches/tasks-new-list-dark.png) | ![](sketches/task-detail-dark.png) | ![](sketches/task-due-dark.png) | ![](sketches/task-detail-320dp-160pct-dark.png) |

Passt "1 von 3" nicht neben den Titel (Regel wie bei den Reitern: Breite unter 360 dp × Schriftfaktor), rückt es unter die
zweite Zeile.

## Suche [neu: 2.5a]

| Suche | dunkel | 320 dp, 160 % Schrift | dort dunkel |
|---|---|---|---|
| ![](sketches/tasks-search-light.png) | ![](sketches/tasks-search-dark.png) | ![](sketches/tasks-search-320dp-160pct-light.png) | ![](sketches/tasks-search-320dp-160pct-dark.png) |

Aufgaben lassen sich durchsuchen wie Notizen [vorläufig 15]. Es gelten die Regeln der [Notizen-Suche](notes-ui.md): Das Feld
ersetzt den Kopf, dieselben Hinweise bei kurzen Wörtern, ohne Treffer und bei mehr als 50. Anders ist:

- Gesucht wird immer in allen Listen, auch wenn die Suche in einer Liste beginnt: in Titel, Beschreibung und Vermerk.
- Ein Treffer zeigt Haken, Menge und Titel, die Fundstelle, wenn nicht alles im Titel steht, und die Liste mit ihrem Zeichen
  in ihrer Farbe. Fälligkeit und Priorität fehlen, dafür öffnet ein Tipp die Einzelheiten.
- Erledigtes wird mitgefunden, denn oft sucht man, ob etwas schon erledigt ist. Es ist durchgestrichen und steht an der
  Stelle, die der Core ihm gibt.
- Abhaken geht direkt im Treffer. Die Zeile bleibt dabei stehen, solange die Suche offen ist.

## Farben der Listen

Zehn Möglichkeiten: keine (Grau), Rot, Orange, Gelb, Grün, Türkis, Himmelblau, Blau, Violett, Pink. Gespeichert werden
`""`, `red`, `orange`, `yellow`, `green`, `teal`, `sky`, `blue`, `purple`, `pink`. Der Core prüft nur, ob ein Schlüssel aus
Kleinbuchstaben besteht; kennt die App einen nicht, zeigt sie Grau. Indigo fehlt, weil es in hell kaum von Blau zu unterscheiden ist.

- Die Töne kommen aus `orionTonal`, mit den Werten aus `OrionAccent`; Rot ist dort `0xFFEF4444`.
- **Die Farbe färbt nur Formen und Zeichen, nie Text.** Gemessen in der Standardpalette, Zeichen auf eigener Fläche: hell
  von 3,6 : 1 (Türkis) bis 8,1 : 1 (Violett), dunkel von 5,4 : 1 bis 6,9 : 1. Das reicht für Zeichen (3 : 1), in hell bei Gelb, Grün
  und Türkis aber nicht für Text (4,5 : 1).
- Bei der Auswahl steht der Name der Farbe dabei, die gewählte hat Ring und Haken. TalkBack liest den Namen.

## Einzelheiten [neu: 2.5b]

- **Eigene Seite.** Oben Haken und Titel (`headlineSmall`, umbrechend, direkt bearbeitbar), darunter eine Gruppe mit den
  gesetzten Feldern: Symbol, Feldname (`bodySmall`), Wert (`bodyLarge`). Liste und Abschnitt sind ein Feld ("Schule, Mathe").
- **Fälligkeit, Priorität und Liste** stehen immer da, auch leer ("Keine"). Andere leere Felder liegen hinter "Mehr", das sie
  aufzählt. Ist alles gesetzt, fehlt "Mehr".
- **Unteraufgaben** sind dieselben Zeilen wie in der Liste, darunter "Unteraufgabe" zum Hinzufügen.
- **Beschreibung** nutzt den Baustein der Notizen: ein Tipp öffnet das Bearbeiten mit der Leiste über der Tastatur.
- **Speichern** und "gleichzeitig geändert" wie bei den Notizen ([notes-ui.md](notes-ui.md)).
- **Fällig** öffnet unten ein Fenster: Heute, Morgen, Nächste Woche (der nächste Montag), Datum wählen, je mit dem Tag rechts, damit niemand
  rechnen muss. Darunter die Uhrzeit, gesperrt ohne Datum. "Ohne Fälligkeit" entfernt beides. Gilt die Uhrzeit in einer
  anderen Zeitzone, zeigt die Zeile beide Zeiten.
- **Ort** ist Name und Adresse als Text, ohne Karte.

## Was aus dem Core kommt

Offene Einträge liefert der Core schon, überfällige je Liste und je Eintrag (`overdue`) sowie die Suche
(`lists::hits`) liefert Paket 2.12 (core PR 52). Was
überfällig ist, hängt vom Jetzt und der Zeitzone ab, beides gibt die App mit. Die Zahlen je Abschnitt und je Aufgabe
zählt sie aus dem Inhalt der Liste.
