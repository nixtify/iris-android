# Design-Linie der Iris-App

Stand 22.12.2026 (Paket J0). Gilt für alle UI-Pakete: J1 Messenger-Layout, J2 einklappender Kopf, J3 Menüs, 0.5b
Vorschau-Panel, 0.6 Streaming, 0.6b Vorlesen beim Entstehen, 1.9 Ereignisstrom, 1.10 Dazwischenreden, J4 Heute, J5
Einrichtung, J6b Verlauf, 2.2 Diff, 2.3 und 2.5 Notizen und Aufgaben, 2.10 Ansichten aus dem Chat. Ein Paket verweist
auf diese Datei und weicht nur mit Begründung im PR davon ab.

**Grundsatz:** Kein neues Design, sondern das vorhandene weitergedacht. Material 3 Expressive aus der AniSync-Hülle,
die Orion-Bausteine (`docs/ORION_UI.md`), Farben nur aus dem Theme. Was neu ist, schafft Platz: Der Kopf klappt ein,
Menüs werden flacher, Vorschauen öffnen sich im Chat statt darüber.

**Einzelne Seiten** haben eine eigene Datei, damit diese hier lesbar bleibt: [Persönlichkeit](design/persona.md) (1.13c,
1.21), [Notizen](design/notes-ui.md) (2.3) und [Aufgaben](design/tasks-ui.md) (2.5).
Offene Fragen aller Dateien stehen gesammelt in Abschnitt 13.

**Zuständigkeit:** Diese Datei sagt, wie etwas aussieht und sich anfühlt. Was der Core speichert, entscheidet und
meldet, steht in den ADRs (vor allem core `docs/adr/0009`) und in `docs/ROADMAP.md`; bei Widerspruch gelten die.

Markierungen: **[Bestand]** gibt es schon im Code, **[neu: Paket]** entsteht in diesem Paket, **[vorläufig N]** ist
ein Vorschlag, den die Person noch nicht einzeln bestätigt hat (Frage N in Abschnitt 13). Er gilt, bis sie anders
entscheidet, und wird so gebaut, dass er sich ohne Umbau ändern lässt. Bilder: `docs/design/now/` (heutiger Stand) und
`docs/design/sketches/` (Skizzen), beide hell und dunkel, mit erfundenen Daten. Die Skizzen sind Compose-Renderings
aus dem echten Theme und, wo es sie gibt, den echten Komponenten (Blasen, Eingabeleiste, Wetterhintergrund,
Terminkarte); was neu ist, ist ein Prototyp und noch kein App-Code. Weil die Blasen echt sind, zeigen die Skizzen noch
die heutigen Ecken, nicht die Gruppen-Ecken aus Abschnitt 4. Der Prototyp liegt nach der Vorgabe von J0 nicht im
Repository; die Bilder sind Robolectric-Renderings wie die übrigen UI-Bilder (`-Piris.uiTests=true`). Der heutige
Startbildschirm in `now/home-*` ist aus den echten Bausteinen so zusammengesetzt, wie `HomeScreen.kt` sie anordnet
(ohne ViewModel).

## 1. Heutiger Stand

| Hell | Dunkel |
|---|---|
| ![Chat heute, hell](design/now/home-light.png) | ![Chat heute, dunkel](design/now/home-dark.png) |

- Oben steht Heute (`app.iris.ui.today`): Name, zwei Menüknöpfe (Erinnerungen & Timer, Listen & Notizen), Einstellungen,
  darunter Wetter, höchstens drei Termine und der nächste Wecker. Es klappt zur Kopfleiste ein (Abschnitt 5).
- Die Übersichtskarte (`cards/GlanceCard.kt`) gibt es nur noch als Karte unter einer Antwort (`ChatCard.Overview`).
- Blasen: Person rechts, Iris links (`ChatBubbles.kt`), das Messenger-Layout steht also schon. Alle Elemente haben
  denselben Abstand von 8 dp, Gruppen gibt es nicht.
- Schwebende Eingabeleiste und Mikrofon (`IrisFloating.kt`), Verlauf mit Folgen der neuesten Zeile (`ChatFollow.kt`).
- Weiße Schrift auf dem Himmel (`WeatherSky`: Heute, Wetter-, Wochen-, Stunden- und Übersichtskarte) hat überall mindestens
  4,5:1, bei jedem Wetter und zu jeder Zeit; `V2UiRenderTestWeatherContrast` misst jeden Punkt hinter jedem Text. Der Himmel
  ist dafür ein ruhiger, dunkler Verlauf in der Farbe des Wetters, Wolken und Nebel sind nur angedeutet. Kräftig ist, was neben
  dem Text Platz hat: die Sonne neben der Überschrift (die lässt `SunRoom` frei) oder in Heute halb hinter der Ecke, der Blitz
  in der breitesten Lücke zwischen den Texten, Tropfen und Flocken überall, wo keine Schrift steht. Hinter der Schrift werden
  sie über 18 dp weich leiser. Dafür trägt jeder Text auf dem Himmel `Modifier.onSky()`; fehlt es, fällt der Test. Ein Diagramm mit Punkten trägt
  `onSky(chart = true)`, damit keine Flocke wie ein Messwert aussieht. Läuft die Schrift von rechts nach links, steht die Sonne links. Text auf dem
  Himmel ist deckend weiß, Abstufung nur über Größe und Stärke.

  ![Alle Karten mit Himmel bei Sonne, Wolken, Regen, Gewitter, Schnee und Nebel](design/now/weather.png)

- Fragt Iris vor einer Aktion nach, steht die Frage als Text in einer Iris-Blase, ohne Knöpfe (`Pending.AgentConfirm`).
  Eine Antwort kann mehrere Karten tragen.
- Das Assistentenfenster über anderen Apps (`OverlayActivity`) zeigt dieselben Chat-Zeilen (`ConversationItem`). Die
  Abschnitte 4, 7, 8 und 9 gelten dort für die Zeilen genauso; seine Liste ist heute aber von oben aufgebaut und hat
  14 dp Rand. Heute und die Kopfleiste gibt es nur in der App.
- Menüs sind Vollbildseiten mit einklappendem Kopf und zwei Tabs, die stehen bleiben (`LocalLibraryScreen.kt`,
  `LibraryPages.kt`, `app.iris.ui.library`; Abschnitt 5):

| Erinnerungen hell | Erinnerungen dunkel | Listen hell | Listen dunkel |
|---|---|---|---|
| ![](design/now/library-reminders-light.png) | ![](design/now/library-reminders-dark.png) | ![](design/now/library-lists-light.png) | ![](design/now/library-lists-dark.png) |

## 2. Begriffe

Ein Ding, ein Wort, in Code, String-Ressourcen und Gesprächen gleich. Neue String-Schlüssel beginnen mit dem
Präfix der Spalte "Schlüssel".

| Deutsch (UI) | Englisch (UI) | Schlüssel | Was es ist |
|---|---|---|---|
| Heute | Today | `today_` | Der Kopfbereich mit dem Tagesüberblick, aufgeklappt oder als Leiste. Ersetzt die Übersichtskarte (`GlanceCard`) am Anfang des Chats. Intern auch "Briefing", in der UI nie. |
| Kopfleiste | Top bar | `bar_` | Der eingeklappte Kopf: 64 dp, eine Zeile Heute, Menüs, Einstellungen. |
| Chat | Chat | `chat_` | Der Verlauf auf dem Startbildschirm. |
| Thema | Topic | `topic_` | Worauf man zurückkommt ("Einkauf", "Matheklausur"). Hat einen Titel und ein oder mehrere Gespräche und lässt sich mit Kontext fortsetzen (J6). Nicht die Themen-Dateien des Gedächtnisses [vorläufig 5]. |
| Gespräch | Conversation | `conversation_` | Einmal am Stück miteinander reden. Ein neues beginnt nach einer Pause (Paket 1.8, Richtwert 30 Minuten) oder auf Wunsch (ADR 0009, Entscheidung 8). |
| Blase | Bubble | `chat_bubble_` | Eine Nachricht der Person (rechts) oder von Iris (links). |
| Karte | Card | `card_` | Daten aus einem Werkzeug, auf der Iris-Seite (`ChatCard`). Wird aus Daten gebaut, nie aus dem Antworttext. |
| Arbeitszeile | Status line | `step_` | Zeigt, woran Iris gerade arbeitet ("Stundenplan"), gespeist aus `step`-Ereignissen. Ein Zustand, kein Satz. |
| Zwischensatz | Interim message | `chat_` | Ein `say` des Modells während der Arbeit. Sieht aus wie jede Iris-Blase. |
| Hinweis | Notice | `notice_` | Kleine Zeile im Chat, etwa "Gemerkt: …" mit Rückgängig (Roadmap E2). |
| Vorschau | Preview | `preview_` | Das Panel unten, das eine Änderung zur Bestätigung zeigt oder eine Ansicht öffnet. Eine offene Bestätigung ist "gefragt", sie "wartet" oder ist "bestätigt" (Abschnitt 6). |
| Änderungen | Changes | `diff_` | Die Diff-Liste in der Vorschau: neu, entfernt, geändert, verschoben, zusammengeführt. |
| Eingabeleiste | Input bar | `home_` (Bestand) | Textfeld und Mikrofon unten. |
| Erinnerungen & Timer, Listen & Notizen | Reminders & timers, Lists & notes | `library_` (Bestand) | Die zwei Menüs. Mit Paket 2.4 heißt das zweite "Aufgaben & Notizen" [vorläufig 4]. |
| Persönlichkeit | Personality | `persona_` | Die Einstellungsseite für Charakter, Regler und Anrede. Der Charakter ist, wer spricht; ein Regler hat benannte Stufen. |
| Notiz, Ordner, Schlagwort | Note, Folder, Tag | `notes_` | Eine Notiz hat Titel und Text und liegt in einem Ordner. Schlagworte teilen sich Notizen und Aufgaben. |
| Liste, Abschnitt, Eintrag, Unteraufgabe | List, Section, Item, Subtask | `tasks_` | "Aufgaben" heißt der Reiter; in einer Liste stehen Einträge, denn "15 Brötchen" ist keine Aufgabe. |

Verboten in der UI: "Session", "Prompt", "Tool", "Briefing", "Glance", "Canvas", "Persona". Das sind Wörter für Entwickler.

## 3. Raster, Formen, Höhen

**Raster 4 dp.** Neue Abstände sind Vielfache von 4. Der Bestand hat Ausnahmen (Blase innen 18 × 12 dp, `OrionCard`
12 × 10 dp, `GlanceCard` 22 dp, `OrionBento` 18 dp, Blasen-Ecke 6 dp); sie bleiben, bis ihr Baustein ohnehin
umgebaut wird.

| Wert | Verwendung | Quelle |
|---|---|---|
| 16 dp | Bildschirmrand links und rechts, Abstand zwischen Gruppen im Chat | `FloatingEdge`, Liste in `HomeScreen.kt`, `ChatMeasures` |
| 12 dp | Innenabstand von Leisten und neuen Karten, Abstand Eingabeleiste–Mikrofon | `FloatingControls` |
| 8 dp | Abstand zwischen Abschnitten in einer Karte, zwischen Chips | `OrionCard` |
| 4 dp | Abstand innerhalb einer Gruppe im Chat | `ChatMeasures` in `ChatGroups.kt` |
| 2 dp | Fuge zwischen segmentierten Zeilen | `OrionGroupItem` |

**Ecken** (Theme: `AppShapes`, `ExpressiveShapes`):

| Radius | Wofür |
|---|---|
| 32 dp | Heute-Wetterfläche (`TodayDay`, `GlanceCard`) |
| 28 dp | Vorschau-Panel, Einstellungskacheln, Eingabeleiste (`cornerRadius = 28f`) |
| 24 dp | Blasen (außen), Karten (`OrionCard`) |
| 20 / 4 dp | Segmentierte Listen: außen 20, innen 4 (`OrionGroupItem`) |
| 14 dp | Kacheln in Karten und Zeilen in Heute (`CardTile`, `TodayRow`) |
| 8 dp | Chips, Marken wie "Fällt aus", Diff-Zähler |
| 6 dp | Blasen-Ecke auf der Seite des Sprechers: unten immer, oben ab der zweiten Blase einer Gruppe |

**Höhen:**

| Element | Höhe | Quelle |
|---|---|---|
| Kopfleiste (eingeklappt) | 64 dp + Statusleiste | `BarHeight` in `TodayHeader.kt`, `minTopBarHeight` in `CollapsingTopBarScaffold.kt` |
| Heute (aufgeklappt) | nach Inhalt, höchstens 50 % der Fensterhöhe | `TodayHeader.kt` |
| Eingabeleiste einzeilig / Mikrofon | 60 dp / 68 dp, gemeinsame Unterkante | `IrisFloating.kt` |
| Schwebender Bereich unten | 88 dp + Einsatz von Navigationsleiste oder Tastatur | `FloatingControlsHeight` |
| Vorschau als Streifen | mindestens 64 dp | |
| Knöpfe "Bestätigen"/"Abbrechen" | 56 dp (`ButtonDefaults.MediumContainerHeight`) | `OrionCtaButton` |
| Zeilen in Listen, Heute, Diff | mindestens 48 dp | |
| Arbeitszeile, Trenner | mindestens 32 dp (nicht antippbar) | |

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
Blasenbreite. Auf breiten Fenstern sind Blasen und Karten höchstens 560 dp breit, je auf ihrer Seite, damit Zeilen
lesbar bleiben [Bestand, `ChatMeasures`].

**Gruppen** [Bestand, `groupLines`]. Aufeinanderfolgende Elemente derselben Seite bilden eine Gruppe: 4 dp Abstand innen,
16 dp zwischen Gruppen. Elemente sind Blasen, Karten, die Arbeitszeile und Hinweise; was die App selbst sagt, steht auf
der Seite von Iris. Auf der Seite des Sprechers ist die Ecke unten immer 6 dp. Oben ist sie bei der ersten Blase der
Gruppe 24 dp und bei jeder weiteren 6 dp. Die andere Seite bleibt überall 24 dp. Eine Blase allein, zwei und drei in
einer Gruppe:

<img src="design/sketches/chat-groups.png" width="300" alt="Gruppen aus einer, zwei und drei Blasen">

Rückt eine Blase in der Gruppe nach, wechselt ihre Ecke mit der Feder des Themes, ohne Bewegung (Abschnitt 8) sofort.
Uhrzeiten stehen nicht an den Blasen, sondern im Trenner. TalkBack liest eine Zeile in einem Zug: "Du, 14:05", dann den
Text. Bei einer Antwort, die nur aus Karten besteht, steht "Iris, 14:05" vor der ersten Karte.

**Karten** gehören zur Iris-Gruppe: 4 dp unter der Blase, linksbündig, volle Breite des Inhalts (sie brauchen den
Platz auf 320 dp) [vorläufig 2]. Rahmen ist `OrionCard` [Bestand]; eine Karte, die etwas öffnen kann, öffnet es in der
Vorschau (Abschnitt 6), nicht als Vollbild.

**Reihenfolge eines Zugs** (Roadmap B, Pakete 1.9 und 1.10):

1. Person-Blase erscheint sofort (Eintritt `OrionMessageEntrance`, Ursprung rechts unten) [Bestand].
2. Solange nichts vom Modell da ist: die Arbeitszeile (Punkt 4) allein, ohne Blase und ohne Satz [Bestand, `WorkLine`].
3. **Zwischensatz** (`say`): eine bleibende Iris-Blase derselben Gruppe, kein eigener Stil. Folgt der nächste
   schneller als 2 s, kommt er in dieselbe Blase. Er bleibt auch stehen, wenn die Person den Zug beendet, bevor die
   Antwort da ist, denn gesagt ist gesagt [Bestand].
4. **Arbeitszeile** (`step`): genau eine Zeile unter der letzten Blase, 14-dp-Kreis und Bezeichnung in
   `labelLarge`/`onSurfaceVariant`, 12 dp eingerückt, keine Fläche. Sie nennt den zuletzt gestarteten Schritt mit dem Wort,
   das der Core dafür mitschickt (`[steps]` je Modul, "Stundenplan"): ein kurzes Hauptwort, nie ein Satz, nie der Name
   der Aktion oder des Dienstes. Gibt es kein Wort, steht der Kreis allein. Arbeitet das Handy ohne Online-KI, kommt
   dasselbe Wort aus den String-Ressourcen. Das Wort bleibt, bis der nächste Schritt oder Text
   beginnt. TalkBack liest "Iris arbeitet: Stundenplan". Ohne Animationen (Abschnitt 8) steht der Kreis offen still. Ist
   die Antwort da, verschwindet sie. Während der Arbeit entsteht keine Liste erledigter Schritte; die einzige
   Ausnahme ist ein Stopp ohne Antwort (unten) [Bestand].
5. **Antwort** als letzte Iris-Blase, ihre Karten darunter in der Reihenfolge, in der sie entstanden sind.
6. **Rückfrage**: eine normale Iris-Blase, geantwortet wird per Satz. Die Vorschläge des Brain, wenn er unsicher ist,
   bleiben die `ClarifyCloud` über der Eingabeleiste [Bestand]. **Bestätigung**: Vorschau (Abschnitt 6).
7. **Hinweis** (etwa "Gemerkt: …" oder nach einem Umbau die Zusammenfassung, je mit "Rückgängig"): 48-dp-Zeile in
   `surfaceContainer`, Ecken 16 dp, am Ende der Gruppe [neu: Pakete zu Roadmap E2 und 2.2]. Heute fragt Iris vor jedem
   Merken; solange das so ist, ist die Frage eine Vorschau (0.5b) und der Hinweis folgt nach dem Ja.

**Dazwischenreden und Stopp** [Bestand]. Die Eingabe bleibt benutzbar, während Iris arbeitet:

- **Einwurf.** Er steht sofort als Person-Blase im Chat, die Arbeitszeile rückt darunter.
- **Stopp.** Ist das Feld leer, wird aus Senden der Stopp-Knopf: gleicher Platz, gleiche Größe, Quadrat statt Pfeil.
  Er kommt erst nach 700 ms Arbeit, damit er bei kurzen Anfragen nicht aufblitzt. TalkBack liest "Iris stoppen", denn
  "Stopp" heißt schon der Knopf auf der Timer-Karte.
- **Mikrofon.** Ein Tipp hält das Vorlesen an und hört zu; das Mikrofon und die Eingabeleiste sehen dabei aus wie beim
  normalen Zuhören [Bestand]. Die Arbeit läuft weiter, deshalb bleibt die Arbeitszeile stehen. Das Gesagte wird ein
  Einwurf. Das Mikrofon stoppt nie die Arbeit, das tut nur der Stopp-Knopf oder ein gesagtes "Stopp".
- **Gestoppt ohne Antwort.** Normalerweise sagt Iris nach einem Stopp selbst, was erledigt ist. Fehlt ihr Text
  (`stopped` ohne `text`), steht statt der Arbeitszeile ein Hinweis (Fläche wie Punkt 7): Titel "Gestoppt. Schon
  erledigt:", darunter je Eintrag aus `done` eine Zeile mit ✓ und der Bezeichnung aus den String-Ressourcen, höchstens
  fünf, danach "und 3 weitere". Ist unklar, ob eine Aktion gewirkt hat, steht sie ohne ✓ als "vielleicht: …" da; gibt
  es nur solche, heißt der Titel "Gestoppt. Vielleicht noch erledigt:". Reine Abfragen zählen nicht. Hat Iris noch
  nichts verändert, steht dort nur "Gestoppt, nichts geändert". Das ist eine Anzeige
  der App und keine Iris-Blase, denn feste Sätze von Iris gibt es nicht.

**Streaming ohne Springen** [neu: 0.6, noch auf dem heutigen Layout]. Aus dem Kreis wird in derselben Zeile die
Blase; neuer Text kommt unten dazu. Die Liste ist von unten aufgebaut (`reverseLayout`, neueste Zeile Index 0)
[Bestand] und schiebt Älteres nach oben, solange die Person der neuesten Zeile folgt (`followNewest`). Hat sie
hochgescrollt, bleibt ihr Ausschnitt stehen und der Knopf "Zur neuesten Nachricht springen" erscheint [Bestand].
Regeln:

- Der Core liefert jeweils den ganzen Text bis hier; die App zeigt höchstens einen Stand je Bild. Am Ende steht genau
  der Endtext in derselben Blase.
- **Text vor einem Werkzeug ist ein Zwischensatz** und bleibt an seiner Stelle; der nächste Text beginnt darunter in
  einer neuen Blase [Bestand].
- **Was vorgelesen wurde, bleibt stehen** [Bestand]. Bricht ein Text ab, bleibt sein gesprochener Teil als eigene
  Iris-Blase, der Rest geht. Sie sieht aus wie ein Zwischensatz: gleiche Gruppe, 4 dp Abstand, keine Marke.
- Bricht die Person ab, bleiben die gesprochenen Sätze ebenso stehen, der Rest verschwindet [neu: 0.6b]. Ob Iris
  gerade spricht, zeigt die Blase nicht an; kein Mitlesen Wort für Wort.
- Kein `animateContentSize` an der wachsenden Blase: Es hinkt hinterher und lässt die Liste nachfedern.
- Die Schreibmaschinen-Animation (`ChatBubble(reveal = true)`) gilt nur für Antworten, die nicht gestreamt wurden.
- Markdown in Blasen (fett, kursiv, Listen) rendert derselbe Baustein wie der Notiz-Editor aus 2.3; bis dahin bleibt
  es bei Klartext: Das Modell soll kein Markdown schreiben, und `PlainText` entfernt Reste.

**Trenner** [steht, sichtbar ab J6a2]: `TalkDivider`, 32 dp, Linie in `outlineVariant`, Text `labelMedium` mittig: "Gestern, 18:20 · Schule".
Er steht über dem ersten Element jedes Gesprächs und nennt Zeit und Titel des Themas. Solange das Thema noch keinen
Titel hat, steht dort der vorläufige aus der ersten Nachricht. Über dem Gespräch von jetzt steht er nur, wenn darüber noch
etwas anderes steht. Für TalkBack ist er eine Überschrift. Karten über dem Trenner haben nichts mehr zum Tippen
(`LocalCardsLive`); was unter einer Antwort hilft, die nicht kam ("KI-Einstellungen öffnen"), bleibt.

**Arbeit ohne Zuschauer** (B4a) [steht]. Wer die App verlässt, während das Modell arbeitet, beendet nichts. Eine lautlose
Benachrichtigung zeigt "Iris arbeitet", darunter das Wort des Schritts wie in der Arbeitszeile, und "Stopp". Vorgelesen wird
nichts, auch nach der Rückkehr nicht: Die Antwort steht dann zum Lesen da. Ist Iris fertig, bevor jemand zurück ist, meldet
eine zweite Benachrichtigung "Iris ist fertig", "Iris braucht deine Antwort" oder "Das hat nicht geklappt", darunter Iris'
eigener Satz. Auf dem Sperrbildschirm steht nur der Titel. Ein Tipp öffnet den Chat, und wer den Chat sieht, räumt sie damit
weg. Sie fehlt, wenn Iris nur von der App verdeckt ist, die sie gerade selbst geöffnet hat, und gleich danach fertig war.
Andere Apps öffnet Iris nur, solange sie zu sehen ist oder direkt nach einer selbst geöffneten; sonst sagt sie, dass es nicht
ging. Schließt man das Assistentenfenster oder wischt die App weg, endet die Arbeit.

## 5. Kopfbereich: Heute und Kopfleiste

| Aufgeklappt | Eingeklappt |
|---|---|
| ![](design/sketches/header-expanded-light.png) | ![](design/sketches/header-collapsed-light.png) |
| ![](design/sketches/header-expanded-dark.png) | ![](design/sketches/header-collapsed-dark.png) |

**Aufgeklappt** (Heute, [Bestand]): Zeile mit "Iris", Menüs und Einstellungen; darunter die
Wetterfläche (bewegter Himmel `WeatherSky`, 32 dp); darunter "Als Nächstes" mit höchstens drei Zeilen und "Ganzer
Tag", das den ganzen Tag in der Vorschau öffnet. Höchstens 50 % der Fensterhöhe, damit der Chat nie verschwindet. Was
nicht hineinpasst, fällt als Ganzes weg: Zeilen von hinten, dann "Ganzer Tag", dann der Hinweis auf eine Quelle, der
vorher noch auf eine Zeile gekürzt wird. "Ganzer Tag" fehlt, wenn es nicht mehr zu sagen gibt als hier steht, und ist
gesperrt, solange eine Frage offen ist (TalkBack sagt warum). Passt nicht einmal die Wetterfläche, bleibt es bei der Leiste, und sie ist kein Knopf.

Was als Nächstes kommt (`UpNext`, ohne Android und nur aus Daten, Uhrzeit und Zone):

- Zuerst, was läuft und noch nicht zu 80 % vorbei ist (eine Prüfung bis zu ihrem Ende), dann, was als Nächstes beginnt,
  dann Termine über den ganzen Tag, dann fällige und überfällige Aufgaben, zuletzt Hausaufgaben.
- Ist heute nichts mit Uhrzeit und keine Aufgabe mehr übrig, folgen der nächste Wecker und von morgen alles bis zum
  ersten, das stattfindet. Ein Termin über den ganzen Tag hält das nicht auf. "Morgen" steht dann dabei.
- Hausaufgaben zählen bis zum nächsten Schultag, freitags also bis Montag: dem nächsten Tag mit einer Stunde, die
  stattfindet, ohne Stundenplan dem nächsten Werktag. Die für heute zählen, bis die letzte Stunde fast vorbei ist.
- Ausfall, Änderung und Prüfung stehen als Wort im Titel, Ausfall zusätzlich durchgestrichen, nie nur als Farbe.
- "Heute keine Termine" steht nur, wenn alles für heute gelesen wurde und auch nichts von gestern noch läuft. Eine Quelle, die
  eingerichtet ist und nicht gelesen werden konnte, steht als eigene Zeile da, mit dem Stand von vorher, wenn es einen gibt.
- Die Daten kommen aus denselben Fähigkeiten, die auch das Modell fragt (`Lookup`), Teil für Teil: Ein langsamer Server
  hält die anderen nicht auf. Gelesen wird nur, solange Heute zu sehen ist: die Schule höchstens alle 30, ein
  Aufgabenserver höchstens alle 10 Minuten (`Pace`), ohne Antwort wieder nach 2 und dann jedes Mal nach doppelt so vielen. Eine abgelehnte Anmeldung versucht Heute nicht noch einmal,
  bevor eine andere gespeichert ist, denn sonst könnte der Server das Konto sperren.

Links neben den Menüs steht das Symbol für die Themen (`Forum`) [steht, sichtbar ab J6a3].

**Eingeklappt** (Kopfleiste, 64 dp): Wettersymbol, Temperatur, das nächste Ereignis in einer Zeile (abgeschnitten mit
"…"), rechts die zwei Menüs und Einstellungen. Ein Tipp auf die Zeile klappt auf. Der Name "Iris" steht nur im
aufgeklappten Kopf [vorläufig 1]. Bleiben für den Titel weniger als 64 dp, fällt zuerst das Symbol weg, dann die
Temperatur; Uhrzeit und Anfang des Titels bleiben, TalkBack liest immer alles. Ist eine Quelle nicht
lesbar, steht am Ende ein Wolkensymbol, das nie wegfällt. Ohne Termin steht dort das Wetter, ohne
beides "Iris". Die Temperatur ist die von jetzt; fehlt sie, steht dort die Spanne des Tages, nie das Tagesmaximum allein.

**Kopplung an den Scroll.** Eingeklappt wird nur durch Scrollen oder durch Inhalt, nie nach Zeit:

- Wischt die Person den Chat nach oben (zu Neuerem), schrumpft zuerst der Kopf, dann scrollt die Liste. Nach unten (zu
  Älterem) scrollt zuerst die Liste; erst wenn sie an ihrem oberen Ende ist, wächst der Kopf [vorläufig 8]. Grundlage
  ist `CollapsibleHeaderLayout` mit `rememberCollapsibleHeaderState` (`app.iris.ui.header`): Nested Scroll, Höhe
  synchron im `onPreScroll`, für jeden Kopf. `CollapsingTopBarScaffold` ist derselbe Baustein mit einem Titel darin.
- Wischen auf dem offenen Kopf wirkt wie Wischen auf dem Chat: Er nimmt fast die halbe Höhe ein, dort darf keine tote
  Fläche sein. Ein Tipp bleibt ein Tipp.
- TalkBack liest zuerst den Kopf, dann den `belowHeader`, dann den Inhalt. Das macht der Baustein, für jede Seite.
- Wann der Kopf beim Zurücklesen aufgeht, ist genau ein Parameter: `HeaderReopen.AtOldest` (am oberen Ende oder per
  Tipp) oder `HeaderReopen.OnScrollBack` (sofort, sobald es zu Älterem geht) [vorläufig 8]. Für den Chat steht er in
  `HomeScreen.kt`.
- Wächst der Kopf am oberen Ende, schiebt er die älteste Zeile vor sich her, in jedem Bild, auch beim Einrasten, beim
  Tipp, nach der Tastatur und wenn neue Daten ihn höher machen. Mitten im Gespräch und solange die neueste Zeile zu sehen ist, bleibt der Text stehen, und der Kopf legt sich
  darüber.
- **Achtung, umgekehrte Liste:** Der Chat nutzt `reverseLayout`, sein oberes Ende ist `canScrollForward == false`. Der
  Baustein bekommt die Richtung mit (`reverseLayout = true`), sonst ginge der Kopf am falschen Ende auf.
- `expand()` und `collapse()` klappen per Tipp oder durch Inhalt, mit derselben Feder wie das Einrasten. Ein Finger auf
  der Liste übernimmt sofort; ein eigener Scroll der App (der neuesten Zeile folgen) stört sie nicht.
- Wenn eine neue Zeile nicht mehr in den freien Platz passt und die Person der neuesten Zeile folgt, klappt der Kopf
  zur Leiste ein, mit derselben Feder wie das Einrasten. So macht er Platz, sobald der Chat ihn braucht, ohne
  Zeitgeber. Von Hand wieder geöffnet, bleibt er bis zur nächsten neuen Zeile offen.
- Bei offener Tastatur ist der Kopf die Leiste, danach wieder, was er vorher war. Ob der Chat dafür Platz lässt, wird ohne
  den Rest der Tastatur gerechnet, dem die Eingabeleiste noch folgt.
- Kommen die Daten erst nach dem Start, klappt Heute einmal auf, wenn noch niemand den Bildschirm berührt hat und der
  Chat Platz lässt. Neu geladene Daten ändern daran nichts. Die Regeln stehen in `TodayState.kt`.
- Nach dem Loslassen rastet der Kopf auf ganz offen oder ganz zu ein (Feder `StiffnessMedium`) [Bestand]. Zwischenhöhen
  gibt es nur während der Geste.
- Zieht die Person bei ganz offenem Kopf weiter nach unten, beginnt die Zieh-Geste für ältere Nachrichten
  (Abschnitt 10). Kopf zuerst, Geste danach; beides nie gleichzeitig.

Inhalt beim Einklappen: Die Wetterfläche schrumpft und blendet aus (Alpha über `collapseFraction`), Temperatur und
nächstes Ereignis wandern in die Leiste. Kein Element springt: Jede Größe ist eine Funktion der Kopfhöhe.

**Menüs.** Erinnerungen & Timer sowie Listen & Notizen bleiben zwei Einträge, weil es zwei Denkweisen sind
(Zeit gegen Inhalt) [vorläufig 4]. Ihr Kopf ist derselbe Baustein wie im Chat, mit `PageHeader` darin, der auch für andere
Seiten passt:

- **Offen** 128 dp: Zurück, darunter Name und Anzahl offener Einträge, rechts die Form der Seite mit ihrem Symbol (48 dp).
  **Zu** 64 dp: Zurück und Name. Zurück bewegt sich nie, der Name wandert daneben. Zu große Schrift wird kleiner, der Kopf
  wächst nicht. Er geht am Anfang der Liste wieder auf (`HeaderReopen.AtOldest`).
- **Tabs** als verbundene `ToggleButton`s im `belowHeader`-Platz (48 dp), immer sichtbar. Einträge blenden auf den 12 dp
  darunter aus; am Anfang der Seite ist das der Abstand zum ersten Eintrag.
- **Oben dazu:** Die erste Zeile jeder Liste ist leer und immer da. So steht ein Hinweis, der nach der Rückkehr aus den
  Android-Einstellungen dazukommt, unter den Tabs und nicht dahinter.
- **Tabwechsel:** Jede Seite behält ihre Stelle. Steht die neue am Anfang, bleibt der Kopf, wie er ist, sonst klappt er zu:
  nie ein offener Kopf über einer gescrollten Liste. Name, Farbe und Form blenden über, die Tabs bleiben stehen. Für den
  Kopf sind die Listen der Seiten eine einzige (`FrontList`).
- Der erste Eintrag beginnt damit bei 188 dp statt 330 dp, zugeklappt gehört ab 112 dp alles der Liste (ohne Statusleiste
  und Hinweis; gilt auch auf 320 dp mit 160 % Schrift).
- **Schnell-Timer** (`QuickTimers`): eine Zeile Chips mit den Längen 1, 3, 5, 10, 15, 30 und 60 Minuten, 40 dp hoch in der
  Farbe der Seite, seitlich scrollbar bis an den Bildschirmrand. Ein Tipp startet sofort, ein Doppeltipp startet nur einen.
  Die Snackbar "Timer mit 5 Minuten gestartet" nimmt mit "Rückgängig" genau diesen zurück. Dürfte er nicht klingeln, startet
  keiner, und dort steht der Grund. Der erste Timer beginnt bei 244 dp statt 482 dp.
- Die **Snackbar** steht über dem Knopf zum Anlegen, nie auf ihm.

**Timer-Abfolge.** Mehrere Timer nacheinander sind ein Eintrag, nicht mehrere (Bilder:
[Karte](design/now/timer-sequence-card.png), [Editor](design/now/timer-sequence-editor.png)):

- **Karte und Timer-Seite** zeigen dieselbe `TimerRow`: groß die Restzeit des laufenden Schritts, darunter sein Name, dann
  Abfolge und Stelle ("Mittagessen · Schritt 1 von 3", bei mehreren Runden "Runde 3 von 8"). Ein Schritt ohne Namen heißt
  "Schritt 2".
- **Als Nächstes** (`SequenceAhead`): eine Kachel mit höchstens drei Schritten und ihrer Dauer, der Rest als "und 8 weitere
  Schritte". Der Knopf daneben springt zum nächsten Schritt. Wartet die Abfolge danach, steht "Als Nächstes, sobald du
  weitermachst" darüber.
- **Wartet:** Statt der Zeit steht "Wartet", der Ring fehlt, und der große Knopf startet den nächsten Schritt. Der Knopf zum
  Springen entfällt, weil er dasselbe täte.
- **Editor** (`SequenceEditor`): "Ein Timer" oder "Abfolge" als verbundene `ToggleButton`s. Je Schritt eine Karte mit Name,
  Minuten, Sekunden und "Danach auf mich warten"; beim allerletzten Schritt fehlt dieser Schalter. Verschieben geht am Griff
  oder über das Menü der Karte, damit es auch mit TalkBack geht. Bei großer Schrift stehen Minuten und Sekunden untereinander.
- Ist der Kanal für den Schrittwechsel aus oder stumm, steht das als Hinweis über der Liste, aber nur, wenn es eine Abfolge
  gibt.

## 6. Vorschau-Panel

| Teilhöhe | Teilhöhe dunkel | Streifen mit Tastatur |
|---|---|---|
| ![](design/sketches/panel-light.png) | ![](design/sketches/panel-dark.png) | ![](design/sketches/panel-minimized-light.png) |

**Baustein** [Bestand seit 0.5b]: `PreviewPanel` unter `app.iris.ui.preview`. `AppModalBottomSheet` passt nicht: Es
ist modal, legt einen Scrim über den Chat und nimmt der Eingabeleiste den Fokus. Das Panel ist nicht modal und liegt im
Layout zwischen Chat und Eingabeleiste: oben Kopfleiste, darunter der Chat (wird kürzer, bleibt scrollbar), dann das
Panel, unten die Eingabeleiste. Die Höhen hängen an `AnchoredDraggableState`.

**Zustände:**

| Zustand | Höhe | Wann |
|---|---|---|
| Streifen | 64 dp, bei großer Schrift so hoch wie sein Text: Symbol, Titel, darunter der wichtigste Wert (ab 2.2 die Zähler +2 −1 ~1 ↕2 →1), ✕ und ✓. Was man vor dem Ja wissen muss (welcher Dienst etwas bekommt, was es sonst treffen kann), steht ungekürzt in voller Breite darunter | offene Tastatur; leerer Start mit offener Bestätigung (Abschnitt 10); auf Wunsch per Ziehen |
| Teilhöhe | nach Inhalt, höchstens 55 % des Platzes zwischen Kopfleiste und Eingabeleiste | Standard beim Öffnen |
| Groß | bis 96 dp unter die Kopfleiste (zwei Chat-Zeilen bleiben sichtbar) | per Ziehen oder TalkBack-Aktion |

Öffnet die Tastatur, geht das Panel in den Streifen und kehrt beim Schließen in seinen vorigen Zustand zurück.
Der Chat bleibt in jedem Zustand sichtbar. Der Kopf ist die Leiste, solange das Panel offen ist, und klappt danach nicht von
selbst auf. Vorschläge des Brain (`ClarifyCloud`) und das Panel stehen nie zugleich: Solange Vorschläge da sind, ist das Panel
ausgeblendet, danach steht die Frage wieder da.

**Aufbau** (von oben): Griff (32 × 4 dp in einer 24 dp hohen, ziehbaren Fläche; mit der Titelzeile zusammen mindestens
48 dp), Titelzeile (Symbol, Titel `titleMediumEmphasized`, Unterzeile, bei Löschungen mit Zusatz: "Noch nicht
übernommen · löscht 1 Notiz"), Zähler-Chips, Inhalt (scrollt für sich), Knopfzeile. Die Knopfzeile klebt unten im
Panel und wird zuerst gemessen; der Inhalt bekommt nur den Rest, die Knöpfe werden nie verdrängt. "Abbrechen"
(umrandet, ✕) links, "Bestätigen" (gefüllt, ✓) rechts, je die halbe Breite, 56 dp. Ecken 28 dp, Fläche
`surfaceContainerLow`, leichte Erhebung; das Panel hält 16 dp Abstand zum Rand wie die Eingabeleiste.

**Unterzeile.** Sie spricht nur über das, was die Vorschau zeigt, nie über den ganzen Auftrag: bei einem Entwurf "Noch
nicht übernommen", bei einer einzelnen Aktion "Noch nicht gesendet", "Noch nicht gelöscht" oder allgemein "Noch nicht
ausgeführt". "Noch nichts geändert" wäre falsch, denn Timer, Wecker und Termine aus demselben Auftrag laufen sofort (ADR
0009, Entscheidung 5) und stehen unter "Schon erledigt" (Abschnitt 7).

**Inhalt.** Das Panel zeigt die Argumente, die der Core geprüft und gespeichert hat, nie Text des Modells. Kennt die App
eine Aktion oder ein Argument nicht, steht es mit Namen und Wert da; nichts fällt still weg. Bei "An Max senden" stehen
Empfänger und Nachricht genau so da, wie sie rausgehen. In der Grundform (0.5b) ist das eine Zusammenfassung der Aktion,
ab 2.2 der Diff.

**Bestätigen per Haken oder per Satz** (Verhalten: Paket 0.5a, ADR 0009). Beides geht immer; der Haken ist nie Pflicht.
Ein Satz bei offener Vorschau wird eine normale Person-Blase und geht an den Core. Was er bedeutet, entscheidet das
Modell unter den Regeln des Core, nie ein Textvergleich in Kotlin. Das Panel zeigt nur das Ergebnis:

Der Haken einer neuen Frage nimmt in der ersten halben Sekunde keine Berührung an, das ✕ schon: Ein Tipp, der noch der
Frage davor oder dem Chat galt, darf nichts bestätigen, das niemand gelesen hat. TalkBack und Tastatur warten nicht. Aus
demselben Grund meint ein "Ja", das noch auf seine Antwort wartet, nie eine Frage, die erst danach kam.

| Ergebnis | Panel | Chat |
|---|---|---|
| Ja oder Haken | schließt, sobald die Aktion ausgeführt ist und Iris zu antworten beginnt; nach dem Haken steht bis dahin "Bestätigt, wird gleich ausgeführt" | Iris antwortet, darunter ein Hinweis mit "Rückgängig", wenn es sich zurücknehmen lässt |
| Nein oder ✕ | schließt; ein Entwurf, der nur wartet, bleibt bei einem bloßen "nein" offen | Iris antwortet oder fragt nach |
| Änderung ("lieber um 17 Uhr") | blendet zur neuen Fassung über, sobald sie da ist; kommt keine, schließt es | Iris nennt die Änderung |
| Etwas anderes ("wie wird das Wetter?") | bleibt offen, ist aber nicht mehr gefragt | normale Antwort |
| Bloßes "ja" zu etwas, das nicht gefragt ist | bleibt offen und ist jetzt gefragt; nichts wird ausgeführt | Iris fragt neu |
| Ja ohne die nötige Benennung (`needs_named`) | bleibt gefragt und zeigt, wie das Ja lautet | Iris fragt nach |
| Abgelaufen, oder die Übernahme geht nicht mehr | der Grund steht im Panel, bei einem Diff an der betroffenen Zeile; ✓ ist gesperrt | Iris fragt neu |

**Bestätigt, aber noch nicht ausgeführt** [Bestand seit 0.5b]. Der Haken bleibt bedienbar, während Iris noch auf einen Satz
antwortet. Der Core merkt das Ja sofort vor und führt es nach der laufenden Antwort aus, höchstens einmal (0.5a, Regel
11). Das kann einige Sekunden dauern, deshalb hat das Panel dafür einen eigenen Zustand (`confirmed`):

| Hell | Dunkel | 320 dp, 160 % Schrift |
|---|---|---|
| ![](design/sketches/panel-confirmed-light.png) | ![](design/sketches/panel-confirmed-dark.png) | ![](design/sketches/panel-confirmed-320dp-160pct-light.png) |

- Mit dem Tippen verschwinden ✓ und ✕ sofort, dazu Rand und Marke "Iris fragt". An ihrer Stelle stehen ein 20-dp-Kreis
  und "Bestätigt, wird gleich ausgeführt" (`bodyMedium`), in derselben Höhe, damit das Panel nicht springt. Im Streifen
  steht der Text statt der Unterzeile und der Kreis statt der Knöpfe.
- Der Inhalt bleibt lesbar, und die Unterzeile bleibt wahr ("Noch nicht gesendet"), bis das Ergebnis da ist. TalkBack
  sagt den Hinweis an, der Fokus geht vom verschwundenen Knopf auf ihn.
- Zurücknehmen lässt sich der Haken in diesem Zustand nicht. ✕ wirkt während der Antwort sofort, aber nur, solange der
  Haken nicht getippt ist.
- Antwortet der Core auf den Haken mit `not_found`, hat der laufende Zug die Bestätigung schon ausgeführt oder
  geschlossen. Das Panel schließt ohne Fehlermeldung; was passiert ist, sagt Iris' Antwort.
- Läuft gerade kein Zug, ist der Zustand nur kurz oder gar nicht zu sehen.

**Wenn das Ja die Aktion nennen muss** [Bestand seit 0.5b]. Löschen, Senden und Bezahlen brauchen einen Satz, der die Aktion
nennt; "sieht gut aus" genügt nicht. Meldet der Core `needs_named`, erscheint über den Knöpfen eine Zeile mit
Sprech-Symbol (20 dp, `primary`, Text `bodyMedium`), die den gültigen Satz zeigt:

| Hell | Dunkel | 320 dp, 160 % Schrift |
|---|---|---|
| ![](design/sketches/panel-named-light.png) | ![](design/sketches/panel-named-dark.png) | ![](design/sketches/panel-named-320dp-160pct-light.png) |

- Text: "Sag „Ja, an Sam senden“ oder tippe auf Bestätigen." Kompakt bleibt nur der Satz selbst, im Streifen ersetzt er
  die Unterzeile und darf umbrechen. TalkBack sagt die Zeile an, wenn sie erscheint.
- Den Satz liefert der Core als `yes_text`, mit dem Ziel aus den geprüften Argumenten. Die App zeigt ihn wörtlich und
  hat dafür keinen eigenen Text; so steht dort nie ein Satz, den der Core nicht annimmt. Nur der Rahmen ("Sag … oder
  tippe auf Bestätigen.") ist eine String-Ressource.
- Die Zeile steht nur nach `needs_named` da, nicht von Anfang an, und geht mit dem nächsten Ergebnis des Core wieder
  weg.

Eine Löschung steht außerdem von Anfang an in der Unterzeile des Panels, nicht nur in der Liste.
Wo es keine Unterzeile gibt (Streifen, kompaktes Panel), sagt es bei einer einzelnen Aktion der Titel ("Notiz löschen").
Beim Entwurf steht dort der Löschzähler "−1" fett in `error`, und TalkBack liest "löscht 1 Notiz" [neu: 2.2].
Die Sätze im Chat kommen vom Modell; feste Texte gibt es nur auf Knöpfen, in Unterzeilen und in Hinweisen.

Wie lange eine Vorschau offen bleibt, bestimmt der Core; das Panel rechnet keine eigene Frist. Eine einzelne Aktion
(Senden, Löschen, Termin) läuft nach 10 Minuten ab (0.5a, Regel 7). Ein Entwurf, also ein Umbau aus 2.2, wartet bis zur
Entscheidung, auch über einen Neustart, und wird beim Übernehmen neu geprüft. Einzelne Aktionen gibt es nach einem
Neustart nicht mehr. Kommt die App in den Vordergrund, holt sie den Stand neu (`agent_open`). Tippt die Person auf den
Haken einer abgelaufenen Aktion, führt der Core nichts aus, und das Panel zeigt den Grund.

**Worauf sich ein "ja" bezieht** [Bestand seit 0.5b]. Ein bloßes "ja" zählt nur für die Bestätigung, die gerade gefragt ist
(0.5a, Regeln 9 und 10). Zwei Wege wirken immer, auch wenn sie nur wartet: der Haken an der geöffneten Vorschau und ein
Satz, der die Aktion selbst nennt ("ja, an Sam senden"), solange er nur auf eine offene Bestätigung passt. Jede offene
Vorschau, die noch keinen Haken hat, zeigt, in welchem der zwei Zustände sie ist:

| Zustand | Erkennbar an | TalkBack |
|---|---|---|
| **gefragt** | Rand 2 dp in `primary` und Marke "Iris fragt" (Sprechblase mit Fragezeichen, `primaryContainer`) neben dem Titel. Im Streifen und im kompakten Panel ersetzt die Sprechblase das Symbol vorn. | "Iris fragt: Nachricht an Sam" |
| **wartet** | kein Rand, keine Marke, Unterzeile "Wartet seit 14:10", an einem anderen Tag mit Datum | "Wartet: Schulnotizen neu ordnen, seit 14:10" |

Höchstens eine Vorschau ist gefragt, und zwar nur, solange die Frage das Letzte im Chat ist. Sobald die Person etwas
Neues sagt und der nächste Zug beginnt, ist keine mehr gefragt, egal wie er ausgeht; nach einem Neustart ebenso. Endet
der Zug wieder mit der Frage, ist sie wieder gefragt. Den Zustand (`asked`) und die Uhrzeit (`opened_at`) meldet der
Core je Bestätigung mit dem Ergebnis des Zugs. Die App leitet beides nie aus Text oder Reihenfolge ab und ändert die
Marke erst mit dem Ergebnis, überblendet mit `defaultEffectsSpec`, damit sie bei einer Nachfrage nicht flackert. Für
den Core ist während des Zugs schon nichts mehr gefragt: Ein bloßes "ja" als Einwurf führt zur erneuten Frage.
Verliert eine Vorschau die Marke, behält sie Größe und Knöpfe.

**Zwei zugleich** [neu: 2.2]. Offen sein können höchstens ein Entwurf und eine einzelne Aktion (0.5a, Regel 8;
ADR 0009), etwa der Umbau vom Nachmittag und eine Nachricht an Sam:

| Hell | Dunkel | 320 dp, 160 % Schrift |
|---|---|---|
| ![](design/sketches/panel-two-light.png) | ![](design/sketches/panel-two-dark.png) | ![](design/sketches/panel-two-320dp-160pct-light.png) |

- **Gefragt steht unten.** Die gefragte Vorschau liegt direkt über der Eingabeleiste, also dort, wo die Antwort
  entsteht. Die andere wird darüber zur Wartezeile: mindestens 48 dp, `surfaceContainer`, 8 dp Abstand, Symbol, Titel,
  "Wartet seit …" und "Ansehen" (kompakt: nur Titel und Pfeil).
- **Nie zwei Haken.** ✓ und ✕ hat nur die geöffnete Vorschau. Sind beide klein (Tastatur offen), hat sie die
  gefragte, und wenn keine gefragt ist, die zuletzt geöffnete.
- **"Ansehen" tauscht die Größe, nicht die Frage.** Der Entwurf öffnet sich mit seinen Knöpfen; die Aktion bleibt mit
  Rand und Sprechblase als Streifen ohne ✓ und ✕ über der Eingabeleiste. Ein bloßes "ja" meint weiter die Aktion.
- **Unabhängig.** Wird die Aktion bestätigt, abgelehnt oder läuft sie ab, bleibt der Entwurf, wie er ist, und wird
  wieder zum Streifen. Er öffnet sich nicht von selbst. Eine neue einzelne Aktion ersetzt die alte; das Panel blendet
  über.
- **Wenig Platz.** Dem Chat bleiben mindestens 96 dp. Reicht es dafür nicht, verschwindet die Wartezeile, solange die
  Tastatur offen ist.

**Ansichten aus dem Chat** [neu: 2.10]. Dasselbe Panel zeigt eine Notiz, eine Liste, den Kalender oder den ganzen Tag
(Heute). Statt ✓/✕ hat es dann "Schließen" und "In der App öffnen" (Vollbild). Es gibt nur ein Panel zur Zeit: Eine
Bestätigung ersetzt eine Ansicht, eine Ansicht nie eine offene Bestätigung; die geht dann in den Streifen und die
Ansicht öffnet sich als Vollbild.

**Zustimmungen.** Zwei Fälle, zwei Formen:

- **Anbieter der Online-KI** (Einrichtung, Einstellungen, erneute Frage nach einem Update): Dialog
  (`OnlineConsentDialog`) [Bestand]. Ohne diese Zustimmung arbeitet das Modell gar nicht, also kann sie nicht Teil eines
  Gesprächs mit ihm sein.
- **Dienst, den ein Werkzeug mitten im Auftrag braucht**, heute der Liedtext-Dienst (`lyrics.show`): Vorschau wie bei
  jeder einzelnen Aktion [Bestand seit 0.5b]. Das Ja per Satz bleibt möglich, ein Dialog würde es verbauen. Das Panel
  zeigt als Titel, was Iris tun will ("Liedtext suchen"), als Unterzeile "Noch nicht gesendet" ("Noch nichts gesendet"
  wäre falsch, denn die Anfrage an die Online-KI ist schon raus) und als Inhalt, was an wen geht: "Der Titel geht an
  genius.com." Darunter steht, dass das Ja für diesen Dienst gemerkt wird und sich in den Einstellungen unter
  "Fähigkeiten" ändern lässt. Ein Nein gilt nur für dieses Mal.

Die Frage zum Übersetzungsdienst kommt nur im Brain vor (dort übersetzt kein Modell) und bleibt Text im Chat, wie alle
Rückfragen des Brain.

**Kleiner Bildschirm.** Die erste Skizze auf 320 × 640 dp mit 160 % Schrift ging schief: Titel, Unterzeile und
Zähler-Chips füllten die ganze Teilhöhe, keine Diff-Zeile und keine Knöpfe waren zu sehen, und halb breite Knöpfe
schnitten die Wörter ab ("Ab", "Bes"). Daraus folgen diese Regeln, die das Bild unten erfüllt:

- Unter 360 dp Breite oder ab 130 % Schrift ist das Panel kompakt: keine Unterzeile, statt der Chips eine Zeile "+2 −1
  ~1 ↕2 →1", "Abbrechen" als 56-dp-Symbolknopf mit Beschreibung, "Bestätigen" ohne Symbol in der restlichen Breite.
- Titel, eine ganze Diff-Zeile, der Anfang der nächsten (damit man sieht, dass es weitergeht) und die Knopfzeile müssen
  zu sehen sein. Passt das in der Teilhöhe nicht, öffnet das Panel groß, wie im Bild; passt auch
  das nicht (Tastatur offen), als Streifen.
- Diff-Zeilen brechen um, statt abzuschneiden; der Einzug je Ebene sinkt im kompakten Panel von 20 auf 12 dp.

![Panel 320 dp, 160 % Schrift](design/sketches/panel-320dp-160pct-light.png)

**Vorlesen** [Bestand seit 0.5b]. Kam die Anfrage per Stimme, liest Iris nach dem Text des Modells die geprüfte Frage vor
("Soll ich die Notiz … löschen?"), nach einem Ja ohne Benennung auch den gültigen Satz, bei einer Zustimmung den Dienst.
Danach hört das Mikrofon wieder zu. Wer tippt, sieht die Frage und hört sie nicht. Haken und ✕ beenden Vorlesen und
Zuhören; liest Iris gerade etwas anderes vor, kommt ihre Antwort auf den Haken danach.

**Im Chat** steht nur, was das Modell selbst geschrieben hat. Hat es nichts geschrieben, ist das Panel die Frage.

## 7. Änderungen (Diff)

Der Core liefert den Diff als Daten (Paket 2.2), die App zeichnet ihn. Jede Änderung trägt **Zeichen, Farbe und
Wort** zusammen, nie Farbe allein (WCAG 1.4.1, Farbsehschwäche):

| Art | Zeichen | Fläche / Schrift | Zusatz |
|---|---|---|---|
| neu | `+` | `orionTonal(OrionAccent.Green)` | |
| entfernt | `−` (U+2212) | `errorContainer` / `onErrorContainer` | Titel durchgestrichen |
| geändert | `~` | `tertiaryContainer` / `onTertiaryContainer` | Unterzeile "Titel war …" bzw. alter Text durchgestrichen, neuer darunter |
| verschoben | `↕` | `secondaryContainer` / `onSecondaryContainer` | Unterzeile "aus „Ordner“" |
| zusammengeführt | `→` | `secondaryContainer` / `onSecondaryContainer` | Unterzeile "in „Zielnotiz“"; zählt nicht als entfernt, solange der Text wörtlich erhalten bleibt (ADR 0009) |
| schon erledigt | `✓` | `surfaceContainerHigh` / `onSurfaceVariant` | was im selben Auftrag schon lief, etwa ein Timer; eigener Abschnitt "Schon erledigt" unter dem Baum |

Material 3 hat keine Erfolgsfarbe, deshalb Grün über `orionTonal`: HSL-Helligkeit der Fläche 0,88 und der Schrift 0,30
in hell, 0,26 und 0,82 in dunkel (`orionTonal` in `OrionPrimitives.kt`). Die Zeilenfläche ist die Farbe mit 55 %
Deckkraft, das Zeichen sitzt in einem
22-dp-Kreis in voller Farbe, der mit der Schriftgröße mitwächst. 2.2 prüft den Kontrast von Text zu Fläche mit
mindestens 4,5 : 1 in hell, dunkel und AMOLED im Test.

Aufbau: oben Zähler-Chips ("+ 2 neu", "− 1 entfernt" …), dann der Baum mit 20 dp Einzug je Ebene. Unveränderte
Einträge fallen zu einer Zeile "12 unverändert" zusammen. Ab 50 Änderungen zeigt die Liste Gruppen pro Ordner, die
sich aufklappen. Für TalkBack liest jede Zeile Art, Titel und Zusatz: "Verschoben: Binomische Formeln, aus Notizen".

**Bewegung beim Verschieben** [neu: 2.2]: Beim Öffnen der Vorschau gleiten verschobene Einträge einmal von ihrem alten
an ihren neuen Platz (`Modifier.animateItem` mit `defaultSpatialSpec`, gestaffelt 45 ms wie `orionReveal`, höchstens
acht Einträge), neue blenden ein und wachsen, entfernte bleiben durchgestrichen stehen. Mit reduzierter Bewegung:
Überblenden, die Unterzeile "aus …" trägt die Information.

## 8. Bewegung

Federn aus `MaterialTheme.motionScheme`, das Theme setzt sie nach der Stufe (unten, `Theme.kt`). Werte aus den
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

**Drei Stufen** (`IrisMotion` in `app.iris.ui.motion`; `ProvideMotionLevel` bestimmt die Stufe in der App und im Overlay;
ein Fenster ohne ihn, wie der Klingelbildschirm, läuft in der Stufe Voll):

| Stufe | Auslöser | Verhalten |
|---|---|---|
| Voll | Standard | `MotionScheme.expressive()`, mit Überschwingen |
| Ruhig | App-Einstellung `setting_bouncy` ("Bouncy motion", `bouncyAnimations`) aus | `MotionScheme.standard()`: dieselben Bewegungen, Dämpfung 0,9, also fast ohne Überschwingen |
| Reduziert | Android "Animationen entfernen" (`ValueAnimator.areAnimatorsEnabled() == false`) | nichts bewegt sich im Raum; Wechsel werden Überblendungen mit `defaultEffectsSpec` |

Compose skaliert Animationen mit der System-Animationsdauer (`MotionDurationScale`); bei 0 enden sie im nächsten Bild.
Das gilt auch für die Überblendungen der Stufe "Reduziert": Bei Skala 0 ist der Wechsel ein einziger Schritt ohne Zwischenort.
Deshalb darf keine Logik auf das Ende einer Animation warten, und keine Information steckt nur in der Bewegung
(verschoben → Unterzeile, laufend → Symbol). Ob "Animationen entfernen" auf jedem Gerät die Skala auf 0 setzt, ist
nicht belegt: J2 hatte keinen Emulator. Das prüft der erste Test auf einem Gerät.

**Kein 0-ms-Ersatz.** Ein `tween(0)` oder `snap()` für "Ruhig" ist Springen, nicht Ruhe. Bausteine nehmen
`MaterialTheme.motionScheme` (folgt der Stufe) und für den Rest `IrisMotion`. Dauerbewegung als Schmuck (drehende Formen,
Wellen, Glühen) läuft nur in "Voll"; was einen Zustand zeigt (der Ring beim Arbeiten, Ringe beim Zuhören), bleibt. Eine
Animation wird nie abgeschaltet, um einen Fehler zu verdecken (Flackern, doppelter Text): Dann ist der Zustand falsch,
nicht die Animation.

## 9. Zugänglichkeit

- Jede Geste hat eine TalkBack-Aktion mit demselben Ergebnis:
  - Zieh-Geste für ältere Nachrichten → Aktion "Frühere Nachrichten zeigen" an der Liste und ein sichtbarer Knopf am
    oberen Ende der Liste [steht, sichtbar ab J6a2].
  - Wischen in Listen → `customActions` wie in `OrionSwipeRow` [Bestand].
  - Panel ziehen → Aktionen "Größer", "Kleiner"; ✓ und ✕ sind normale Knöpfe.
  - Kopf ein- und ausklappen → die Kopfleiste ist ein Knopf mit `onClickLabel` "Heute aufklappen", offen "Heute einklappen" [Bestand].
  - Langes Drücken am Mikrofon (Kurzbefehle) behält seine bestehende Aktion [Bestand].
- Das Panel ist eine eigene Fläche mit `paneTitle`; beim Öffnen wird der Titel angesagt (wie `ClarifyCloud`), der Fokus
  bleibt aber in der Eingabeleiste, wenn die Person gerade tippt.
- Gestreamter Text wird nicht Wort für Wort angesagt: Die Blase ist erst nach dem Ende des Zugs eine Live-Region.
- Jedes UI-Paket hat einen Render-Test mit deutschem Text auf 320 dp Breite und 160 % Schrift (Muster:
  `V2UiRenderTestSetupPicturesLarge`), in hell und dunkel.

## 10. Leerer Start und ältere Nachrichten

| Start | Beim Ziehen | Ganzer Tag |
|---|---|---|
| ![](design/sketches/start-light.png) | ![](design/sketches/pull-light.png) | ![](design/sketches/briefing-light.png) |
| ![](design/sketches/start-dark.png) | ![](design/sketches/pull-dark.png) | ![](design/sketches/briefing-dark.png) |

**Start** [steht, sichtbar ab J6a2]. Nach dem Öffnen zeigt der Bildschirm Heute aufgeklappt und einen leeren Chat. Kein fester
Begrüßungssatz [Bestand seit J5]: In "Nur KI" hat Iris keine festen Sätze. Gibt es frühere Nachrichten, steht unter
Heute eine leise Zeile mit Symbol: "Frühere Nachrichten: nach unten ziehen" (`labelMedium`, `onSurfaceVariant`); sie ist
zugleich der Knopf für TalkBack. Wann "nach dem Öffnen" ist, siehe [vorläufig 3]. Die Pause zählt nur, solange kein
Fenster von Iris zu sehen ist (`ChatPause`): Wer lange liest und kurz in eine andere App wechselt, findet alles wieder. Ein
nicht abgeschickter Text bleibt stehen. Ohne Verlauf wird nie geleert, denn dann gäbe es keinen Weg zurück.
Ebenso bleibt stehen, woran Iris noch arbeitet und was sie geantwortet hat, ohne dass es schon jemand sehen konnte.

**Offenes bleibt sichtbar** (Roadmap J, entschieden am 21.12.2026). Ein leerer Start versteckt keine Arbeit, die noch
auf die Person wartet: Eine offene Bestätigung oder ein laufender Auftrag steht als Streifen (Abschnitt 6) über der
Eingabeleiste. ✓ und ✕ wirken direkt, ein Tipp auf den Streifen springt in das Gespräch und öffnet die Vorschau. Ein
laufender Auftrag zeigt statt ✓ und ✕ den Fortschritt und "Stopp". Nach einem Neustart oder einer langen Pause kann nur
noch ein Entwurf offen sein. Er steht als "Wartet seit …" da: Der Haken wirkt sofort, auf ein bloßes "ja" fragt Iris
erst nach.

| Start mit offener Bestätigung, hell | dunkel |
|---|---|
| ![](design/sketches/start-open-light.png) | ![](design/sketches/start-open-dark.png) |

**Zieh-Geste** [steht, sichtbar ab J6a2]. Am oberen Ende der Liste, Kopf ganz offen, weiter nach unten ziehen:

- Widerstand: Der Inhalt folgt mit `y = D · (1 − e^(−x / D))`, D = 120 dp. Er kommt also nie weiter als 120 dp, egal
  wie weit der Finger zieht; bei x = 120 dp Fingerweg sind es rund 76 dp.
- Ein Kreis füllt sich; voll ist er bei 72 dp Inhaltsweg (rund 110 dp Fingerweg, denn x = −120 · ln(1 − 72/120)). Dort
  ein Haptik-Tick (`HapticFeedbackType.GestureThresholdActivate` über `rememberHapticFeedback()`, das die
  Haptik-Einstellung beachtet), der Kreis wird `primary`.
- Loslassen vor der Schwelle: federt zurück (`defaultSpatialSpec`). Nach der Schwelle: das vorige Gespräch erscheint
  über dem aktuellen mit seinem Trenner, der Kopf klappt ein, die Liste bleibt dort stehen, wo der Finger losließ. Ist der
  Chat dafür zu kurz, gleitet er von dort an seinen neuen Platz. Wer etwas sagt, während noch geladen wird, bleibt bei
  der neuesten Zeile.
- Ab dem vollen Kreis steht "Jetzt loslassen" darunter, damit es nicht nur an der Farbe hängt. Nimmt das System den Finger
  weg (Anruf, Zurück-Geste), zählt das nicht als Loslassen. Der Schwung nach dem Loslassen löst nichts aus.
- In "Reduziert" bleibt der Chat beim Ziehen stehen, nur der Kreis füllt sich.
- Die Zeile zeigt auch, was sonst gilt: "Frühere Nachrichten werden geladen", "… ließen sich nicht laden" mit "Nochmal
  versuchen", am Ende "Das ist alles".
- Ein langes Gespräch kommt seitenweise nach (`history.page`), beim Weiterscrollen von selbst. Die Geste braucht es nur
  für das jeweils nächstältere Gespräch.

**Themen fortsetzen** [steht, sichtbar ab J6a3]. Drei Wege, ein Ergebnis:

- Ein Tipp auf den Trenner eines älteren Gesprächs mit Thema bietet "Hier weitermachen".
- Ein geöffnetes Thema hat unten den Knopf "Hier weitermachen".
- Das Modell greift ein Thema selbst auf.

In jedem Fall steht danach ein Hinweis im Chat: "Weiter bei: Matheklausur" mit "Rückgängig". So ist immer sichtbar,
welchen Kontext Iris gerade hat. "Rückgängig" hat nur der letzte Hinweis, und nur solange das Gespräch läuft. Ist neben
dem Text zu wenig Platz (weniger als 360 dp, mal Schriftgröße), steht der Knopf darunter. Nach dem eigenen Tipp rollt
der Chat zum Hinweis; greift das Modell ein Thema auf, bleibt stehen, wer weiter oben liest.

**Themenliste** [steht, sichtbar ab J6a3], erreichbar über das Symbol im Kopf:

- Jede Zeile zeigt Titel und letztes Datum, angepinnte zuerst, dann die zuletzt benutzten. Die Suche geht nur über Titel.
- Das Menü einer Zeile hat Umbenennen, Anpinnen und Löschen. Die Rückfrage vor dem Löschen sagt, was verschwindet: wie
  viele Gespräche, von wann bis wann, und was Iris davon zusammengefasst hat. Und sie sagt, was bleibt. Ältere
  Nachrichten daraus, die schon wieder im Chat stehen, verschwinden dort mit; ein neuer Titel steht auch im Trenner.
- Darunter stehen unter "Ohne Thema" Gespräche, die zu keinem gehören, mit ihren ersten Worten. Sie lassen sich in ein
  Thema oder ein neues verschieben, oder löschen.
- Ein Tipp öffnet zum Lesen, am neuesten Ende; Älteres kommt beim Scrollen von selbst. Lesen schickt nichts ans Modell,
  erst "Hier weitermachen" tut das.

## 11. Heute, ganzer Tag

![Ganzer Tag: Anfang und Ende hell, Ende dunkel](design/now/whole-day.png)

Der ganze Tag ist Heute in voller Länge, geöffnet im Panel der Vorschau [Bestand seit J4b, `DayPanel`]: ohne ✓ und ✕, unten
"Schließen". Er öffnet in der Höhe Groß, denn in der Teilhöhe wäre kaum mehr zu sehen als das Wetter. Er öffnet nie von selbst, auch nicht auf "Was steht heute an?": Die Antwort bleibt im
Chat. Eine Frage von Iris nimmt seinen Platz ein, und auch Vorschläge schließen ihn. Die Zurück-Geste schließt ihn. Abschnitte in fester Reihenfolge (`WholeDay`, ohne Android und
nur aus Daten, Uhrzeit und Zone):

1. Wetter: Fläche wie aufgeklappt, mit Stundenverlauf (`WeatherHourlyChart`).
2. Als Nächstes: die nächste Stunde, der nächste Termin, die nächste Erinnerung. Ist heute nichts davon übrig, womit
   morgen beginnt. Timer und Wecker stehen nur unter "Läuft".
3. Stundenplan: alle Stunden des Tages, auch vergangene, und Prüfungen ohne Uhrzeit. Ausfall, Änderung und Prüfung stehen
   wie im Kopf als Wort im Titel, Ausfall zusätzlich durchgestrichen und mit eigenem Symbol, nie nur als Farbe.
4. Termine, auch vergangene.
5. Fällig: Überfälliges mit Datum, Aufgaben für heute, Hausaufgaben bis zum nächsten Schultag (Abschnitt 5).
6. Läuft: Timer mit Restzeit, der nächste Wecker, die nächsten drei Erinnerungen bis morgen.

**Leer, nicht eingerichtet und nicht lesbar sehen verschieden aus.** Ist etwas leer oder nicht eingerichtet, fehlt der
Abschnitt. Konnte eine Quelle nicht gelesen werden, steht dort eine Zeile mit dem Grund und, wenn es helfen kann,
"Nochmal", dazu der letzte Stand: "Stundenplan nicht erreichbar, Stand 07:40". Fehlte der Stundenplan still, sähe es nach
schulfrei aus. Solange gelesen wird, steht das ebenso da, auch wenn es einen Stand von vor gestern gibt: Der zählt nicht als heute.
Klingelt ein Timer von Iris vor dem Wecker, nennt Android den Wecker nicht, und die Zeile sagt das. Gibt die Schule Hausaufgaben nicht frei, steht auch das nur
hier und nicht im Kopf, denn ändern kann die Person es nicht. Ein Abschnitt wird nie mit Platzhaltern gefüllt.

Zeilen: mindestens 48 dp, 14 dp Ecken, Symbol, Zeit in Ziffern gleicher Breite, Titel höchstens zwei Zeilen, bei Hausaufgaben
sechs. Ein Tipp auf einen Termin öffnet den Kalender an diesem Tag, auf eine Aufgabe Tasks.org, auf Timer und Erinnerung
das Menü. Stunden, Hausaufgaben, der Wecker und Aufgaben eines Servers sind keine Knöpfe. Eine eigene Vorschau je Ding kommt
mit 2.10. Die Daten kommen aus denselben Capabilities wie die Werkzeuge des Modells. Ein leerer Tag zeigt nur das Wetter
und die Zeile "Heute keine Termine" (`glance_no_events`).

**Einrichtung** (J5) nutzt die bestehenden Bausteine (`StepScaffold`, `WelcomeStep`, `OrionCtaButton`) und dieselben
Begriffe; sie bekommt kein eigenes Design. Fünf Seiten: Willkommen, Online-KI, Sprache, Zuverlässig klingeln, Fertig.
Zwei gleichwertige Wege ("Weiter", "Ohne Online-KI") stehen als zwei gleich große Knöpfe nebeneinander, bei großer Schrift
übereinander. "Fertig" ordnet in zwei benannte Gruppen, was geht und was aus oder offen ist, ohne es nur an einer Farbe
oder einem Symbol festzumachen.

## 12. Bausteine im Überblick

| Baustein | Stand | Paket |
|---|---|---|
| `ChatBubble`, `WorkLine`, `OrionMessageEntrance`, `ChatFollow`, `groupLines` | Bestand | J1 |
| `CollapsingTopBarScaffold` (Nested Scroll, Einrasten) | Bestand, auf `CollapsibleHeaderLayout` umgestellt | J2 |
| `ChatWithToday`, `TodayHeader` (aufgeklappt, Leiste) | Bestand | J4 |
| `TodayReader`, `UpNext`, `WholeDay`, `Lookup` (`app.iris.today`): was der Tag bringt, ohne UI | Bestand | J4 |
| `DayPanel` (Ganzer Tag) in `PanelFrame` (das Panel ohne seinen Inhalt) | Bestand | J4 |
| `IrisMotion` (drei Stufen) | neu | J2 |
| Kompakte Menüseiten (`PageHeader`, Tabs im `belowHeader`, `QuickTimers`) | Bestand | J3 |
| `SequenceAhead`, `SequenceEditor` (Timer-Abfolgen) | Bestand | 2.11 |
| `PreviewPanel` (nicht modal, drei Höhen, gefragt, wartet oder bestätigt, Zeile mit dem gültigen Ja, Streifen auch beim leeren Start) | Bestand | 0.5b |
| Wartezeile und zwei Vorschauen zugleich | neu | 2.2 |
| Streaming in der Iris-Blase, gesprochener Teil bleibt stehen | Umbau `ChatBubble` | 0.6, 0.6b |
| Zwischensätze, Schritte des Core in der Arbeitszeile | Bestand | 1.9 |
| `SendOrStop` (Stopp-Knopf in der Eingabeleiste), `StoppedCard` (Hinweis "Gestoppt") | Bestand | 1.10 |
| Hinweis-Zeile mit Rückgängig (`NoticeLine` in `app.iris.ui`) | steht, sichtbar ab J6a3 | J6b2, danach 2.2 und Roadmap E2 |
| `DiffList` (Zeichen, Farbe, Wort, Bewegung) | neu | 2.2 |
| Markdown-Renderer (Blasen und Editor) | `NoteTextView` in `app.iris.ui.markdown`, Leser `app.iris.markdown`; noch auf keiner Seite | 2.3b |
| `TalkDivider`, `EarlierRow`, `PullToEarlier` (`app.iris.ui.earlier`) | stehen, sichtbar ab J6a2 | J6b1 |
| Themenliste und Leseseite (`app.iris.ui.topics`) | stehen, sichtbar ab J6a3 | J6b2 |
| Ansichten in der Vorschau | neu | 2.10 |
| `DialItem` (Regler mit benannten Stufen) | Bestand | 1.13c |
| Unterseiten der Einstellungen mit Farbe und Symbol | Bestand: `SettingsScreenScaffold` mit `partOf`; ohne findet es das Aussehen über den Titel der Seite | 1.13c |
| Snackbar auf Einstellungsseiten ("Rückgängig", "Jetzt verwenden") | im Gerüst `SettingsScreenScaffold` (`bar`); Löschen mit "Rückgängig" über `UndoBar`; "Jetzt verwenden" über die Snackbar der Seite Persönlichkeit | 1.24, 1.13c, 1.21 |
| `FormatBar` (Leiste über der Tastatur) | steht, Teil von `NoteTextView` | 2.3b |
| `TaskRow`, `taskLines`, `taskOverview`, `TaskColorChoice`, `TaskSort` (`app.iris.tasks`) | stehen, noch auf keiner Seite | 2.5a |
| `SortSheet`, `SearchPage`, `SelectionBar`, `DayWords` (`app.iris.ui.list`, für Notizen und Aufgaben) | Bestand, auf der Notizseite | 2.3a |
| `NotesView`, `NotesBrowser`, `PathBar`, `FolderList` (`app.iris.notes`) in `LibraryFrame` | Bestand; Kopf und Reiter teilt sich die Seite mit den Listen | 2.3a |
| `PageHeader` mit Knöpfen in der Leiste (`actions`), `headerStrip` unter Reitern und Pfad | Bestand | 2.3a |

## 13. Vorläufig entschieden

Die Person hat am 22.12.2026 der Richtung dieses Entwurfs zugestimmt, die Fragen 1 bis 7 aber nicht einzeln beantwortet;
Frage 8 kam bei der Prüfung dazu, die Fragen ab 9 mit den Skizzen einzelner Seiten.
Bis dahin gilt der Vorschlag in der dritten Spalte. Eine andere Antwort ändert diese Tabelle und die Stelle mit
derselben Nummer im Text.

| Nr. | Frage | Vorläufig gilt | Alternative | Betrifft |
|---|---|---|---|---|
| 1 | Bleibt "Iris" in der eingeklappten Leiste? | Nein. Dort steht der Tag (Wetter, nächstes Ereignis), der Name nur im offenen Kopf. | "Iris" links, der Tag daneben; auf 320 dp bleibt dann kaum Platz für das Ereignis. | J2 |
| 2 | Gehen Karten über die volle Breite? | Ja. Mit dem Abstand der Blasen blieben auf 320 dp nur 240 dp, etwa für einen Stundenplan. | 48 dp Abstand wie bei Blasen. | J1 |
| 3 | Wann startet der Chat leer? | Nach einem Neustart der App und nach der Pause, nach der auch ein neues Gespräch beginnt (Paket 1.8, Richtwert 30 Minuten). So passen Anzeige und Kontext zusammen. | Jedes Mal, wenn die App in den Vordergrund kommt; so liest sich ADR 0009, Entscheidung 8. | J6b |
| 4 | Ein Menü oder zwei? | Zwei, wie heute. Das zweite heißt ab Paket 2.4 "Aufgaben & Notizen", weil Listen dann Aufgabenlisten sind. | Ein Menü mit vier Tabs. | J3, 2.5 |
| 5 | Was heißt "Thema"? | In der UI nur das, worüber man mit Iris redet. Was sie sich in Themen-Dateien merkt (Roadmap E1), heißt dort "Gedächtnis". | Anderes Wort für Gesprächsthemen. | J6b, Roadmap E |
| 6 | Zeigt die Vorschau auch das fertige Ergebnis ohne Markierungen? | Nein, nur die Änderungen. Ein Umschalter kommt, wenn sich in 2.2 zeigt, dass große Umbauten sonst unlesbar sind. | Umschalter von Anfang an. | 2.2 |
| 7 | Welche Farbe haben die Blasen der Person? | Der helle Farbton von heute (`primaryContainer`). | Kräftig (`primary`), näher an Messengern, mit manchen Farbpaletten grell. | J1 |
| 8 | Wann klappt der Kopf in einem langen Gespräch wieder auf? | Am oberen Ende der Liste oder per Tipp auf die Leiste. So bleibt beim Nachlesen der ganze Platz für den Chat. | Sofort, sobald man zurückscrollt. | J2 |
| 9 | Wo steht die Persönlichkeit? | Als eigene Kachel in den Einstellungen, damit man sie findet. | Als Abschnitt auf der Seite KI-Assistent. | 1.13c |
| 10 | Wie heißt die App, wenn ein anderer Charakter spricht? | Weiter Iris, auch im Kopf und beim Aktivierungswort. Der Name des Charakters steht nur auf der Seite Persönlichkeit. | Der Name des Charakters steht auch oben im Chat. | 1.13c |
| 11 | Zeigt jeder Regler einen Beispielsatz? | Ja, einen kurzen je Stufe, fest im Charakter hinterlegt (`example`), also ohne Kosten. Er geht nie ans Modell. | Nur die Beschreibung. | 1.13a, 1.13c |
| 12 | Wie beginnt man, eine Notiz zu bearbeiten? | Tipp in den Text, der Cursor steht gleich dort, oder Tipp auf den Stift. | Nur der Stift; dann öffnet ein versehentlicher Tipp nie die Tastatur. | 2.3b |
| 13 | Zeigt die Liste Unteraufgaben sofort? | Nein, eingeklappt mit "1 von 3". Ein Tipp darauf zeigt sie zum Abhaken. | Immer offen; lange Listen werden dann schnell unübersichtlich. | 2.5a |
| 14 | Wohin geht ein erledigter Eintrag? | Nach zwei Sekunden nach unten zu "Erledigt", eingeklappt. | Er bleibt durchgestrichen an seinem Platz, bis man aufräumt. | 2.5a |
| 15 | Kann man Aufgaben durchsuchen? | Ja, in allen Listen auf einmal, wie bei den Notizen, auch Erledigtes. | Keine Suche; man fragt Iris. | 2.5a |
| 16 | Wo pinnt man eine Notiz an? | In der offenen Notiz, mit der Nadel oben neben dem Löschen. Sie wirkt sofort. | Auch in der Auswahl der Liste, für mehrere auf einmal. | 2.3a |
