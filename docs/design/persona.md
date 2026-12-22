# Persönlichkeit (Einstellungen)

Teil der Design-Linie, ergänzt `docs/DESIGN.md`. Gilt für Paket 1.13c (Menü) und 1.21 (Import). Raster, Farben, Bewegung
und Zugänglichkeit stehen dort und werden hier nicht wiederholt. Markierungen wie dort; [vorläufig N] verweist auf die
Tabelle in Abschnitt 13. Die Bilder sind Compose-Renderings aus den echten Bausteinen der Einstellungen. Alle Charaktere,
Regler und Texte sind erfunden, auch die von Iris: Die echten schreibt Paket 1.13a.

| Iris | ein Regler | acht Regler |
|---|---|---|
| ![](sketches/persona-light.png) | ![](sketches/persona-one-light.png) | ![](sketches/persona-eight-light.png) |
| ![](sketches/persona-dark.png) | ![](sketches/persona-one-dark.png) | ![](sketches/persona-eight-dark.png) |

## Grundsatz

**Die App kennt keinen Regler.** Name, Stufen, Beschreibung und Standard kommen aus dem Charakter-Paket. Es gibt keine
Sonderform für einen bestimmten Regler, kein eigenes Symbol und keine eigene Farbe je Regler. Das Paket liefert nur
Wörter, die App das Aussehen: So sieht ein importierter Charakter aus wie ein mitgelieferter.

## Platz in der App

Eigene Kachel "Persönlichkeit" in der Gruppe des Assistenten, vor "Gedächtnis" [vorläufig 9]. `SettingsLook` mit Symbol
`Mood`, Form `Puffy` und einem neuen Akzent `Fuchsia` (`0xFFD946EF`), weil alle zehn Akzente vergeben sind. Der Ton der
Abschnittstitel hat damit gerechnet 8,7 : 1 in hell und 10,4 : 1 in dunkel (Standardpalette). Limette fiel aus: 3,9 : 1.
Untertitel: "Ton, Meinung und Anrede".

Die Seite ist eine normale Einstellungsseite (`SettingsScreenScaffold`), Abschnitte in dieser Reihenfolge:

1. **Hinweis**, nur wenn die Online-KI aus ist: "Die Online-KI ist aus. Bis du sie einschaltest, ändert sich hier nichts am
   Ton." mit "Öffnen" zur Seite KI-Assistent. Die Regler bleiben bedienbar.
2. **Charakter:** eine Zeile mit Anfangsbuchstabe, Name und Herkunft. Immer eine Zeile, egal wie viele es gibt.
3. **Regler:** eine Gruppe, ein Segment je Regler. Hat das Paket keine, fehlt der Abschnitt samt Titel.
4. **Anrede:** Du oder Sie (`SegmentedTabGroup`, volle Breite).
5. **Text ansehen** und **Zurücksetzen**.
6. Eine Zeile `bodySmall`: "Wirkt nur mit Online-KI und ab der nächsten Nachricht."

## Ein Regler [neu: 1.13c, `DialItem`]

- **Aufbau:** oben links der Name (`titleMedium`), rechts der Name der Stufe (`titleMedium`, `primary`), darunter der
  Schieber mit Rasten, darunter die Beschreibung der Stufe (`bodyMedium`, `onSurfaceVariant`). Innenabstand 16 × 12 dp.
  Der Aufbau ist der des Reglers "KI-Einsatz" (`AiLevelSlider`) [Bestand]; beide nutzen danach denselben Baustein.
- **Nur die gewählte Stufe hat einen Namen im Bild.** Beschriftungen unter jeder Raste passen bei fünf Stufen auf 320 dp
  nicht nebeneinander. Es steht nirgends eine Zahl und nie eine Prozentangabe.
- **Zwei bis fünf Stufen** sehen gleich aus, auch zwei: Ein Schalter hieße "an oder aus", eine Stufe ist aber keins
  von beiden.
- **Nichts springt beim Ziehen.** Die Beschreibung bekommt von Anfang an die Höhe der längsten Stufe. Sonst rutschen beim
  Ziehen alle Regler darunter.
- **Rückmeldung:** Name und Beschreibung wechseln beim Überfahren jeder Raste (Überblenden mit `fastEffectsSpec`),
  dazu ein Haptik-Tick (`SegmentTick`). Gespeichert wird beim Loslassen.
- **Große Schrift:** Passen Name und Stufe nicht nebeneinander, rückt die Stufe in die nächste Zeile (`FlowRow`).
- **TalkBack:** Der Schieber meldet Name und Stufe ("Humor, Gern, Stufe 3 von 3"), nie Prozent; die Beschreibung wird nach
  einer Änderung angesagt. Wischen hoch und runter geht eine Stufe weiter.

**Ein bis acht Regler.** Alle stehen offen untereinander, nichts klappt ein und keine Zahl ändert den Aufbau. Mit einem
passt die Seite auf einen Bildschirm, mit acht sind es gut zwei Bildschirmhöhen. Der Lader erlaubt heute höchstens sechs
(1.13a); das Aussehen setzt keine eigene Grenze.

| 320 dp, 160 % Schrift | Online-KI aus |
|---|---|
| ![](sketches/persona-320dp-160pct-light.png) | ![](sketches/persona-off-light.png) |
| ![](sketches/persona-320dp-160pct-dark.png) | ![](sketches/persona-off-dark.png) |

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
- "Importieren" und "Vorlage kopieren" stehen unter der Liste [neu: 1.21]. Löschen: Wischen nach `SwipeToDelete` mit
  Frage, nur bei importierten, dazu die TalkBack-Aktion.

**Text ansehen** ist eine eigene Seite: ein Block je Teil, in der Reihenfolge, in der er ans Modell geht, mit Dienst und
geschätzten Token im Untertitel. Der Text ist markierbar, aber nicht bearbeitbar. Unten steht, dass feste Regeln folgen,
die für jeden Charakter gelten.

**Zurücksetzen** wirkt sofort, ohne Frage, mit "Rückgängig" in der Snackbar. Die Unterzeile nennt vorher, was sich
ändert: bis zu zwei Regler mit Namen, sonst die Anzahl. Steht alles auf Standard, ist die Zeile gesperrt und sagt das. Die Anrede
zählt mit.

**Vor dem Übernehmen** [neu: 1.21]:

- Eine ganze Seite, kein Fenster unten, denn hier soll gelesen werden. Alle Stufen aller Regler stehen da, die
  Standardstufe ist benannt. Nichts ist eingeklappt oder gekürzt: Was die Person nicht sieht, kann sie nicht beurteilen.
- Der Warnhinweis steht über dem Text. Die Knöpfe kleben unten, "Abbrechen" links, "Übernehmen" rechts, je 56 dp.
- Beim Ersetzen steht je Block der alte Text durchgestrichen über dem neuen, mit den Zeichen aus `DESIGN.md`, Abschnitt 7.
- Fehler ersetzen den Text durch eine Liste: je Zeile Regler, Stufe und ein Satz, was nicht stimmt. "Kopieren" steht
  darunter, "Übernehmen" fehlt.
- Danach meldet eine Snackbar "Juno ist übernommen" mit "Jetzt verwenden".

## Wörter

"Persönlichkeit" (Seite), "Charakter" (wer spricht), "Regler", "Stufe". Englisch "Personality", "Character", "Slider",
"Step". Schlüssel beginnen mit `persona_`. In der UI stehen nie "Persona", "Paket", "Pack" oder "Dial".

## Beispielsatz je Stufe

Offen [vorläufig 11]: Das Paket könnte je Stufe einen kurzen Beispielsatz mitbringen, der unter der Beschreibung steht. Er
ist fester Text aus dem Paket, also ohne Modell und ohne Kosten, und geht nicht ans Modell. Dafür braucht 1.13a ein Feld
`example`. In den Skizzen fehlt er, weil das Format ihn noch nicht kennt.
