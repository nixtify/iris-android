# Orion als UI-Referenz für Iris

Quelle: [RookieEnough/Orion-Store](https://github.com/RookieEnough/Orion-Store), geprüfter Stand [e561e91e9409d9d9b437ab7acf919cd115769d7e](https://github.com/RookieEnough/Orion-Store/tree/e561e91e9409d9d9b437ab7acf919cd115769d7e).

## Lizenz und Umfang

Orion Store wird von RookieEnough und Mitwirkenden unter **GNU GPL Version 3** bereitgestellt. [Vollständiger Lizenztext am übernommenen Quellstand](https://github.com/RookieEnough/Orion-Store/blob/e561e91e9409d9d9b437ab7acf919cd115769d7e/LICENSE). Iris steht ebenfalls unter GPL-3.0.

Die Überarbeitung betrifft UI-Code. Orion-Katalog, Downloads, Installer, Konten und Store-Funktionen gehören nicht zur Integration. Das freigegebene Iris-Logo bleibt erhalten.

Die adaptierten Dateien tragen Quellhinweise und nennen die Änderungen. Der vollständige Lizenztext liegt im App-Asset `licenses/Orion-Store-GPL-3.0.txt`; NOTICE und README nennen Orion ebenfalls. In About ist **„Orion Store · UI-Bausteine — RookieEnough und Mitwirkende · GPL-3.0“** sichtbar. Der Eintrag und die Lizenzangabe sind durch einen UI-Test geprüft.

## Konkrete Codeübernahmen

| Orion-Quelle | Baustein | Verwendung und Anpassung in Iris |
|---|---|---|
| [Common.kt:183](https://github.com/RookieEnough/Orion-Store/blob/e561e91e9409d9d9b437ab7acf919cd115769d7e/app/src/main/java/com/orion/store/ui/Common.kt#L183) | `springClick`, `focusRing` | Gemeinsames Druck-/Fokusverhalten der Einstellungen; Orion-ViewModel-Abhängigkeit durch lokale Haptik ersetzt, Iris-Bewegungseinstellung berücksichtigt. |
| [Common.kt:203](https://github.com/RookieEnough/Orion-Store/blob/e561e91e9409d9d9b437ab7acf919cd115769d7e/app/src/main/java/com/orion/store/ui/Common.kt#L203) | `reveal` | Gestaffeltes Einblenden der ersten sichtbaren Einträge; gespeicherter Animationszustand verhindert Wiederholungen beim Scrollen. |
| [Common.kt:364](https://github.com/RookieEnough/Orion-Store/blob/e561e91e9409d9d9b437ab7acf919cd115769d7e/app/src/main/java/com/orion/store/ui/Common.kt#L364) | `GroupItem` | Gruppierte Dienstwahl im Welcome sowie kompakte Terminzeilen. Form- und Zustandsanimation stammen aus dem übernommenen Code. |
| [Common.kt:379](https://github.com/RookieEnough/Orion-Store/blob/e561e91e9409d9d9b437ab7acf919cd115769d7e/app/src/main/java/com/orion/store/ui/Common.kt#L379) | `CtaButton` | Welcome-Abschluss und Sprachtests mit Material-Expressive-Größentokens und Ladezustand. |
| [Common.kt:391](https://github.com/RookieEnough/Orion-Store/blob/e561e91e9409d9d9b437ab7acf919cd115769d7e/app/src/main/java/com/orion/store/ui/Common.kt#L391) | `MorphShape`, `MorphBlob` | Morphende Material-Polygonformen an den Auswahl-Icons, mit Iris-Bewegungseinstellung. |
| [Swipe.kt](https://github.com/RookieEnough/Orion-Store/blob/e561e91e9409d9d9b437ab7acf919cd115769d7e/app/src/main/java/com/orion/store/ui/Swipe.kt) | `SwipeRow` | Wischen nach links für Bibliothekseinträge; lokale Haptik und TalkBack-Aktion ergänzt. Der Eintrag verschwindet erst nach Iris' eigener Speicheränderung; Undo bleibt bei Iris. |
| [AiChat.kt:258](https://github.com/RookieEnough/Orion-Store/blob/e561e91e9409d9d9b437ab7acf919cd115769d7e/app/src/main/java/com/orion/store/ui/AiChat.kt#L258) | `Entrance`, `UserBubble`, `AiBubble` | Kürzere Eintrittsbewegung, Ausrichtung am Sprecher und kompaktes Antwort-Icon. Iris-Nachrichten und Aktionskarten bleiben erhalten. |

Die Übernahmen liegen unter `presentation/components/orion/`; Anpassungen werden in den Quellköpfen benannt. Iris verwendet weiterhin eigene Daten, Navigation, Dienste und Aktionen.

## Welcome: tatsächliche Einrichtung

Die Einrichtung bietet:

- direkte, persistierte STT-Wahl: eingebautes Marmalade, Android-Standard oder ein bestimmter installierter Dienst;
- Sprache, aktuelles Marmalade-Modell und dessen Installations-/Downloadzustand; vorhandener Iris-Modelldialog für die Modellauswahl;
- direkte TTS-Wahl zwischen Android-Standard und installierten Engines sowie Zugriff auf Stimmen-/Sprachdaten-Einstellungen;
- ausdrückliche Testaktionen für Erkennung und Sprachausgabe, mit Ergebnisanzeige und Abbruch beim Verlassen;
- Berechtigungseinrichtung für Mikrofon, Benachrichtigungen, Kontakte, Kalender, Benachrichtigungszugriff, Assistentenrolle und genaue Erinnerungen, soweit Android sie anbietet.

Ein vorhandener externer Dienst beweist nicht, dass ein eingebautes Modell installiert ist. Ebenso beweist eine installierte TTS-Engine noch keine erfolgreiche Sprachausgabe. Diese Zustände sollen in Einrichtung und Abnahme getrennt geprüft werden.

## Kompaktheit und Bewegung

Die Mikrofon-Ziele behalten ihre Wolkenkontur, erhalten aber eine rundere Material-Grundform und deutlich weniger Dehnung. Uhr-, Termin- und Untis-Karten sollen mehrere Informationen gleichzeitig lesbar halten. Unterrichtsblöcke reservieren keine Höhe mehr proportional zur Stundendauer; lange Raum-/Fachangaben bleiben begrenzt.

## Prüfung · 11. November 2026

- 39 Compose-/Robolectric-UI-Tests mit nativer Grafik auf API 35; 391 JVM-Tests.
- Sprachdienstauswahl, bestehende Einstellungen, Modell-/Testaktionen, Berechtigungsflächen, Wischen mit Undo und TalkBack-Aktion sowie die About-Attribution sind geprüft.
- Ein in den Bildern entdeckter Umbruch der deutschen Schrittanzeige wurde korrigiert und wird auf 320 dp mit 160 % Schriftgröße geprüft. Fehlende externe Dienste, ungetestete Engines und Rückkehr zum Welcome werden berücksichtigt.
- Die Zusammenfassung unterscheidet ausgewählte Dienste von tatsächlich erfolgreichen Sprachtests. Ein Sprach-/Modellwechsel verwirft das alte Testergebnis; laufende Tests enden beim Verlassen.
- Gerenderte Framefolgen zeigen Mikrofon-Öffnung, Fokus und Rückzug sowie Orions Material-Morph und Nachrichteneintritt. Sie sind keine Messung der Bildrate auf einem Telefon.

[Galerie](beta-polish/README.md) · [vollständiger Test- und Buildstand](beta-polish/VERIFICATION.md)

Ein Android-Emulator ist hier nicht installiert (`emulator: command not found`), `/dev/kvm` fehlt und `adb devices` listet kein Gerät. Deshalb sind die Bilder und Animationen Host-Renderings der echten Komponenten. Reale Mikrofon-/TTS-Ausgabe, Passwortmanager, Konten, Overlay-WindowManager und Geräteperformance bleiben Teil der Geräteabnahme.

Eine interne Debug-UI-APK wird mit `-Piris.uiInspection=true` separat als `app.iris.uiinspection` gebaut. Sie ersetzt weder Stable noch die V2-Beta und ist kein vollständiger Assistenz-Build. Die Auslieferung der vollständigen Beta bleibt bis zur Wiederherstellung und Prüfung des kompatiblen trainierten `brain.onnx` gesperrt. Es wird kein Ersatzmodell erfunden, kein Release erstellt und kein App-Quellcode nach main übernommen.

## Build 101: weitere direkte Übernahmen

| Orion-Quelle | Baustein | Verwendung in Iris |
|---|---|---|
| `ui/Settings.kt` `Bento`, `Spinner`, `Hub` | Kachel mit Form-Icon und drehender Eckform, Raster 156 / 268 (hoch + zwei kleine) / 140 / 132 dp | Einstellungs-Übersicht (`OrionBento`, `OrionSpinner`); das Raster wiederholt sich für Iris' zehn Kategorien. Ohne Orions Umsortieren per Ziehen. |
| `ui/Settings.kt` `Page`, `PAGE_RESIZE` | Getönter Seitenkopf mit drehender Form; Kachel wächst in ihre Seite | Alle Einstellungsseiten (`SettingsScreenScaffold`, `OrionPageHero`, `orionSharedBounds`) und die vier Bibliotheksseiten. Der Kopf scrollt mit dem Inhalt weg. |
| `ui/Settings.kt` `HubHeader`, Farbtabelle; `ui/Common.kt` `tonal`, `bleed`, `SectionTitle`, `EmptyState`, `TonalIcon` | Akzentpaare, Abschnittsköpfe, Leerzustand | Einstellungen und Bibliothek. |
| `ui/Sheets.kt` `WelcomeSheet` | Morphende Form hinter dem Logo, zentrierte Überschrift, Punkte als eine Gruppe | Erste Seite der Einrichtung. |
| Idiome aus `ui/MyApps.kt`, `ui/Settings.kt` | `SegmentedListItem` mit `ListItemDefaults.segmentedShapes`, verbundene `ToggleButton`s | Bibliothekszeilen, Tabs, Wiederholung im Editor. |

Erinnerungen, Timer, Listen und Notizen sind Vollbildseiten in der App. Das Assistentenfenster öffnet dafür die App auf dem passenden Tab und schließt sich; es legt keine Seite mehr über andere Apps.
