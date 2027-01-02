# Integrationen

Teil der Design-Linie, ergänzt `docs/DESIGN.md`. Gilt für die Pakete F2 (Seite) und F3 (Metrolist). Bilder sind
Render-Tests mit erfundenen Servern (`V2UiRenderTestIntegrations`).

**Wörter.** Was MCP "Tool" nennt, heißt hier "Aktion". "MCP" und "Server" stehen nur dort, wo man eine Adresse eingibt,
denn wer das tut, sucht genau diese Wörter.

| Liste hell | Liste dunkel | Eine Integration hell | Eine Integration dunkel |
|---|---|---|---|
| ![](now/integrations-light.png) | ![](now/integrations-dark.png) | ![](now/integration-light.png) | ![](now/integration-dark.png) |

## Liste

- Je Integration eine Zeile: Name, wohin die Anfragen gehen ("Auf diesem Handy" oder der Name des Rechners), und wie sie
  steht. Der Ort steht immer da, nicht nur beim Anlegen.
- "Nicht erreichbar" ist kein Alarm und nicht rot: Eine App, die nicht offen ist, antwortet nicht.

## Eine Integration

- Oben, was die Person tun muss (Token fehlt, zu viele Aktionen), dann Verbindung, "Benutzen" und "Zuletzt benutzt".
- **Aktionen in vier Gruppen:** liest nur, ändert etwas, löscht oder überschreibt, ohne Angabe. Die Einteilung ist das
  Wort des Servers. Sie sortiert und erlaubt nichts; das steht darunter.
- **Ein Schalter je Aktion** für an und aus. Ein Tipp auf die Zeile zeigt die ganze Beschreibung und die drei Stufen:
  fragt vorher, ohne Rückfrage, aus. Neu ist immer "fragt vorher".
- **Nur die Gruppe "liest nur" lässt sich im Ganzen freigeben.** Bei allem anderen entscheidet man einzeln.
- Was löscht, kann nie ohne Rückfrage laufen. Der Punkt bleibt sichtbar, mit dem Grund.
- Hat der Server eine freigegebene Aktion geändert, steht "Geändert, fragt wieder vorher" in der Zeile, bis die Person
  neu entscheidet.

## Formular

- Name, Adresse, Token. Das Fenster bleibt aus Bildschirmfotos heraus, das Token wird nie vorausgefüllt.
- Die Zeile unter den Feldern sagt, was gleich passiert: wohin die Daten gehen, ob das Token bleibt, oder was falsch ist.

## Geführte Einrichtung (Metrolist)

| Hell | Dunkel | Metrolist antwortet nicht |
|---|---|---|
| ![](now/metrolist-light.png) | ![](now/metrolist-dark.png) | ![](now/metrolist-closed.png) |

- Steht unter "Neu verbinden", bis Metrolist einmal geantwortet hat. Danach gibt es nur noch die Seite der Integration.
- Erst "In Metrolist", dann "In Iris". Was in Anführungszeichen steht, sind die Beschriftungen von Metrolist selbst
  (aus dessen Sprachdateien, Stand 2. Januar 2027). Ändert Metrolist sie, ändern wir sie hier.
- Die Schritte sind keine Knöpfe und haben keinen Haken: Iris kann nicht sehen, was dort eingestellt ist.
- Das getippte Token bleibt nach einem Fehler stehen, denn Metrolist zeigt es nur einmal. Beim Verlassen ist es weg.
- **Am Anfang sind nur zwölf Aktionen an** (`KnownApp`): suchen, abspielen, Warteschlange, Playlists, Schlaftimer. Alle
  anderen sind aus, auch solche, die Metrolist später dazubekommt. Die Seite der Integration sagt das.
