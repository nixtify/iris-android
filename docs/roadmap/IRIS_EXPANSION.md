> Fortschreibung 03.11.2026: Der spätere Nutzerauftrag ergänzt optionales Lumo direkt im
> eingebetteten normalen Webclient, ohne zusätzlichen API-Server/Early Access. Frühere No-LLM-
> Vorgaben gelten für den weiterhin verfügbaren klassischen Modus. Aktueller Stand/Abnahme:
> `.ai/CONTEXT.md`, `IMPLEMENTATION_STATUS.md`, `docs/LUMO_INTEGRATION.md`.
> Frühere Meilensteine sind durch den neuen Einbau nicht automatisch abgeschlossen.

# Fortschreibung: Sprachhülle, Musik und eigene Aktionen

Der nachfolgende historische Plan wurde durch den jüngsten Nutzerauftrag erweitert. Die frühere
Entscheidung „Musikerkennung nur planen“ ist **aufgehoben**: Iris enthält jetzt Audile/SongRecs
GPL-Fingerprint-Kern und einen optionalen Shazam-kompatiblen Abgleich, keine zweite App-UI.
Siehe [Musikvertrag](../MUSIC_RECOGNITION.md) und [reale Fähigkeiten](../CAPABILITIES.md).
Eigene Datenaktionen für Apps/Web/öffentliche Kurzbefehle und Android-Einstellungspanels sind
implementiert. Apps wie ComiQ werden nicht ohne dokumentierten Vertrag als integriert bezeichnet.

Nächste Stufen: Tasks.org-Provider mit echten Rechten und Versionsprüfung; persistente Timer mit
AlarmManager/Neustartmodell; lokale Notizablage; angekündigte RemoteInput-Antworten nur an reale
Notification-Aktionen mit Entwurf/Bestätigung. Usage/Kiyori/Untis benötigen veröffentlichte Daten-
verträge; deren Repositories bleiben unangetastet. Anschließend Sprachpaket-Registry mit messbaren
Korpusständen je Capability und manuell geprüften Datenupdates, keine heruntergeladenen Programme.

## Zusätzliche Ideen, noch nicht implementiert

- „Zurück zu meinem Buch/Manga“ als eigene Datenaktion mit mehreren eigenen Sprachvarianten.
- Mehrere Medienplayer aktiv: bewusste Playerwahl statt zufälliger Session, Podcasts/Seek/Lautstärke.
- Kalender ändern/löschen mit Vorher/Nachher-Entwurf, Serien-/Zeitzonenregeln und Rücklesen.
- Einheiten/Währungen mit klarer Offline-/Kursdatenquelle, Akku-Ladezielhinweise nur ohne Dauerpolling.
- Aufgabenlisten/Einkaufsliste/Notizen aus echten Providern mit kontrolliertem Schreibvertrag.
- Barrierefreiheit, große Schrift, Hardware-Mikrofontaste; Latenz-/RAM-/Akku-Messung am Pixel.
- Mehrstufige Automationen nur aus expliziten, berechtigungsgeprüften Handlertypen. Systemtoggling
  bleibt durch Android eingeschränkt; Einstellungen öffnen ist kein bestätigter Zustandswechsel.

---

> Neueste Entscheidung zur Musikerkennung: **nur planen**, keine Implementierung/Einbettung.
> Audile `RecognitionControlService` ist nicht exportiert; geprüfte Deep Links öffnen Activities und
> liefern keine öffentliche Erkennungsantwort an Iris. Für Inline-Erkennung wäre ein eigenes Modul
> oder ein angepasster Audile-Fork nötig. Beides aktuell zurückgestellt. GPL-3.0; Quellenprüfung:
> https://github.com/AudileTeam/Audile/blob/master/app/src/main/AndroidManifest.xml
> und `app/…/di/AppDeeplinkRouter.kt`. Keine Musikerkennungs-App durch Iris starten, kein Audio senden.

# Iris: natürlicher, kontextfähiger Assistent – Ausbauplan

Stand: 02.11.2026. Neuer Nutzerauftrag; ergänzt PLAN.md und ersetzt die bisherige lineare
Meilensteinreihenfolge für den jetzt gewünschten Fähigkeitsausbau. Kein LLM zur Laufzeit.
AI Usage und Kiyori **nur lesend untersuchen, keine Änderungen in deren Apps/Repositories**.
Musikerkennung zunächst durch Öffnen einer vorhandenen Erkennungs-App; Iris lädt kein Audio hoch.

## Ziel und überprüfbare Grenzen

STT → begrenzte Sprachkorrektur → Absicht/Slots → Dialogzustand → kontrollierter Adapter →
strukturierte echte Ergebnisse → lokalisierte Antwortvorlage → Marmalade TTS.
Antwortvorlagen dürfen Werte formulieren, niemals Aktionen oder Daten erfinden. Ein Satzspeicher
kann bekannte Aufgaben flexibel ausdrücken; er ersetzt kein allgemeines Weltwissen oder LLM.
Kein Hintergrund-Polling, keine Modellvorladung, keine dauerhaft lauschende App.

Quellenbasis: eigener Code; Android CalendarContract, AlarmClock, MediaSessionManager;
Tasks.org-Manifest; https://github.com/madebycli/AiUsage-Android und https://github.com/madebycli/Kiyori
(nur gelesen). Anbieter-/Android-Schnittstellen vor jeder tatsächlichen Anbindung erneut prüfen.

## Bestand statt angenommener Fähigkeiten

Die generierte Sprachmatrix zeigt **alle deklarierten englischen Dicio-Satzvarianten auch auf
Deutsch**. Es fehlt also nicht pauschal ein englischer Skill: Lücken liegen in Formulierungen,
Dialogführung, Android-Anbindung und Tests. Neue englische/deutsche Befehle werden als feste
Paarfälle getestet. Kalender/Tasks/Anime/Usage sind zusätzliche Iris-Adapter, keine vorhandenen
Dicio-Skills. Kalender war bisher nur erkannt, nicht angebunden.

## Reihenfolge und Abnahme

| Stufe | Lieferumfang | Abnahme |
|---|---|---|
| A – Dialogbasis | Ja/Yeah/Y-A, Nein, Abbruch; Ordinalauswahl; Kontext bei Fehlversuch erhalten; ruhiger Home/Fallback; Grad statt °C | DE/EN-Goldenfälle, Negationen und ungültige Auswahl führen nie zur Aktion; Kontextablauf/Abbruch getestet |
| B – Alltag | Medien, Musik-App/Erkennungs-App, Suche mit Presets, Webseiten, Rechner, Akku | echte Android-Ergebnisse/Fehler; kein Medienerfolg ohne aktive Session; keine erfundenen Suchtreffer |
| C – Kalender | Tages-/Zeitraumfragen, Titel/Datum/Zeit/Dauer, Kalenderwahl, Entwurf und Bestätigung | erst nach neuer Zustimmung schreiben; tatsächliche Provider-Rückgabe lesen; Rechte/Zeitzonen/DST/Mehrdeutigkeit testen |
| D – Uhr/Timer | Google Clock als gewünschter Weckeranbieter, nächste/alle/Datum; belastbare Timer | Schnittstellengrenzen ausdrücklich anzeigen; keine erfundene vollständige Google-Weckerliste; Sperre/Neustart testen |
| E – Aufgaben/Benachrichtigungen | Tasks.org lesen/anlegen, Benachrichtigungen gruppieren/filtern/öffnen; später antworten | Provider-/Intentvertrag verifiziert; RemoteInput nur mit Empfänger+Text und aktueller Bestätigung |
| F – verbundene Daten | AI Usage, Kiyori, Untis | echte freigegebene Quelle, Datenstand und Account/Schule; kein Zugriff auf private fremde App-Dateien |
| G – Datenpakete | versionierte Sprach-/Antwortpakete und mögliches GitHub-Update | reine Daten, Schema/Grenzen/Signatur, Vorschau/Zurücksetzen; keine heruntergeladenen ausführbaren Skills |

Jede Stufe: JVM-Tests, AndroidTest-Kompilierung, APK-Gesamtbuild, dokumentierter Prüfstand und
GitHub-Testfassung. Ohne Gerät keine Pixel-Abnahme melden. Große spätere Blöcke werden nicht durch
Platzhalterknöpfe als fertig dargestellt. Der jeweilige APK-Stand steht in IMPLEMENTATION_STATUS.md.

## A. Dialog und fehlerhafte Erkennung

1. DE und EN: ja, j-a, y-a, ya, yeah, yep, yes, jawohl, okay, mach das; nein, nee, nope,
   nicht machen, abbrechen. Nur vollständige, eindeutige Antworten gelten als Bestätigung.
2. „ja, aber nicht anrufen“, widersprüchliche Antworten und „vielleicht“ bestätigen keine Aktion.
3. Normalisierung kontextabhängig: „Y-A“ darf als Ja gelten, niemals als globaler Ersatz in
   Kontaktnamen, URLs, Nachrichten oder Termintiteln. Originaltranskript bleibt sichtbar.
4. Auswahl: „den ersten“, „die zweite Nummer“, „Kontakt drei“, „Nummer zwei“, „the first one“,
   „number two“; mehrere Nummern in einer Antwort und Nummer außerhalb der Liste klären.
5. Kontakte: exakter Name vor vollständigen Worttreffern vor begrenzten Tippfehlerkandidaten;
   keine zufälligen Teilworttreffer; gleiche Telefonnummern nicht mehrfach anbieten.
6. Gleiche Reihenfolge und Nummerierung für Sprache, Chat und Ausführung; mehrere Nummern desselben
   Kontakts explizit unterscheiden; kein Anruf allein aufgrund der Rangfolge.
7. Dialogzustand: erwarteter Slot/Auswahl/Bestätigung, konkrete Kandidaten, Herkunft, Gültigkeitsdauer,
   Wiederholungen. Fehlversuche behalten den Zustand; „abbrechen“ löscht ihn. Neue klare Aufgabe
   unterbricht alte Aufgabe kontrolliert; ein späteres „Ja“ bestätigt keine alte Aktion.
8. Später: „nein, den zweiten“, „doch morgen“, „eine Stunde später“, „wiederhole die Auswahl“,
   „zurück“, „nochmal“, „was wolltest du wissen?“, „genau der“, nur bei eindeutigem Bezug.
9. Kontext ist lokal, zeitlich begrenzt, wächst nicht unbegrenzt. Keine gesprochenen Kontaktdaten
   oder Nachrichten in Diagnose-Logs. Nach Prozessende keine ausstehende Zustimmung wiederverwenden.
10. Fuzzy-Zahlen später getrennt: halb sieben, Viertel nach, sieben dreißig, 7:30, dreizehn Uhr,
    Zahlendreher/ASR-N-Best. Bei 7/17 oder ungültigen Zeiten nachfragen, keine aggressive Autokorrektur.

## B. Antwortsystem und Sprache

- Keine Wetter-/Timer-Beispielwerbung in jeder Fehlantwort und kein Standardblock „nicht verstanden“.
  Ohne Kontext kurze Rückfrage nach der konkreten Aufgabe; mit Kontext den fehlenden Slot nennen.
- Intent-Erkennung und Antwortvorlagen bleiben getrennte Kataloge. Viele Antwortvarianten erhöhen
  nicht automatisch die Erkennungsabdeckung; beides braucht eigene Korpora und Negativfälle.
- PersonaPack bleibt Fakten-/Situationsgrenze. Varianten für Erfolg, Übergabe, unbestätigt, kein
  Treffer, fehlendes Recht, unvollständige Daten, Rückfrage und Abbruch getrennt.
- Variation ohne direkte Wiederholung; kurze/ausführliche Antwort später als relevante Einstellung.
  Kurze Standardantwort, Details auf Nachfrage. Kein Erfolg vor der Aktion; ein Zwischenstatus darf
  „Ich prüfe …“ sagen, niemals vorab „erledigt“.
- Temperaturen „vier bis zehn Grad Celsius“, Prozentwerte „acht Prozent“, Zeiten „um dreizehn Uhr“,
  Dauer „zwei Stunden und zehn Minuten“; Dezimalzeichen zur Sprache passend. URLs/Namen nicht durch
  generelle Textersetzung beschädigen. Fachliche Einheiten zentral und getestet.
- Optional offline mit lokalem LLM Trainingssätze **vorab erzeugen**, dann prüfen und als Daten
  versionieren. Kein Sprachmodell im installierten Laufzeitpfad nötig. Hundert Varianten je Absicht
  nur bei Qualitätsgewinn; Bausteine ermöglichen viele Antworten bei geringem Speicherbedarf.
- Korpus enthält Paraphrasen, STT-Fehler, Wortumstellungen, Negationen, Satzgrenzen und Mehrdeutigkeit.
  Messwerte: Treffer/Fehlaktionen/unerwünschte Bestätigungen, p50/p95 Parser-Latenz, Speicherbedarf.

## C. Funktionskatalog / großes Cheat Sheet

Status und konkrete Beispiele der jeweils gelieferten Fassung zusätzlich in CAPABILITIES.md.
Zielbeispiele sind **keine Behauptung, dass alle schon funktionieren**.

| Bereich | Zielbeispiele und Differenzierung |
|---|---|
| Uhr/Datum | Wie spät ist es? Welcher Wochentag ist morgen? Wie viele Tage bis Freitag? Datum/Zeit explizit |
| Akku | Wie viel Akku habe ich? Lädt das Handy? Wie lange reicht er? Letzte Frage nur mit echter OS-Prognose |
| Taschenlampe | an, aus, einschalten, ausschalten; Helligkeit nur bei Hardware-API, Fehler bei belegter Kamera |
| Rechner | plus/minus/mal/geteilt, Klammern, Potenzen, Quadratwurzel, Prozent von, Dezimalkomma, negative Zahlen; niemals unbekannte Operation als Plus deuten |
| Rechner später | Mehrwertsteuer, Rabatt, Trinkgeld, Einheiten, „und davon zehn Prozent“ mit konkretem Ergebnisbezug |
| Suche | Suche X; suche mit Google/Bing/Brave/Startpage/DuckDuckGo/Ecosia/Qwant; Standardanbieter wählbar; Browserübergabe ist kein vorgelesenes Suchergebnis |
| Webseiten | Öffne wikipedia.org; öffne diese Seite; nur http/https, keine javascript/file/intent-URLs aus gesprochenen Befehlen |
| Apps | Öffne Spotify/Untis/Tasks/AI Usage/Kiyori; App-Auswahl bei Namenskonflikt, installiert/gestartet unterscheiden |
| Musik spielen | Spiele Musik; spiele Titel/Interpret/Album/Playlist X; bevorzugte App; Android MEDIA_PLAY_FROM_SEARCH, Erfolg nur als Übergabe melden |
| Musikerkennung | Welches Lied läuft? Erkenne Musik; installierte Erkennungs-App wählen/öffnen. Iris nimmt dafür kein Audio auf und behauptet keinen erkannten Titel |
| Medien | Pause, weiter, nächstes/voriges Lied, was läuft, Interpret/Album, Wiedergabe-App wählen; aktive Sessions/fehlenden Benachrichtigungszugriff erklären |
| Medien später | Lautstärke, Stummschaltung, springe vor/zurück, Wiedergabeposition; nur tatsächlich unterstützte Controller-Aktionen |
| Timer | zehn Minuten, Timer „Nudeln“, Restzeit, alle Timer, welcher läuft zuerst, Pause/Fortsetzen/Abbrechen, verlängern, umbenennen; gesperrt/Prozessende/Neustart |
| Wecker | stelle morgen 13 Uhr, nächster Wecker, wann morgen, welche Wecker, öffne Weckerliste, ändere/lösche konkreten; einmalig/werktags/wochentags unterscheiden |
| Kalender lesen | Habe ich morgen Termine? Was ist am Donnerstag? Wann ist der nächste? Von wann bis wann? Ganztags, mehrere Kalender, privat/ausgeblendet |
| Kalender schreiben | Erstelle Donnerstag 18:30 „Training“ für eine Stunde; Titel/Zeit/Dauer/Kalender bestätigen; Korrektur vor Speichern; später ändern/löschen mit Bestätigung |
| Verfügbarkeit | Habe ich morgen Zeit? Zeitfenster gegen vorhandene Kalender prüfen; leere Liste heißt nur keine gemeldeten Termine, keine garantierte freie Zeit |
| Tasks.org | Aufgaben heute/morgen/überfällig; Aufgabe erstellen, Fälligkeitszeit, Liste, Priorität, erledigen, verschieben; Änderungen jeweils eindeutig bestätigen |
| Notizen | Notiz erstellen, suchen, vorlesen, ändern/löschen; lokaler Speicher oder explizite App-Anbindung |
| Anrufen | Ruf Anna an; welche Anna? den ersten; ja/yeah/Y-A; nein; Abbruch; keine falschen Kontakte automatisch anrufen |
| Benachrichtigungen | Was ist neu? Nur WhatsApp; welche Chats? Lies die zweite; öffne sie; Gruppenzusammenfassungen nicht doppelt zählen |
| Antworten später | Antworte Anna in WhatsApp „Bin in zehn Minuten da“; Empfänger/App/Chat/Text vorlesen und bestätigen; nur frische verfügbare RemoteInput-Aktion, kein Versand bei veraltetem Bezug |
| AI Usage | Codex/Claude, Account, fünf Stunden/Woche, verbleibend/verbrauchtes Limit, nächster gemeldeter Reset; gemeldeten Zeitpunkt von Community-Prognosen trennen |
| Reset-Prognosen | nächster geschätzter Reset, letzte Beobachtung, Quelle/Stand/Zeithorizont; acht Prozent nur wenn die Quelle exakt diese Wahrscheinlichkeit liefert, nie selbst erfinden |
| Kiyori | Welche Anime erscheinen heute/morgen? Was von meiner Liste? Nächste Folge/Uhrzeit; Zeitzone, Spoiler, angemeldete Nutzerliste unterscheiden |
| Untis | morgiger Stundenplan, nächste Stunde/Raum/Lehrkraft, Ausfall, Vertretung, Hausaufgaben bis morgen, Mitteilungen; Konto/Schule und Aktualität nennen |
| Wetter | Ort/Datum/Stunde/Zeitraum, hier-Bezug im Satz, Jacke/Schirm, Datenstand; weiterhin ausschließlich Breezy |
| Bestehende Dicio-Skills | Navigation, Liedtext, Übersetzung, Witze, App-Start, Rechner, Benachrichtigungen; DE/EN-Parität pro Satzgruppe und tatsächlicher Geräteprüfung |

## D. Google Clock: technische Entscheidung

Android `AlarmClock.ACTION_SET_ALARM` kann Stunde/Minute und wiederkehrende Wochentage übergeben,
aber **kein beliebiges Datum für einen einmaligen Wecker**. EXTRA_DAYS wäre Wiederholung, kein
korrekter Ersatz für „einmal morgen“. Für die nächste tatsächliche Vorkommnis ist eine Übergabe möglich;
für abweichendes Datum nur ehrliche Rückfrage/Öffnen der Uhr-App. Keine stillen wöchentlichen Wecker.

`AlarmManager.getNextAlarmClock()` meldet nur den nächsten Alarm des Systems, keine vollständige
Google-Clock-Liste. „Alle Wecker“ öffnet die Liste in der Uhr-App; gespeicherte Iris-Übergaben wären nur
ein Anfrageverlauf, keine verifizierte Weckerliste. Ein schon vorhandener gleicher nächster Wecker
belegt ebenfalls keinen neu angelegten zweiten Wecker. Bestätigung immer entsprechend begrenzen.

Google Clock (`com.google.android.deskclock`) muss installiert sein; kein Play-Services-Zwang für Iris.
Anbieter im relevanten Wecker-Menü sichtbar, kein heimlicher Wechsel zum internen AlarmManager.
Bestehende native datierte Iris-Wecker zur Migration sichtbar/entfernbar erhalten, Quellen/Testtools
nicht löschen. Ein Backendwechsel darf alte Alarme weder doppeln noch verschwinden lassen.

Bisherige Dicio-Timer sind prozessgebundene Countdown-Objekte. Das ist keine belastbare Zusicherung
für Prozessende/Neustart. Für vollständige Timer separate persistente, getestete Terminierung oder
explizite Uhr-App-Übergabe; bei letzterer kann Iris keine fremde Restzeit erfinden.

## E. Datenquellen ohne Änderungen an fremden Apps

- AI Usage: README bestätigt Codex/Claude-Konten, echte Anbieterfenster und getrennte öffentliche
  Reset-Schätzungen. Tokens gehören der Usage-App und werden von Iris nicht aus deren Speicher gelesen.
  Erst vorhandenen exportierten Provider/Intent prüfen. Ohne solchen Vertrag App öffnen; kein automatisches
  Auslesen privater Daten, kein Accessibility-Scraping, keine erfundenen Restkontingente.
- Kiyori: AniList-Client, Kalender und FOSS-Variante vorhanden. Bestehende Deep Links/öffentliche Daten
  prüfen. Eigene öffentliche AniList-Abfrage wäre separate transparente Netzfunktion mit API-Bedingungen,
  keine Übernahme der angemeldeten Kiyori-Liste. Nutzer möchte dort keinerlei Codeänderung.
- Untis: konkreten Schul-/Firmenserver, Kontotyp und freigegebene API/iCal-Quelle brauchen. Keine private
  API ohne Vertragsprüfung zusagen. Zugangsdaten erst bei tatsächlicher Anbindung lokal/Keystore; nie
  im Repo. Eigene und fremde Konten strikt trennen, keine Daten des Bekannten ohne dessen Einrichtung.
- Tasks.org: im aktuellen Upstream exportierte API unter `content://org.tasks.api/v0/tasks`
  mit READ_TASKS/WRITE_TASKS gefunden (`kmp/…/org/tasks/api/TasksContract.kt`, `TasksApiProvider.kt`).
  Der Provider lehnt SQL-Selection ab; Parameter im URI/Bundle und Versionsprüfung verwenden.
  Kompatibilität der tatsächlich installierten Version, Datumssemantik und Rechte noch prüfen. „App öffnen/Entwurf“ ist noch kein bestätigter Datenzugriff oder gespeicherte Aufgabe.
- Benachrichtigungen: expliziter Android-Listenerzugriff, nur aktuelle aktive Daten, keine Nachrichtentexte
  loggen. Keine dauerhafte Eigen-Pollschleife. Systembindung und Zugriff jederzeit abschaltbar.

## F. Erweiterungspakete später

Zuerst stabile interne Capability-Verträge: ID, Version, Sprachen, Slots, Rechte, Risikoklasse,
Dialogzustände, Handler-ID, Ergebnis-Schema, Antwortsituationen, Korpus und Abnahmetests.
Sprach-/Antwortpakete können JSON/YAML sein, Handlertypen bleiben kompiliert/erlaubnisgeprüft.
GitHub-Updates später nur manuell oder bei sichtbarer App, mit Herkunft/Signatur/Versionsprüfung,
Größenlimits, Vorschau, atomarem Austausch und Rollback. Niemals heruntergeladenen Kotlin-/DEX-/JS-
Code ausführen oder Rechte aus einem Textpaket akzeptieren. Plugins mit neuen Android-APIs benötigen
weiterhin App-Update oder eine explizite Android-Service-Schnittstelle. Jetzt kein Live-Updater.

## G. Tests und Auslieferung

- Pro Capability positive DE/EN-Paare, Negationen, Mehrdeutigkeiten und Kontextsequenzen. Insbesondere
  Anrufwahl → falsche Antwort → den ersten → Y-A; anschließend neues Ja darf keinen zweiten Anruf auslösen.
- Fakten-/Formatierungstests: Grad, Prozent, Uhrzeiten/DST, leere/veraltete Daten; native ICU plus JVM.
- Fake-Provider/Fake-Controller testen Rechte, Null-Cursor, mehrere Kalender, fehlende Sessions und
  bestätigungsgebundene Schreibvorgänge. Android-Instrumentierung als kompilieren/ausgeführt ausweisen.
- Pixel: reale STT-Fehler sammeln, Benachrichtigungszugriff, WhatsApp/MediaSession, Google Clock,
  Sperre/Neustart, Mikrostopp/Audiofokus, Leerlauf, p50/p95 messen. Keine NPU-Nutzung behaupten.
- APK via GitHub-Prerelease; Quellen/Plan/Prüfbericht pushen, main bleibt unberührt, keine APKs/Schlüssel
  committen. Stabile Signierung bleibt eigener Infrastrukturpunkt; bestehende CI-Signaturen können
  eine Neuinstallation mit Datenverlust erfordern.

## H. Historischer Audile-Vertrag, durch Fortschreibung oben ersetzt

Kein Activity-Shortcut als Ersatz. Die unveränderte installierte Audile-App bietet im geprüften
Stand keinen exportierten Recognize-and-return-Vertrag. Ihr RecognitionControlService ist privat;
Boot-/Widgetreceiver und interne Deep Links sind keine dafür geeignete Ergebnis-API. Keine Umgehung
von Androids Sandbox. Der Nutzer hat nach dieser Erklärung entschieden: **vorerst nur planen**.

Zwei spätere Architekturen:

1. **Getrennte App mit öffentlicher, abgesicherter Schnittstelle**: eigener Audile-Fork, explizite
   Bindung nur für eine sichtbare Einmalerkennung, requestId, feste Maximaldauer, Abbrechen und
   authentifizierter Callback mit Titel/Interpret/Quelle/Fehler. Kein Boot-/Hold-Dienst für Iris.
   Iris behält den Chat sichtbar; Mikrofonnutzung und Anbieter-Upload müssen klar freigegeben sein.
   Aktuell kein solcher Fork erzeugt und kein Dienst von Iris gestartet.
2. **Erkennungsbibliothek in Iris**: Audile-Erkennungskern statt dessen gesamte Oberfläche übernehmen;
   Shazam zuerst, später AudD/ACRCloud separat wählbar. Hilt/Room/Kotlin/Rust/JNI-Versionen, Lizenzen,
   Speicher-/Audiofokus und Abhängigkeiten prüfen. Kein zweiter NavHost/Settingsbereich. Dafür war
   vorherige Nutzerentscheidung verlangt und es wurde noch keine Einbettung genehmigt/umgesetzt.

Shazam-Anbindung ist keine zugesicherte offizielle API; Verfügbarkeit/Bedingungen prüfen. AudD und
ACRCloud brauchen normalerweise eigene Konten/Schlüssel beziehungsweise begrenzte Testkontingente.
Alle Anbieter gleichzeitig ohne neue ausdrückliche Auswahl würde unnötig Daten versenden. Ein Ergebnis
muss Provider und echte Trackdaten nennen; kein Treffer/Netzfehler/Abbruch bleiben eigene Situationen.
Vor Umsetzung die jeweiligen Nutzungsbedingungen und GPL-/Native-Teilkomponenten lesen und festhalten.
