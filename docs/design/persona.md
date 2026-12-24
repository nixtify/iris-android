# Persönlichkeit (Einstellungen)

Teil der Design-Linie, ergänzt `docs/DESIGN.md`. Gilt für Paket 1.13c (Menü) und 1.21 (Import). Raster, Farben, Bewegung
und Zugänglichkeit stehen dort und werden hier nicht wiederholt. Markierungen wie dort; [vorläufig N] verweist auf die
Tabelle in Abschnitt 13. Die Bilder sind Compose-Renderings aus den echten Bausteinen der Einstellungen. Die Texte von
Iris und Tilvar stammen aus dem Entwurf von Paket 1.13a (core PR 49), Juno ist erfunden.

| Iris | ein Regler | sechs Regler, das Höchste |
|---|---|---|
| ![](sketches/persona-light.png) | ![](sketches/persona-one-light.png) | ![](sketches/persona-six-light.png) |
| ![](sketches/persona-dark.png) | ![](sketches/persona-one-dark.png) | ![](sketches/persona-six-dark.png) |

## Grundsatz

**Die App kennt keinen Regler.** Name, Stufen, Beschreibung und Standard kommen aus dem Charakter-Paket. Es gibt keine
Sonderform für einen bestimmten Regler, kein eigenes Symbol und keine eigene Farbe je Regler. Das Paket liefert nur
Wörter, die App das Aussehen: So sieht ein importierter Charakter aus wie ein mitgelieferter.

## Platz in der App

Eigene Kachel "Persönlichkeit" in der Gruppe des Assistenten, vor "Gedächtnis" [vorläufig 9]. `SettingsLook` mit Symbol
`Mood`, Form `Puffy` und dem Akzent `Fuchsia` (`0xFFD946EF`), weil alle zehn anderen vergeben sind. Der Ton der
Abschnittstitel hat damit gerechnet 8,7 : 1 in hell und 10,4 : 1 in dunkel (Standardpalette). Limette fiel aus: 3,9 : 1.
Untertitel: "Ton, Meinung und Anrede".

Die Seite ist eine normale Einstellungsseite (`SettingsScreenScaffold`), Abschnitte in dieser Reihenfolge:

1. **Hinweis**, nur wenn gerade kein Modell den Charakter liest, mit "Öffnen" zur Seite KI-Assistent. Die Regler bleiben
   bedienbar. Drei Fälle, jeder mit eigenem Satz: Die Online-KI ist aus ("Bis du sie einschaltest, ändert sich hier nichts
   am Ton."), sie ist noch nicht fertig eingerichtet, oder das gewählte Modell führt nur Gespräche (Lumo,
   Ende-zu-Ende-verschlüsselte, solche ohne Werkzeuge) und bekommt den Charakter darum nie.
2. **Charakter:** eine Zeile mit Anfangsbuchstabe, Name und Herkunft. Immer eine Zeile, egal wie viele es gibt.
3. **Regler:** eine Gruppe, ein Segment je Regler. Hat das Paket keine, fehlt der Abschnitt samt Titel.
4. **Anrede:** Du oder Sie (`SegmentedTabGroup`, volle Breite).
5. **Text ansehen** und **Zurücksetzen**.
6. Eine Zeile `bodySmall`: "Wirkt nur mit Online-KI und ab der nächsten Nachricht."

## Ein Regler [Bestand, `DialItem`]

- **Aufbau:** oben links der Name (`titleMedium`), rechts der Name der Stufe (`titleMedium`, `primary`), darunter der
  Schieber mit Rasten, darunter die Beschreibung der Stufe (`bodyMedium`, `onSurfaceVariant`). Innenabstand 16 × 12 dp.
- **Beispielsatz** [vorläufig 11]: 8 dp unter der Beschreibung steht, wie Iris auf dieser Stufe klingt (`example`, bis 120
  Zeichen). Er sitzt in einer kleinen Iris-Blase: `surfaceContainerHighest`, Ecken 16 dp und oben links 4 dp, innen 12 × 8 dp,
  `bodyMedium` in `onSurface`. Daran erkennt man ihn als Beispiel, ein Wort davor braucht es nicht. Antippen kann man ihn
  nicht. Hat eine Stufe keinen, fehlt die Blase. Lautet die Antwort auf Frage 11 nein, fällt nur sie weg.
- **Nur die gewählte Stufe hat einen Namen im Bild.** Beschriftungen unter jeder Raste passen bei fünf Stufen auf 320 dp
  nicht nebeneinander. Es steht nirgends eine Zahl und nie eine Prozentangabe.
- **Zwei bis fünf Stufen** sehen gleich aus, auch zwei: Ein Schalter hieße "an oder aus", eine Stufe ist aber keins
  von beiden.
- **Nichts springt beim Ziehen.** Beschreibung und Beispiel bekommen zusammen von Anfang an die Höhe, die die höchste Stufe
  braucht, auch wenn nur manche Stufen ein Beispiel haben. Sonst rutschen beim Ziehen alle Regler darunter. Die Lücke unter
  einer kurzen Stufe ist der Preis dafür.
- **Rückmeldung:** Name, Beschreibung und Beispiel wechseln beim Überfahren jeder Raste (Überblenden mit `fastEffectsSpec`),
  dazu ein Haptik-Tick (`SegmentTick`). Gespeichert wird beim Loslassen.
- **Große Schrift:** Passen Name und Stufe nicht nebeneinander, rückt die Stufe in die nächste
  Zeile. Es zählt die breiteste Stufe des Reglers, damit beim Ziehen nichts umbricht.
- **TalkBack:** Der Schieber meldet Name und Stufe ("Humor, Gern, Stufe 3 von 3"), nie Prozent. Nach einer Änderung sagt er
  zuerst die Beschreibung an, dann "Beispiel:" und den Satz. Wischen hoch und runter geht eine ganze Stufe weiter, die
  Pfeiltasten einer Tastatur auch.

**Null bis sechs Regler**, die Grenze des Laders (`personas/config.toml` im Core). Alle stehen offen untereinander, nichts
klappt ein und keine Zahl ändert den Aufbau. Texte an der Grenze (Name und Stufe 24, Beschreibung 100, Beispiel 120 Zeichen)
machen einen Regler auf 320 dp mit 160 % Schrift rund 600 dp hoch. Das ist lang, aber alles bleibt lesbar; gekürzt wird nichts.

| 320 dp, 160 % Schrift | dort Texte an der Grenze | Online-KI aus |
|---|---|---|
| ![](sketches/persona-320dp-160pct-light.png) | ![](sketches/persona-limits-320dp-160pct-light.png) | ![](sketches/persona-off-light.png) |
| ![](sketches/persona-320dp-160pct-dark.png) | ![](sketches/persona-limits-320dp-160pct-dark.png) | ![](sketches/persona-off-dark.png) |

## Charakter wechseln

| Auswahl | Text ansehen | Vor dem Übernehmen |
|---|---|---|
| ![](sketches/persona-choose-light.png) | ![](sketches/persona-text-light.png) | ![](sketches/persona-import-light.png) |
| ![](sketches/persona-choose-dark.png) | ![](sketches/persona-text-dark.png) | ![](sketches/persona-import-dark.png) |

- Ein Tipp auf die Zeile öffnet die Auswahl unten (`SettingsPickerSheet` mit `RadioSettingsItem`) [Bestand]. Ein Tipp
  wählt und schließt. Regler, Anrede und Text blenden zum neuen Charakter über; jeder merkt sich seine Stellungen.
- Der Anfangsbuchstabe sitzt in einer Form in `primaryContainer`. Bilder aus dem Paket zeigt die App nicht.
- Der Name des Charakters steht nur auf dieser Seite. Die App, der Kopf und das Aktivierungswort heißen weiter "Iris"
  [vorläufig 10].
- "Importieren" und "Vorlage kopieren" stehen unter der Liste. "Importieren" öffnet eine zweite Auswahl: "Datei wählen"
  oder "Aus der Zwischenablage einfügen". Steht dort nichts oder ist die Datei kein Text, sagt das eine Snackbar.
  Löschen: Wischen nach `SwipeToDelete` mit Frage, nur bei importierten, dazu die TalkBack-Aktion.

**Text ansehen** ist eine eigene Seite: ein Block je Teil, in der Reihenfolge, in der er ans Modell geht, mit dem Dienst im
Untertitel. Beschreibungen und Beispiele stehen hier nicht, sie gehen nicht ans Modell. Der Text ist markierbar, aber
nicht bearbeitbar. Unten steht, dass feste Regeln folgen, die für jeden Charakter gelten, und wie viele Token der Charakter
höchstens braucht.

**Tokenzahl:** Überall dieselbe, geschätzt vom Core für die längste Stufe jedes Reglers. Das ist die Zahl, die er gegen seine
Grenze prüft, und sie stimmt bei jeder Stellung. Darum steht "höchstens" davor.

**Zurücksetzen** wirkt sofort, ohne Frage, mit "Rückgängig" in der Snackbar. Die Unterzeile nennt vorher, was sich
ändert: bis zu zwei Einstellungen mit Namen, sonst die Anzahl. Steht alles auf Standard, ist die Zeile gesperrt und sagt das. Die Anrede
zählt mit.

**Vor dem Übernehmen** (`PersonaImportScreen`):

- Eine ganze Seite, kein Fenster unten, denn hier soll gelesen werden. Alle Stufen aller Regler stehen da, die
  Standardstufe ist benannt. Unter dem Text ans Modell steht klein "Nur im Menü:" mit Beschreibung und Beispiel, denn
  auch das ist fremder Text, der später in der App steht. Bringt der Charakter mehrere Sprachen mit, folgt je Sprache
  ein Abschnitt ("Der ganze Text · Englisch"), denn beim Wechsel der Handysprache spricht die andere. Nichts ist
  eingeklappt oder gekürzt: Was die Person nicht sieht, kann sie nicht beurteilen.
- Der Titel fragt "Juno übernehmen?" oder "Juno ersetzen?". Er darf bis zu drei Zeilen lang werden (`OrionPageHero`), sonst
  fehlt bei großer Schrift das Verb.
- Darf der Charakter auf einer Stufe etwas ablehnen, steht das unter dieser Stufe. Den Satz gibt die App vor, nicht der Text.
- Der Warnhinweis steht über dem Text. Unter dem Text steht, welche Regeln trotzdem gelten. Die Knöpfe kleben unten
  (`bottom` im `SettingsScreenScaffold`), "Abbrechen" links, "Übernehmen" rechts, je 56 dp; bei großer Schrift untereinander,
  "Übernehmen" oben.
- Beim Ersetzen steht je Block der alte Text durchgestrichen über dem neuen, mit den Zeichen aus `DESIGN.md`, Abschnitt 7.
  Fallen Stellungen auf Standard zurück, nennt eine Zeile über dem Text die Regler: "Tempo geht auf Standard zurück, weil
  sich die Stufen geändert haben."
- Fehler ersetzen den Text durch eine Liste ("Noch nicht fertig"): je Zeile Regler, Stufe und ein Satz, was nicht stimmt,
  alle auf einmal, höchstens 20. "Kopieren" steht darunter, "Übernehmen" fehlt.
- Danach meldet eine Snackbar "Juno ist übernommen" mit "Jetzt verwenden".

## Besondere Zustände

Hinweise auf der Seite sehen aus wie der zur Online-KI: Fläche in `secondaryContainer`, Symbol, Satz, höchstens ein Knopf.
Sie stehen über "Charakter". Ab 130 % Schrift steht der Knopf unter dem Satz, damit der Satz die Breite behält.

| Zustand | Was die Seite zeigt | Paket |
|---|---|---|
| Eine Stufe ist nach einem Update weg (`persona_fallback`) | "Humor steht wieder auf Standard, weil es die gewählte Stufe nicht mehr gibt." mit "OK". Danach kommt der Hinweis nicht wieder. | 1.13c |
| Ein Regler oder der gewählte Charakter ist nach einem Update weg | Ebenso, mit eigenem Satz: "Den Regler „Tempo“ gibt es nicht mehr." oder "„Juno“ gibt es nicht mehr. Jetzt spricht Iris." | 1.13c |
| Der Core liefert keinen Charakter | "Die Charaktere lassen sich auf diesem Gerät nicht laden." ohne Knopf, sonst ist die Seite leer. | 1.13c |
| Ein importierter Charakter lädt nicht mehr | "Juno lässt sich nicht laden. Bis dahin spricht Iris." mit "Ansehen" zur Fehlerliste. In der Auswahl ist die Zeile gesperrt und sagt "Lässt sich nicht laden"; Löschen und Ersetzen gehen weiter. | 1.21 |
| Der aktive Charakter wird gelöscht | Die Frage sagt es vorher: "Juno löschen? Danach spricht wieder Iris." | 1.21 |
| 20 Charaktere sind importiert | Unter "Importieren" steht "20 von 20 importiert". Die Zeile bleibt offen, weil Ersetzen weiter geht. Ist der Text ein neuer Charakter, steht in der Vorschau "Lösch zuerst einen Charakter, um Platz zu schaffen." statt "Übernehmen". | 1.21 |

## Wörter

"Persönlichkeit" (Seite), "Charakter" (wer spricht), "Regler", "Stufe". Englisch "Personality", "Character", "Slider",
"Step". Schlüssel beginnen mit `persona_`. In der UI stehen nie "Persona", "Paket", "Pack" oder "Dial".
