# Design-Linie der Iris-App

Stand 21.12.2026 (Paket J0). Gilt für alle UI-Pakete: J1 Messenger-Layout, J2 einklappender Kopf, J3 Menüs,
0.5 Vorschau-Panel, 0.6 Streaming, J4 Heute, J5 Einrichtung, J6b Verlauf, 2.2 Diff, 2.3 und 2.5 Notizen und Aufgaben,
2.10 Ansichten aus dem Chat. Ein Paket verweist auf diese Datei und weicht nur mit Begründung im PR davon ab.

**Grundsatz:** Kein neues Design, sondern das vorhandene weitergedacht. Material 3 Expressive aus der AniSync-Hülle,
die Orion-Bausteine (`docs/ORION_UI.md`), Farben nur aus dem Theme. Was neu ist, schafft Platz: Der Kopf klappt ein,
Menüs werden flacher, Vorschauen öffnen sich im Chat statt darüber.

Markierungen: **[Bestand]** gibt es schon im Code, **[neu: Paket]** entsteht in diesem Paket, **[offen]** entscheidet
die Person (Liste am Ende). Bilder: `docs/design/now/` (heutiger Stand) und `docs/design/sketches/` (Skizzen), beide
hell und dunkel, mit erfundenen Daten. Die Skizzen sind Compose-Renderings aus dem echten Theme und, wo es sie gibt,
den echten Komponenten (Blasen, Eingabeleiste, Wetterhintergrund, Terminkarte); was neu ist, ist ein Prototyp und
noch kein App-Code. Weil die Blasen echt sind, zeigen die Skizzen noch die heutigen Ecken, nicht die Gruppen-Ecken aus
Abschnitt 4. Der Prototyp liegt nach der Vorgabe von J0 nicht im Repository; die Bilder sind Robolectric-Renderings
wie die übrigen UI-Bilder (`-Piris.uiTests=true`). Der heutige Startbildschirm in `now/home-*` ist aus den echten
Bausteinen so zusammengesetzt, wie `HomeScreen.kt` sie anordnet (ohne ViewModel).

## 1. Heutiger Stand

| Hell | Dunkel |
|---|---|
| ![Chat heute, hell](design/now/home-light.png) | ![Chat heute, dunkel](design/now/home-dark.png) |

- Kopfleiste fest (`CollapsingTopBarScaffold` mit `pinnedTitle = true`): Titel "Iris", zwei Menüknöpfe
  (Erinnerungen & Timer, Listen & Notizen), Einstellungen. Sie klappt auf dem Chat nicht ein.
- Die "Mein Tag"-Karte (`cards/GlanceCard.kt`) ist das älteste Element des Chats und scrollt mit ihm weg.
- Blasen: Person rechts, Iris links (`ChatBubble.kt`), das Messenger-Layout steht also schon. Alle Elemente haben
  denselben Abstand von 8 dp, Gruppen gibt es nicht.
- Schwebende Eingabeleiste und Mikrofon (`IrisFloating.kt`), Verlauf mit Folgen der neuesten Zeile (`ChatFollow.kt`).
- Weiße Schrift liegt in "Mein Tag" direkt auf den hellen Wolken des Hintergrunds (im Bild oben: Datum und Ort). Das
  ist schwer lesbar; J4 hält die Wolken aus der Textzone oder legt einen Schleier hinter den Text und prüft den
  Kontrast im Test.
- Menüs sind Vollbildseiten mit Orion-Kopf und zwei Tabs (`LocalLibraryScreen.kt`, `LibraryPages.kt`):

| Erinnerungen hell | Erinnerungen dunkel | Listen hell | Listen dunkel |
|---|---|---|---|
| ![](design/now/library-reminders-light.png) | ![](design/now/library-reminders-dark.png) | ![](design/now/library-lists-light.png) | ![](design/now/library-lists-dark.png) |

## 2. Begriffe

Ein Ding, ein Wort, in Code, String-Ressourcen und Gesprächen gleich. Neue String-Schlüssel beginnen mit dem
Präfix der Spalte "Schlüssel".

| Deutsch (UI) | Englisch (UI) | Schlüssel | Was es ist |
|---|---|---|---|
| Heute | Today | `today_` | Der Kopfbereich mit dem Tagesüberblick, aufgeklappt oder als Leiste. Ersetzt "Mein Tag"/Glance. Intern auch "Briefing", in der UI nie. |
| Kopfleiste | Top bar | `bar_` | Der eingeklappte Kopf: 64 dp, eine Zeile Heute, Menüs, Einstellungen. |
| Chat | Chat | `chat_` | Der Verlauf auf dem Startbildschirm. |
| Thema | Topic | `topic_` | Ein gespeicherter Gesprächsfaden, der sich mit Kontext fortsetzen lässt (J6). Nicht dasselbe wie die Themen-Dateien des Gedächtnisses, siehe [offen 5]. |
| Blase | Bubble | `chat_bubble_` | Eine Nachricht der Person (rechts) oder von Iris (links). |
| Karte | Card | `card_` | Daten aus einem Werkzeug, auf der Iris-Seite (`ChatCard`). Wird aus Daten gebaut, nie aus dem Antworttext. |
| Schritt | Step | `step_` | Zeile für ein laufendes oder fertiges Werkzeug (`step`-Ereignis). Ein Zustand, kein Satz. |
| Zwischensatz | Interim message | `chat_` | Ein `say` des Modells während der Arbeit. Sieht aus wie jede Iris-Blase. |
| Hinweis | Notice | `notice_` | Kleine Zeile im Chat, etwa "Gemerkt: …" mit Rückgängig (Roadmap E2). |
| Vorschau | Preview | `preview_` | Das Panel unten, das eine Änderung zur Bestätigung zeigt oder eine Ansicht öffnet. |
| Änderungen | Changes | `diff_` | Die Diff-Liste in der Vorschau: neu, entfernt, geändert, verschoben. |
| Eingabeleiste | Input bar | `home_` (Bestand) | Textfeld und Mikrofon unten. |
| Erinnerungen & Timer, Listen & Notizen | Reminders & timers, Lists & notes | `library_` (Bestand) | Die zwei Menüs. Mit Paket 2.4 heißt das zweite "Aufgaben & Notizen" [offen 4]. |

Verboten in der UI: "Session", "Prompt", "Tool", "Briefing", "Glance", "Canvas". Das sind Wörter für Entwickler.

## 3. Raster, Formen, Höhen

**Raster 4 dp.** Neue Abstände sind Vielfache von 4. Der Bestand hat Ausnahmen (Blase innen 18 × 12 dp, `OrionCard`
12 × 10 dp, `GlanceCard` 22 dp, `OrionBento` 18 dp, Blasen-Ecke 6 dp); sie bleiben, bis ihr Baustein ohnehin
umgebaut wird.

| Wert | Verwendung | Quelle |
|---|---|---|
| 16 dp | Bildschirmrand links und rechts, Abstand zwischen Gruppen im Chat | `FloatingEdge`, Liste in `HomeScreen.kt` |
| 12 dp | Innenabstand von Leisten und neuen Karten, Abstand Eingabeleiste–Mikrofon | `FloatingControls` |
| 8 dp | Abstand zwischen Abschnitten in einer Karte, zwischen Chips | `OrionCard` |
| 4 dp | Abstand innerhalb einer Gruppe im Chat [neu: J1] | |
| 2 dp | Fuge zwischen segmentierten Zeilen | `OrionGroupItem` |

**Ecken** (Theme: `AppShapes`, `ExpressiveShapes`):

| Radius | Wofür |
|---|---|
| 32 dp | Heute-Wetterfläche (`GlanceCard`) |
| 28 dp | Vorschau-Panel, Einstellungskacheln, Eingabeleiste (`cornerRadius = 28f`) |
| 24 dp | Blasen (außen), Karten (`OrionCard`) |
| 20 / 4 dp | Segmentierte Listen: außen 20, innen 4 (`OrionGroupItem`) |
| 14 dp | Kacheln in Karten und Zeilen in Heute (`CardTile`) |
| 8 dp | Chips, Marken wie "Fällt aus", Diff-Zähler |
| 6 dp | Innere Blasen-Ecke auf der Seite des Sprechers |

**Höhen:**

| Element | Höhe | Quelle |
|---|---|---|
| Kopfleiste (eingeklappt) | 64 dp + Statusleiste | `minTopBarHeight` in `CollapsingTopBarScaffold.kt` |
| Heute (aufgeklappt) | nach Inhalt, höchstens 50 % der Fensterhöhe [neu: J2] | |
| Eingabeleiste einzeilig / Mikrofon | 60 dp / 68 dp, gemeinsame Unterkante | `IrisFloating.kt` |
| Schwebender Bereich unten | 88 dp + Einsatz von Navigationsleiste oder Tastatur | `FloatingControlsHeight` |
| Vorschau als Streifen | 64 dp [neu: 0.5] | |
| Knöpfe "Bestätigen"/"Abbrechen" | 56 dp (`ButtonDefaults.MediumContainerHeight`) | `OrionCtaButton` |
| Zeilen in Listen, Heute, Diff | mindestens 48 dp | |
| Schritt-Zeile, Trenner | mindestens 32 dp (nicht antippbar) | |

**Tippflächen mindestens 48 × 48 dp.** M3-Knöpfe sorgen dafür selbst
(`minimumInteractiveComponentSize`), auch wenn sie kleiner gezeichnet sind wie der 40-dp-Senden-Knopf. Eigene
klickbare Flächen (`Modifier.clickable`, `orionSpringClick`) brauchen `heightIn(min = 48.dp)`.

**Schrift** kommt aus `MaterialTheme.typography` (Rollen, die der Nutzer in Einstellungen › Aussehen anpassen kann):
Blasen `bodyLarge`, Kartentitel `titleSmallEmphasized`, Abschnitte `titleSmallEmphasized` in `primary`,
Nebenangaben `labelMedium`/`labelLarge` in `onSurfaceVariant`, Uhrzeiten mit `fontFeatureSettings = "tnum"`.
`GlanceCard` setzt heute feste `sp`-Werte; neuer Code tut das nicht.

**Farben** kommen aus dem Farbschema (dynamisch, eigene Palette, AMOLED). Feste Farbtöne nur über `orionTonal(accent)`,
das in hell und dunkel ein lesbares Paar ergibt. Jede neue Fläche wird in hell, dunkel und AMOLED angesehen.

## 4. Chat

![Chat, hell](design/sketches/chat-light.png) ![Chat, dunkel](design/sketches/chat-dark.png)

**Seiten.** Person rechts in `primaryContainer`, Iris links in `surfaceContainerHigh` [Bestand, `ChatBubble`].
Kein Avatar, kein Name über der Blase.

**Breite.** Eine Blase lässt auf der Gegenseite 48 dp frei [Bestand]. Auf 320 dp sind das 320 − 2 × 16 − 48 = 240 dp
Blasenbreite. Auf breiten Fenstern höchstens 560 dp [neu: J1], damit Zeilen lesbar bleiben.

**Gruppen** [neu: J1]. Aufeinanderfolgende Elemente desselben Sprechers bilden eine Gruppe: 4 dp Abstand innen,
16 dp zwischen Gruppen. Auf der Seite des Sprechers sind die inneren Ecken 6 dp, die äußeren 24 dp; so hat nur die
letzte Blase der Gruppe den "Schwanz" unten. Das ist derselbe Rhythmus wie `OrionGroupItem` (außen groß, innen
klein). Uhrzeiten stehen nicht an jeder Blase, sondern im Trenner und in der Beschreibung für TalkBack.

**Karten** gehören zur Iris-Gruppe: 4 dp unter der Blase, linksbündig, volle Breite des Inhalts (sie brauchen den
Platz auf 320 dp) [offen 2]. Rahmen ist `OrionCard` [Bestand]; eine Karte, die etwas öffnen kann, öffnet es in der
Vorschau (Abschnitt 6), nicht als Vollbild.

**Reihenfolge eines Zugs** (Ereignisse nach Roadmap B, Paket 1.9):

1. Person-Blase erscheint sofort (Eintritt `OrionMessageEntrance`, Ursprung rechts unten) [Bestand].
2. Solange nichts vom Modell da ist: drei Punkte in einer Iris-Blase (`WorkingBubble`) [Bestand].
3. `say` → Iris-Blase. Zwischensätze sind normale Iris-Blasen derselben Gruppe, kein eigener Stil. Sätze, die
   schneller als etwa 2 s aufeinander folgen, verschmelzen zu einer Blase (Roadmap B2) [neu: 1.9].
4. `step` → **Schritt-Zeile** unter der letzten Blase: 16-dp-Symbol (Kreis läuft, Haken fertig, Ausrufezeichen
   Fehler), Bezeichnung in `labelLarge`/`onSurfaceVariant`, 12 dp eingerückt, keine Fläche. Die Bezeichnung ist ein
   Zustand ("Stundenplan gelesen"), kein Satz, und kommt aus den Sprachdaten des Moduls, nicht aus Kotlin
   [neu: 1.9, Feld in `modules/<id>/lang/`]. Mehr als drei fertige Schritte fallen zu einer Zeile "4 Schritte"
   zusammen, die sich aufklappen lässt. Das ersetzt die Beschriftung in `WorkingBubble`.
5. Karte(n), dann die Antwort als letzte Iris-Blase der Gruppe.
6. `ask` mit Auswahl → Iris-Blase plus Chips darunter (Höhe 48 dp Tippfläche). `confirm` → Vorschau (Abschnitt 6).
7. Hinweise (etwa "Gemerkt: …", Rückgängig) als 48-dp-Zeile in `surfaceContainer`, Ecken 16 dp, am Ende der Gruppe
   [neu: Paket zu Roadmap E2].

**Streaming ohne Springen** [neu: 0.6]. Die Liste ist von unten aufgebaut (`reverseLayout`, neueste Zeile Index 0)
[Bestand]. Die wachsende Blase wächst nach oben und schiebt Älteres weg, solange die Person der neuesten Zeile folgt
(`followNewest`). Hat sie hochgescrollt, bleibt ihr Ausschnitt stehen und der Knopf "Zur neuesten Nachricht" erscheint
[Bestand]. Regeln: Text wird angehängt, wie er kommt; kein `animateContentSize` an der wachsenden Blase (es hinkt
hinterher und lässt die Liste nachfedern); die Schreibmaschinen-Animation (`ChatBubble(reveal = true)`) gilt nur für
Antworten, die nicht gestreamt wurden, nie für beides zugleich. Markdown in Blasen (fett, kursiv, Listen) rendert
derselbe Baustein wie der Notiz-Editor aus 2.3; bis dahin bleibt Text Text.

**Trenner** [neu: J6b]: 32 dp, Linie in `outlineVariant`, Text `labelMedium` mittig: "Gestern, 18:20 · Einkauf".
Er steht über dem ersten Element eines Themas oder eines anderen Tages.

## 5. Kopfbereich: Heute und Kopfleiste

| Aufgeklappt | Eingeklappt |
|---|---|
| ![](design/sketches/header-expanded-light.png) | ![](design/sketches/header-collapsed-light.png) |
| ![](design/sketches/header-expanded-dark.png) | ![](design/sketches/header-collapsed-dark.png) |

**Aufgeklappt** (Heute, [neu: J2 Hülle, J4 Inhalt]): Zeile mit "Iris", Menüs und Einstellungen; darunter die
Wetterfläche aus `GlanceCard` (Verlauf `skyColors`, bewegter `WeatherBackdrop`, 32 dp) [Bestand]; darunter
"Als Nächstes" mit höchstens drei Zeilen (Stunde, Termin, fällige Aufgabe, laufender Timer, je nachdem, was zuerst
kommt) und "Ganzer Tag", das den ganzen Tag in der Vorschau öffnet. Höchstens 50 % der Fensterhöhe, damit der Chat
nie verschwindet.

**Eingeklappt** (Kopfleiste, 64 dp): Wettersymbol, Temperatur, das nächste Ereignis in einer Zeile (abgeschnitten mit
"…"), rechts die zwei Menüs und Einstellungen. Ein Tipp auf die Zeile klappt auf. Der Name "Iris" steht nur im
aufgeklappten Kopf [offen 1].

**Kopplung an den Scroll.** Eingeklappt wird nur durch Scrollen oder durch Inhalt, nie nach Zeit:

- Wischt die Person den Chat nach oben (zu Neuerem), schrumpft zuerst der Kopf, dann scrollt die Liste. Nach unten
  (zu Älterem) scrollt zuerst die Liste; erst wenn sie am Anfang des aktuellen Themas ist, wächst der Kopf. Das ist
  genau die Logik von `CollapsingTopBarScaffold` (Nested Scroll, Höhe synchron im `onPreScroll`) [Bestand]; J2 nutzt
  sie für den Chat statt `pinnedTitle`.
- Wenn eine neue Zeile nicht mehr in den freien Platz passt und die Person der neuesten Zeile folgt, schrumpft der Kopf
  um genau den fehlenden Platz, mit derselben Feder wie das Folgen. So wird der Kopf "kleiner, wenn mehr Einträge da
  sind", ohne Zeitgeber.
- Nach dem Loslassen rastet der Kopf auf ganz offen oder ganz zu ein (Feder `StiffnessMedium`) [Bestand]. Zwischenhöhen
  gibt es nur während der Geste.
- Zieht die Person bei ganz offenem Kopf weiter nach unten, beginnt die Zieh-Geste für ältere Nachrichten
  (Abschnitt 10). Kopf zuerst, Geste danach; beides nie gleichzeitig.

Inhalt beim Einklappen: Die Wetterfläche schrumpft und blendet aus (Alpha über `collapseFraction`), Temperatur und
nächstes Ereignis wandern in die Leiste. Kein Element springt: Jede Größe ist eine Funktion der Kopfhöhe.

**Menüs** [neu: J3]. Erinnerungen & Timer sowie Listen & Notizen bleiben zwei Einträge, weil es zwei Denkweisen sind
(Zeit gegen Inhalt) [offen 4]. Platz sparen J3 so: Der Orion-Seitenkopf (`OrionPageHero`, heute rund 260 dp bis zu den Tabs, Bild `library-lists-*`) klappt
mit demselben Verhalten zu einer 64-dp-Leiste ein; die Tabs sitzen als verbundene `ToggleButton`s im `belowBar`-Platz
(48 dp) unter der Leiste und bleiben stehen; der Schnell-Timer (`TimerLaunchPad`) wird zu einer Chip-Zeile mit den
Standardlängen. J3 nennt die Höhe bis zum ersten Eintrag vorher und nachher.

## 6. Vorschau-Panel

| Teilhöhe | Teilhöhe dunkel | Streifen mit Tastatur |
|---|---|---|
| ![](design/sketches/panel-light.png) | ![](design/sketches/panel-dark.png) | ![](design/sketches/panel-minimized-light.png) |

**Neuer Baustein** [neu: 0.5]: `PreviewPanel` unter `presentation/components/`. `AppModalBottomSheet` passt nicht: Es
ist modal, legt einen Scrim über den Chat und nimmt der Eingabeleiste den Fokus. Das Panel ist nicht modal und liegt im
Layout zwischen Chat und Eingabeleiste: oben Kopfleiste, darunter der Chat (wird kürzer, bleibt scrollbar), dann das
Panel, unten die Eingabeleiste. Die Höhen hängen an `AnchoredDraggableState`.

**Zustände:**

| Zustand | Höhe | Wann |
|---|---|---|
| Streifen | 64 dp: Symbol, Titel, Zähler (+2 −1 ~1 ↕3), ✕ und ✓ | offene Tastatur; Fensterhöhe unter 600 dp; auf Wunsch per Ziehen |
| Teilhöhe | 55 % des Platzes zwischen Kopfleiste und Eingabeleiste | Standard beim Öffnen |
| Groß | bis 96 dp unter die Kopfleiste (zwei Chat-Zeilen bleiben sichtbar) | per Ziehen oder TalkBack-Aktion |

Öffnet die Tastatur, geht das Panel in den Streifen und kehrt beim Schließen in seinen vorigen Zustand zurück.
Der Chat bleibt in jedem Zustand sichtbar.

**Aufbau** (von oben): Griff (32 × 4 dp in einer 24 dp hohen, ziehbaren Fläche; mit der Titelzeile zusammen mindestens
48 dp), Titelzeile (Symbol, Titel `titleMediumEmphasized`, Unterzeile "Vorschau, noch nichts geändert"),
Zähler-Chips, Inhalt (scrollt für sich), Knopfzeile. Die Knopfzeile klebt unten im Panel und wird zuerst gemessen; der Inhalt bekommt nur den Rest, die Knöpfe
werden nie verdrängt. "Abbrechen" (umrandet, ✕) links, "Bestätigen" (gefüllt, ✓) rechts, je die halbe Breite, 56 dp.
Ecken 28 dp, Fläche `surfaceContainerLow`, leichte Erhebung; das Panel hält 16 dp Abstand zum Rand wie die
Eingabeleiste.

**Bestätigen per Satz.** Was die Person bei offenem Panel tippt oder sagt, wird eine normale Person-Blase. Was der Satz
bedeutet (ja, nein, oder eine Änderung wie "lass den Ordner Mathe weg"), entscheidet der Core aus dem Gespräch, nicht
Kotlin per Textvergleich. Das Panel zeigt nur das Ergebnis: Bestätigt → der ✓-Knopf füllt sich kurz, das Panel
schließt, im Chat bleibt ein Schritt "Notizen neu geordnet" mit Rückgängig. Abgebrochen → Panel schließt, Schritt
"Abgebrochen". Geändert → das Panel bleibt offen und zeigt die neue Fassung; die Zähler blenden über.

Ein Satz bei offener Vorschau ist deshalb die Antwort auf die wartende Bestätigung, kein neuer Zug: `Agent::start`
verwirft eine wartende Bestätigung, ihre Aktion liefe dann nie. Heute kennt `Agent::confirm` nur ja oder nein; wie ein
Satz dorthin kommt und wie eine Änderung als neue Fassung zurückkommt, legen 0.5 und 2.2 im Core fest. Verfällt eine
Vorschau trotzdem (App geschlossen, Thema gewechselt), schließt das Panel mit dem Schritt "Nicht ausgeführt".

**Ansichten aus dem Chat** [neu: 2.10]. Dasselbe Panel zeigt eine Notiz, eine Liste, den Kalender oder den ganzen Tag
(Heute). Statt ✓/✕ hat es dann "Schließen" und "In der App öffnen" (Vollbild). Es gibt nur ein Panel zur Zeit; eine
neue Vorschau ersetzt die Ansicht.

**Kleiner Bildschirm.** Die erste Skizze auf 320 × 640 dp mit 160 % Schrift ging schief: Titel, Unterzeile und
Zähler-Chips füllten die ganze Teilhöhe, keine Diff-Zeile und keine Knöpfe waren zu sehen, und halb breite Knöpfe
schnitten die Wörter ab ("Ab", "Bes"). Daraus folgen diese Regeln, die das Bild unten erfüllt:

- Unter 360 dp Breite oder ab 130 % Schrift ist das Panel kompakt: keine Unterzeile, statt der Chips eine Zeile
  "+2 −1 ~1 ↕3", "Abbrechen" als 56-dp-Symbolknopf mit Beschreibung, "Bestätigen" ohne Symbol in der restlichen Breite.
- Die Teilhöhe muss Titel, mindestens zwei Diff-Zeilen und die Knopfzeile zeigen. Passt das nicht, öffnet das Panel
  groß; passt auch das nicht (Tastatur offen), als Streifen.
- Diff-Zeilen brechen um, statt abzuschneiden; der Einzug je Ebene sinkt im kompakten Panel auf 12 dp (im Bild noch
  20 dp; prüft 2.2).

![Panel 320 dp, 160 % Schrift](design/sketches/panel-320dp-160pct-light.png)

## 7. Änderungen (Diff)

Der Core liefert den Diff als Daten (Paket 2.2), die App zeichnet ihn. Jede Änderung trägt **Zeichen, Farbe und
Wort** zusammen, nie Farbe allein (WCAG 1.4.1, Farbsehschwäche):

| Art | Zeichen | Fläche / Schrift | Zusatz |
|---|---|---|---|
| neu | `+` | `orionTonal(OrionAccent.Green)` | |
| entfernt | `−` (U+2212) | `errorContainer` / `onErrorContainer` | Titel durchgestrichen |
| geändert | `~` | `tertiaryContainer` / `onTertiaryContainer` | Unterzeile "Titel war …" bzw. alter Text durchgestrichen, neuer darunter |
| verschoben | `↕` | `secondaryContainer` / `onSecondaryContainer` | Unterzeile "aus „Ordner“" |

Material 3 hat keine Erfolgsfarbe, deshalb Grün über `orionTonal`: HSL-Helligkeit der Fläche 0,88 und der Schrift 0,30
in hell, 0,26 und 0,82 in dunkel (`orionTonal` in `OrionPrimitives.kt`). Die Zeilenfläche ist die Farbe mit 55 % Deckkraft, das Zeichen sitzt in einem
22-dp-Kreis in voller Farbe. 2.2 prüft den Kontrast von Text zu Fläche mit mindestens 4,5 : 1 in hell, dunkel und AMOLED
im Test.

Aufbau: oben Zähler-Chips ("+ 2 neu", "− 1 entfernt" …), dann der Baum mit 20 dp Einzug je Ebene. Unveränderte
Einträge fallen zu einer Zeile "12 unverändert" zusammen. Ab 50 Änderungen zeigt die Liste Gruppen pro Ordner, die
sich aufklappen. Für TalkBack liest jede Zeile Art, Titel und Zusatz: "Verschoben: Binomische Formeln, aus Notizen".

**Bewegung beim Verschieben** [neu: 2.2]: Beim Öffnen der Vorschau gleiten verschobene Einträge einmal von ihrem alten
an ihren neuen Platz (`Modifier.animateItem` mit `defaultSpatialSpec`, gestaffelt 45 ms wie `orionReveal`, höchstens
acht Einträge), neue blenden ein und wachsen, entfernte bleiben durchgestrichen stehen. Mit reduzierter Bewegung:
Überblenden, die Unterzeile "aus …" trägt die Information.

## 8. Bewegung

Federn aus `MaterialTheme.motionScheme`, das Theme setzt `MotionScheme.expressive()` (`Theme.kt`). Werte aus den
Quellen von material3 1.5.0-beta01 (`ExpressiveMotionTokens`, `StandardMotionTokens`):

| Spec | expressive (Dämpfung / Steifigkeit) | standard | Wofür |
|---|---|---|---|
| `fastSpatialSpec` | 0,6 / 800 | 0,9 / 1400 | Druck, Tabs, kleine Dinge (`orionSpringClick`) |
| `defaultSpatialSpec` | 0,8 / 380 | 0,9 / 700 | Nachrichten-Eintritt, Panel, Verschieben |
| `slowSpatialSpec` | 0,8 / 200 | 0,9 / 300 | Morph-Formen, Seitenübergänge, `orionReveal` |
| `fastEffectsSpec` | 1,0 / 3800 | 1,0 / 3800 | Farbe, Alpha kleiner Dinge |
| `defaultEffectsSpec` | 1,0 / 1600 | 1,0 / 1600 | Überblenden |
| `slowEffectsSpec` | 1,0 / 800 | 1,0 / 800 | große Flächen ein- und ausblenden |

Bewegung von Ort und Größe nimmt `*SpatialSpec`, Alpha und Farbe nehmen `*EffectsSpec`. Keine eigenen `tween`s mit
erfundenen Dauern für neue Bausteine. Der Kopf folgt dem Finger ohne Feder (Höhe direkt aus dem Scroll), nur das
Einrasten federt.

**Drei Stufen** [neu: J2, Helfer `IrisMotion` unter `presentation/util/`]:

| Stufe | Auslöser | Verhalten |
|---|---|---|
| Voll | Standard | `MotionScheme.expressive()`, mit Überschwingen |
| Ruhig | App-Einstellung `setting_bouncy` ("Bouncy motion", `bouncyAnimations`) aus | `MotionScheme.standard()`: dieselben Bewegungen, Dämpfung 0,9, also fast ohne Überschwingen |
| Reduziert | Android "Animationen entfernen" (`ValueAnimator.areAnimatorsEnabled() == false`) | nichts bewegt sich im Raum; Wechsel werden Überblendungen mit `defaultEffectsSpec` |

Compose skaliert Animationen mit der System-Animationsdauer (`MotionDurationScale`); bei 0 enden sie im nächsten Bild.
Deshalb darf keine Logik auf das Ende einer Animation warten, und keine Information steckt nur in der Bewegung
(verschoben → Unterzeile, laufend → Symbol). Ob "Animationen entfernen" auf jedem Gerät die Skala auf 0 setzt, prüft J2
im Emulator; belegt ist es hier nicht.

**Kein 0-ms-Ersatz.** Heute ersetzen mehrere Bausteine die Bewegung durch `tween(0)`, wenn die Einstellung aus ist
(`orionSpringClick`, `OrionGroupItem`). Das ist Springen, nicht Ruhe. Neuer Code nimmt `IrisMotion`; die alten Stellen
zieht J2 nach. Eine Animation wird nie abgeschaltet, um einen Fehler zu verdecken (Flackern, doppelter Text): Dann ist
der Zustand falsch, nicht die Animation.

Die Einstellung hat heute nur einen englischen Text (`setting_bouncy` fehlt in `values-de`); J2 ergänzt ihn.

## 9. Zugänglichkeit

- Jede Geste hat eine TalkBack-Aktion mit demselben Ergebnis:
  - Zieh-Geste für ältere Nachrichten → Aktion "Frühere Nachrichten zeigen" an der Liste und ein sichtbarer Knopf am
    Anfang des Themas [neu: J6b].
  - Wischen in Listen → `customActions` wie in `OrionSwipeRow` [Bestand].
  - Panel ziehen → Aktionen "Größer", "Kleiner"; ✓ und ✕ sind normale Knöpfe [neu: 0.5].
  - Kopf ein- und ausklappen → die Kopfleiste ist ein Knopf mit `onClickLabel` "Heute aufklappen" [neu: J2].
  - Langes Drücken am Mikrofon (Kurzbefehle) behält seine bestehende Aktion [Bestand].
- Das Panel ist eine eigene Fläche mit `paneTitle`; beim Öffnen wird der Titel angesagt (wie `ClarifyCloud`), der Fokus
  bleibt aber in der Eingabeleiste, wenn die Person gerade tippt.
- Gestreamter Text wird nicht Wort für Wort angesagt: Die Blase ist erst nach dem Ende des Zugs eine Live-Region.
- Jedes UI-Paket hat einen Render-Test mit deutschem Text auf 320 dp Breite und 160 % Schrift (Muster:
  `setupHeaderDoesNotWrapOrCollideAtLargeGermanFontScale` in `V2UiRenderTest.kt`), in hell und dunkel.

## 10. Leerer Start und ältere Nachrichten

| Start | Beim Ziehen | Ganzer Tag |
|---|---|---|
| ![](design/sketches/start-light.png) | ![](design/sketches/pull-light.png) | ![](design/sketches/briefing-light.png) |
| ![](design/sketches/start-dark.png) | ![](design/sketches/pull-dark.png) | ![](design/sketches/briefing-dark.png) |

**Start** [neu: J6b]. Nach dem Öffnen zeigt der Bildschirm Heute aufgeklappt und einen leeren Chat. Kein fester
Begrüßungssatz: In "Nur KI" hat Iris keine festen Sätze, die heutige Begrüßungszeile (`HomeViewModel.ensureWelcome`)
gehört dann weg. Gibt es frühere Nachrichten, steht unter Heute eine leise Zeile mit Symbol: "Frühere Nachrichten:
nach unten ziehen" (`labelMedium`, `onSurfaceVariant`); sie ist zugleich der Knopf für TalkBack. Wann "nach dem
Öffnen" ist, siehe [offen 3].

**Zieh-Geste.** Am Anfang des Themas, Kopf ganz offen, weiter nach unten ziehen:

- Widerstand: Der Inhalt folgt mit `y = D · (1 − e^(−x / D))`, D = 120 dp. Er kommt also nie weiter als 120 dp, egal
  wie weit der Finger zieht; bei x = 120 dp Fingerweg sind es rund 76 dp.
- Ein Kreis füllt sich; voll ist er bei 72 dp Inhaltsweg (rund 110 dp Fingerweg, denn x = −120 · ln(1 − 72/120)). Dort ein Haptik-Tick
  (`HapticFeedbackType.GestureThresholdActivate` über `rememberHapticFeedback()`, das die Haptik-Einstellung beachtet), der Kreis wird `primary`.
- Loslassen vor der Schwelle: federt zurück (`defaultSpatialSpec`). Nach der Schwelle: das vorige Thema erscheint über
  dem aktuellen mit seinem Trenner, der Kopf klappt ein, die Liste bleibt dort stehen, wo der Finger losließ.
- Jedes weitere Ziehen am neuen Anfang holt das nächstältere Thema.

**Themen fortsetzen** [neu: J6b, Daten J6a]. Ein Tipp auf einen Trenner bietet "Hier weitermachen": Die nächste
Nachricht gehört zu diesem Thema und bekommt seinen Kontext. Die Themenliste erreicht man über die Kopfleiste.

## 11. Heute, ganzer Tag

Der ganze Tag ist Heute in voller Länge, geöffnet in der Vorschau [neu: J4]. Das Bild oben rechts zeigt den Inhalt
ohne Panel-Rahmen und nur mit einem Teil der Abschnitte (Als Nächstes, Fällig, Läuft). Abschnitte in fester
Reihenfolge, jeder fehlt, wenn er leer ist oder die Quelle nicht lesbar ist; ein Abschnitt wird nie mit Platzhaltern
gefüllt (wie `GlanceCard` heute):

1. Wetter: Fläche wie aufgeklappt, mit Stundenverlauf (`WeatherHourlyChart`) [Bestand].
2. Als Nächstes: das nächste Ereignis jeder Art.
3. Stundenplan: Stunden des Tages; Ausfall und Vertretung als Marke mit Symbol und Wort ("Fällt aus") und Titel
   durchgestrichen, nie nur rot.
4. Termine.
5. Fällig: Aufgaben (heute, überfällig) und Hausaufgaben für morgen.
6. Läuft: Timer mit Restzeit (`TimerViews`), Wecker, nächste Erinnerungen.

Zeilen: 48 dp, `CardTile`-Form 14 dp, Symbol, Zeit in Ziffern gleicher Breite, Titel einzeilig. Tipp auf eine Zeile
öffnet das Ding selbst (Termin, Aufgabe, Timer) in der Vorschau. Die Daten kommen aus denselben Capabilities wie die
Werkzeuge des Modells. Ein leerer Tag zeigt nur das Wetter und die Zeile "Heute keine Termine"
(`glance_no_events` [Bestand]).

**Einrichtung** (J5) nutzt die bestehenden Bausteine (`StepScaffold`, `WelcomeStep`, `OrionCtaButton`) und dieselben
Begriffe; sie bekommt kein eigenes Design.

## 12. Bausteine im Überblick

| Baustein | Stand | Paket |
|---|---|---|
| `ChatBubble`, `WorkingBubble`, `OrionMessageEntrance`, `ChatFollow` | Bestand, Gruppen-Ecken neu | J1 |
| `CollapsingTopBarScaffold` (Nested Scroll, Einrasten) | Bestand, für den Chat ohne `pinnedTitle` | J2 |
| `TodayHeader` (aufgeklappt, Leiste) | neu, aus `GlanceCard` | J2 (Hülle), J4 (Inhalt) |
| `IrisMotion` (drei Stufen) | neu | J2 |
| Kompakte Menüseiten (`OrionPageHero` klappt ein, Tabs im `belowBar`) | Umbau | J3 |
| `PreviewPanel` (nicht modal, drei Höhen) | neu | 0.5 |
| Streaming in der Iris-Blase | Umbau `ChatBubble` | 0.6 |
| `StepRow`, Zwischensätze, Hinweis-Zeile | neu | 1.9 |
| `DiffList` (Zeichen, Farbe, Wort, Bewegung) | neu | 2.2 |
| Markdown-Renderer (Blasen und Editor) | neu | 2.3 |
| `TopicDivider`, Zieh-Geste, Themenliste | neu | J6b |
| Ansichten in der Vorschau | neu | 2.10 |

## 13. Offene Designfragen

Jede mit Vorschlag. Bis zur Entscheidung gilt der Vorschlag.

1. **Name "Iris" in der eingeklappten Leiste?** Vorschlag: nein, dort steht der Tag (Wetter, nächstes Ereignis), der
   Name nur im aufgeklappten Kopf. Alternative: "Iris" links, Tag rechts daneben; kostet auf 320 dp die Zeile.
2. **Karten volle Breite oder wie Blasen mit 48 dp Abstand zur Gegenseite?** Vorschlag: volle Breite; auf 320 dp
   blieben sonst 240 dp für einen Stundenplan. Die Zugehörigkeit zu Iris zeigt die Gruppe.
3. **Wann startet der Bildschirm leer?** Vorschlag: nach einem Kaltstart und wenn die App länger als die Gesprächspause
   aus Paket 1.8 im Hintergrund war; ein kurzer Wechsel in eine andere App lässt den Chat stehen. So passen Anzeige und
   Kontext zusammen. Alternative: jedes Mal, wenn die App in den Vordergrund kommt.
4. **Menüs:** zwei Einträge behalten (Vorschlag) oder einer mit vier Tabs? Und heißt der zweite nach Paket 2.4
   "Aufgaben & Notizen"? Vorschlag: ja, weil Listen dann Aufgabenlisten sind (Entscheidung 2).
5. **"Thema" doppelt belegt.** Der Chat-Faden heißt Thema; das Gedächtnis hat "Themen-Dateien" (Roadmap E1).
   Vorschlag: in der UI nur der Faden ist ein Thema, die Dateien heißen dort "Gedächtnis" bzw. "Über mich".
6. **Ansicht "Nachher" im Diff:** nur die Änderungen (Vorschlag), oder zusätzlich ein Umschalter auf das saubere
   Ergebnis ohne Markierungen? Vorschlag: Umschalter erst, wenn 2.2 zeigt, dass große Umbauten sonst unlesbar sind.
7. **Bubble-Farbe der Person:** `primaryContainer` bleibt (Vorschlag). Eine kräftigere Variante (`primary` mit
   `onPrimary`) wäre näher an Messengern, wirkt mit dynamischen Farben aber oft grell.
