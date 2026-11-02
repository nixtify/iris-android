## Neue Sprachaktionen und Musikerkennung testen

**Kein Gerätetest wurde hier ausgeführt.** Erst Text, dann dieselben Sätze per Mikrofon testen:

1. „Hallo Iris, kannst du bitte Spotify öffnen?“, „Wettr morgen in Köln“, „Weckre morgen um 13 Uhr“.
   STT-Transkript kontrollieren. Wetter bleibt Breezy; falsche Namen/Orte dürfen nicht geraten werden.
2. Einstellungen → Eigene Aktionen: Name „Manga weiterlesen“, Varianten je Zeile „Manga weiterlesen“ /
   „meine Mangas weiterlesen“, installierte Lese-App wählen. Erst mit Bestätigung testen: „Nein“ führt
   nichts aus, „Yeah“ öffnet das Ziel. Ein kleiner Variantenfehler muss unabhängig vom Schalter nachfragen.
   Gleiche Variante für zwei Aktionen darf nicht gespeichert werden. Speichern selbst startet nichts.
3. Öffentliche Kurzbefehle anzeigen oder „In der App erstellen“. Nur tatsächlich angebotene Aktionen
   auswählen. Kein „Weiterlesen“ versprechen, wenn die Lese-App dafür keine Schnittstelle bietet.
4. „Schalte WLAN aus“, „Schalte mobile Daten aus“, „Flugmodus an“: Android-Einstellungen erscheinen,
   Iris behauptet keinen Schalt-Erfolg. „Ist WLAN an?“ mit dem echten Android-Schalter vergleichen.
   „Öffne WiFi Analyzer“ soll weiterhin die App suchen, kein zufälliges WLAN-Panel.
5. „Welches Lied ist das?“: Erst Online-Hinweis ablehnen, kein Abgleich. Dann neu starten/zustimmen,
   Mikrofon erlauben. Sichtbare 8-Sekunden-Aufnahme → Fingerabdruck → Anbieterantwort. Erfolg nur bei
   realem Titel/Interpret, gegebenenfalls echtem Cover. Ohne Treffer/Netz klare Meldung, keine Erfindung.
6. Musik-Ergebnis: „Suche in YouTube Music“ / Spotify etc. Ein Suchlink darf keine Wiedergabe als
   bestätigt ausgeben. Installierte App-Logos prüfen, ohne App muss neutraler Platzhalter erscheinen.
7. Während Aufnahme/Netzphase Home verlassen, Mikrofonknopf drücken oder neuen Text senden: Aufnahme
   und Request abbrechen, keine nachträgliche alte Antwort und kein Mikrofon im Hintergrund.
8. Einstellungen → Fähigkeiten → Musik erkennen: Online-Freigabe widerrufen. Nächster Versuch fragt
   wieder. Über Iris → Musikerkennung-Lizenz muss GPL/Quellnachweis ohne Netz öffnen.

Keine NPU-Nutzung oder zuverlässige Erkennung vor echtem Pixel-Test behaupten. Datenfluss und
inoffizieller Dienstvertrag: `docs/MUSIC_RECOGNITION.md`. Neun Hauptbereiche; keine neue Setupseite.

## Neue Erweiterung gezielt testen

Keine dieser Geräteprüfungen wurde in der Build-Umgebung ausgeführt.

1. Home: keine Beispielknöpfe. Beliebige unklare Frage soll keinen Wetter-/Timer-Beispielblock sprechen.
2. Kontakte: „Ruf Anna an“ mit mehreren Treffern → unklare Antwort → „den ersten“. Dieselben Nummern
   müssen in Sprache/Chat gelten. Bei der Anrufbestätigung zuerst „nein“ testen; kein Anruf. Danach
   neu beginnen und „Y-A“/„Yeah“ bewusst bestätigen. Reale Anrufe nur an einen geeigneten Testkontakt.
   „Ja, aber nicht anrufen“ darf niemals wählen. Nach „abbrechen“ darf ein neues Ja nichts auslösen.
3. Rechner: „Berechne zwei plus drei mal vier“, „Wurzel aus neun“, „20 Prozent von 80“, „2,5 plus 1,5“.
   Geteilt durch null/unbekannte Operatoren müssen fehlschlagen. Wetter: „Grad Celsius“ hörbar prüfen.
4. Suche: Einstellungen → Fähigkeiten → Suche → Anbieter wählen. „Suche mit Brave nach Kotlin“,
   „Suche nach Pixel 9 mit Startpage“, „Öffne example.org“. Nur Browserübergabe, keine erfundenen Treffer.
5. Musik-App vorher spielen lassen; in Iris Benachrichtigungszugriff für Medien freigeben. „Pause“,
   „weiter“, „nächstes Lied“, „welches Lied läuft?“. Ohne Session klare Grenze. „Spiele Musik“ ist
   Android-Übergabe, keine garantierte Wiedergabe. „Wie viel Akku habe ich?“ mit Android vergleichen.
6. Kalender: Leserecht erst bei Anfrage, echte sichtbare Kalender/Termine. „Habe ich morgen Termine?“.
   Dann „Erstelle Donnerstag 18:30 für 90 Minuten einen Termin namens Training“. Kalender wählen,
   Entwurf kontrollieren, **erst Nein testen** und im Kalender prüfen, dass nichts angelegt wurde.
   Neu anlegen, Ja/Yeah bestätigen und tatsächlichen Termin inklusive Start/Ende/Kalender prüfen.
   Fehlende Angaben, verweigerte Rechte, mehrere Kalender, Rückfrage/Rotation testen. Bei unbestätigtem
   Speichern vor erneutem Versuch im Kalender prüfen, um Doppeltermine zu vermeiden.
7. Google Clock muss installiert sein. Wecker eine Minute voraus bewusst zum Test anlegen; nächsten
   Systemwecker/Herkunft vergleichen, sperren, Ton/Snooze/Notification prüfen. „Welche Wecker laufen?“
   öffnet die Liste. „Morgen um 13“ ist nur übergebbar, wenn das die nächste tatsächliche 13-Uhr-
   Vorkommnis ist; sonst klare Grenze, kein stiller Wochenwecker. Alte Iris-Wecker ggf. separat löschen.
8. „Timer für zehn Minuten namens Nudeln“, „welche Timer laufen?“, „stoppe Timer namens Nudeln“.
   Bestehende Timer bleiben prozessgebunden; Prozessende/Neustart ist **noch keine unterstützte Zusage**.
9. WhatsApp-Benachrichtigungen filtern, Gruppen nicht doppelt lesen. Keine Antwortfunktion behaupten.
   Tasks/AI Usage/Kiyori/Untis sind noch keine fertigen Datenintegrationen. Die neue Musikerkennung folgt unten.

Die folgenden älteren Abschnitte gelten nur insoweit, wie sie den neuen Google-Clock-Anbieter und
Status nicht widersprechen. Details und aktuelles Cheat Sheet: `docs/CAPABILITIES.md`.

## Neue Kurz-Einrichtung / Absturzregression

1. APK aus dem neuesten GitHub-Testrelease installieren. Falls Android eine andere Signatur meldet:
   vor einer Neuinstallation Daten/Modelle sichern; Deinstallation löscht die App-Daten.
2. Einrichtung öffnen: Mikrofon erlauben, STT-Modell auswählen/herunterladen. „Weiter zur Stimme"
   darf erst bei einem installierten aktiven Modell freigeschaltet sein. Keine Tastatur, kein
   System-STT und kein Android-Standard-TTS einrichten müssen.
3. TTS-Modell installieren, Stimme wählen/anhören, weiter zum Sprachtest. Prüfen: **kein Absturz beim
   Wechsel STT → TTS**; maximal sieben Seiten mit stimmigem Gesamt-/Restzähler. Abbrechen, Zurück,
   Rotation, Prozessneustart und verweigertes Mikrofon testen; vorhandene Modelle müssen erhalten bleiben.
4. Im Home zuerst tippen, dann sprechen: „Wie viel Uhr ist es?“, „Stelle einen Wecker für morgen um
   13 Uhr“, „Wie wird das Wetter morgen in Paris?“. Kein Regex-Absturz. Wetter braucht echte Breezy-
   Daten; Weckerfreigaben erst bei Bedarf unter Wecker, Bestätigung nur nach System-Rückmeldung.
5. Einstellungen: nur neun Iris-Bereiche plus Einrichtung/Testwerkzeuge. STT: Modelle/Aufnahmeende;
   TTS: Stimme/Modelle/Laufzeit. Keine Tastatur-/Reader-/Systemdienst-Anweisungen im normalen Menü.
   Sprache/Design an einer Stelle ändern; Mikrofon und Sprachausgabe danach erneut testen.

Die neuen Android-Korpus-/TTS-Navigationstests sind vorbereitet und müssen auf einem Gerät mit
`cd dicio && ./gradlew :app:connectedDebugAndroidTest` ausgeführt werden. Ohne angeschlossenes
Gerät werden sie hier lediglich kompiliert. Host-ICU-Prüfung ist kein Pixel-Gerätetest.

## Aktuelle APK: gemeinsame Einrichtung und Sprachchat

Die aktuelle APK ersetzt die alte Dicio-Startseite. Kein Gerät ist in der Build-Umgebung angeschlossen;
alle Schritte unten sind noch durchzuführen. Modell-Downloads benötigen einmalig Netzwerk. Für lokale
Sprachbefehle sind danach keine Google-Dienste erforderlich. Paket: `app.iris.assistant.debug` (ARM64).
APK-Prüfsumme steht in `artifacts/README.md`; ältere eingecheckte APKs sind nicht diese Version.

1. Aktuelle APK installieren/aktualisieren. Bei Signaturkonflikt alte Test-App deinstallieren
   (lokale Daten/Modelle vorher sichern). Start zeigt **einen** Einrichtungsablauf mit Seitenzahl und Restseiten.
2. **STT:** Mikrofon erlauben, gewünschtes Modell installieren (z. B. Parakeet Ultra).
   Keine Tastatur oder System-Spracherkennung einrichten; diese Komponenten sind deaktiviert.
3. **TTS:** anschließend die originalen Stimm-/Modellschritte durchführen, verfügbare deutsche Stimme wählen
   und Ton prüfen. Modelle, Stimmen und Laufzeit sind über die Iris-Einstellungen erreichbar.
4. **Wecker bei Bedarf unter Einstellungen → Wecker:** angezeigte Freigaben erteilen: genaue Alarme (ab Android 12), Benachrichtigungen,
   Vollbildalarme (ab Android 14). Die Seite zeigt tatsächliche Freigaben und direkte Systemlinks.
   Alarmlautstärke/DND in Android prüfen. Ohne erforderliche Freigabe muss Iris einen Wecker klar ablehnen.
5. **Wetter bei Bedarf unter Einstellungen → Wetter:** Breezy Weather separat installieren (auf ausdrücklichen Wunsch externer Datenlieferant),
   Paris speichern. In Iris Wetterempfang einschalten; dann in Breezy die Gadgetbridge-Weitergabe an
   Iris aktivieren und Wetter aktualisieren. Iris muss unter empfangenen Orten Paris zeigen.
   Zeitzone `Europe/Paris` speichern. Keine Standort- oder Netzwerkfreigabe für den Empfang nötig.
6. **Abschluss:** Stimme anhören, Einrichtung speichern. Nur möglich, wenn STT installiert und TTS eingerichtet.
   Alternativ ist vom Anfang an ein Texttest möglich, ohne Spracheinrichtung vorzutäuschen.
7. **Home:** Mikrofon unten tippen, sprechen, zum Beenden erneut tippen. Live-Text und Du/Iris-Verlauf prüfen:
   - „Wie viel Uhr ist es?“ → echte aktuelle Uhrzeit als Text und Ton.
   - „Stelle einen Wecker für morgen um 13 Uhr.“ → Datum und Status nennen; in Einstellungen → Wecker
     nachsehen. „Bestätigt“ darf nur erscheinen, wenn Android diesen Wecker als nächsten meldet.
   - „Wie wird das Wetter morgen in Paris?“ → Paris, morgen und übermittelte Min/Max-Werte;
     mit Breezy vergleichen. Ohne passenden Datensatz klare Fehlermeldung, keine geratenen Werte.
   - „Wetter morgen.“ bei mehreren Orten ohne Standardort → Rückfrage, dann „Paris“; morgen erhalten.
   - „Timer für zehn Minuten“, Mediensteuerung, Rechner, App öffnen, Taschenlampe testen.
     Für besondere Dicio-Skills die jeweils angezeigte Freigabe öffnen (z. B. Benachrichtigungszugriff).
8. **Klingeltest vor echter Nutzung:** Wecker eine Minute voraus setzen, Telefon sperren. Ton,
   Vollbild/Notification, Stopp, Löschen und nach einem Neustart mit Entsperren testen. Bei entzogenem
   Recht darf kein neuer Alarm als erfolgreich gemeldet werden. Zuverlässigkeit noch nicht bestätigt.
9. **Navigation:** die neun Iris-Bereiche, STT-/TTS-Modelle, Stimmen, Laufzeit, Lizenzen und
   separate Debug-Testwerkzeuge öffnen; Zurück führt in dieselbe App. Theme ändern und beide
   Bereiche vergleichen; Einrichtung erneut öffnen. Bei Bildschirmdrehung Fortschritt kontrollieren.
10. **Leerlauf:** Home verlassen, prüfen: kein Mikrofonindikator, kein Wakeword-/Keepalive-Dienst.
    Explizite Downloads und gesetzte Alarme sind getrennte Nutzeraktionen.
    Akku-/RAM-/Antwortzeitmessung auf dem Pixel steht aus.

Erwartete Grenzen: keine freien KI-Gespräche; Kalender/Notizen/Tasks.org noch nicht aktiv. Wetter nur
für in Breezy gespeicherte, übermittelte Orte, aktuelle/frische Daten und Tagesvorhersagen mit datierbarem
Sonnenaufgang. Stundenprognosen nur bei vollständig übertragenen Stundenwerten. Orte außerhalb derselben Zeitzone benötigen eine passende
Zeitzoneneinstellung. Bei Fehlern bitte Satz, App-Sprache, Schritte und `adb logcat` ohne private Inhalte sichern.

### Automatischer Navigationstest am angeschlossenen Gerät

Mit USB-Debugging und autorisiertem `adb devices`:

```sh
cd dicio
./gradlew :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=org.stypox.dicio.iris.IrisNavigationTest,org.stypox.dicio.iris.AndroidNluCompatibilityTest
```

Prüft Home → gemeinsames Menü → Iris-STT/TTS-Einstellungen → Zurück und Öffnen der TTS-Einrichtung, ohne Mikrofon oder
Modellinstallation sowie 400 DE/EN-Golden-Sätze mit der echten Android-Regex-Engine.
Hier kompiliert, noch nicht auf einem Gerät ausgeführt.
Die alten Dicio-Screenshot-Werkzeuge bleiben im Quellbaum, sind für die ersetzte Drawer/Home-Oberfläche
mit `@Ignore` markiert. Ihre Bildaussagen sind kein Test der neuen Oberfläche; nicht als bestanden zählen.
Statische APK-Prüfung: `tools/dev/verify-test-apk.sh <apk>` bei gesetztem `ANDROID_SDK_ROOT` (Build Tools 36).

### Natürliche Satzreihenfolge (neue Parser-Erweiterung)

Köln und Paris zuvor in Breezy speichern/aktualisieren, Iris-Weitergabe aktivieren. Auf Home per Text
und anschließend per Mikrofon testen (gesprochene Erkennung am Live-Transkript kontrollieren):

- „Ich bin gerade in Köln kannst du mir sagen wie das Wetter morgen hier wird“ → Köln / morgen.
- „In Köln bin ich gerade. Wie wird hier morgen das Wetter?“ → ebenfalls Köln / morgen.
- „Ich bin in Köln wie wird das Wetter morgen in Paris“ → ausdrücklich Paris / morgen.
- „Wie wird das Wetter morgen hier?“ ohne Ort im selben Satz → Ortsrückfrage; „Köln“ antworten.
  Ein früherer Satz mit Köln gilt noch nicht als gespeicherter Aufenthaltsort.
- „Wetter morgen in Köln und in Paris“ → Ortsrückfrage, kein zufällig ausgewählter Standardort.
- „Morgen um dreizehn Uhr hätte ich gerne einen Wecker“ → Datum morgen / 13:00, reale Freigaben nötig.
- „Wecker morgen um sieben oder siebzehn“ → Rückfrage ohne neu angelegten Wecker; dann „siebzehn Uhr“.
- „Wecker morgen um sieben oder sieben oder siebzehn“ → ebenfalls Rückfrage.

Nicht als freies Sprachverständnis interpretieren: Fuzzy-Erkennung von Zahlwortfehlern, regionale
Uhrzeiten und langfristiger Dialog-/Standortkontext sind noch nicht allgemein umgesetzt.

### Wetter-Zeiträume und Politur (aktuelle Fassung)

Breezy Paris/Köln aktualisieren und in Iris prüfen: richtiger Ort, wirklicher Datenstand,
Temperatur-Stundenwerte, Wetterzeitzone `Europe/Paris`/`Europe/Berlin`. Dann Text und Sprache vergleichen:

- „Wie wird das Wetter morgen Vormittag in Köln?“ / Nachmittag / Abend.
- „Wetter morgen in Paris um 17 Uhr“: genau den Stundenwert in Breezy vergleichen.
- „Regnet es in den nächsten drei Stunden in Köln?“: Antwort nennt den echten Stundenbereich.
  Der gemeldete Maximalwert ist eine stündliche Wahrscheinlichkeit, keine Gesamtwahrscheinlichkeit.
- Fehlender Zeitraum oder Datenlücke: klare Meldung, keine Tageswerte als Stundenersatz.
- Zeitzone auf eine gültige andere Zone ändern und anschließend zurückstellen; Vorhersage-Zuordnung prüfen.
- Cache löschen: Liste wird leer; erneut in Breezy aktualisieren: Daten werden wieder übernommen.

Politur prüfen:

1. Im leeren Home: keine Beispielwerbung; eigene Texteingabe startet erst nach Senden eine Aktion.
2. Text sofort nach Appstart senden: erste Antwort soll nach TTS-Bereitschaft gesprochen werden.
   „Vorbereitung“ von tatsächlichem „Iris spricht“ unterscheiden. Bei fehlendem Modell Fehler prüfen.
3. Während Vorbereitung/Wiedergabe Antwort stoppen oder Home verlassen; später darf keine alte
   Antwort oder automatische Mikrofon-Wiederöffnung nachkommen.
4. Aufnahme starten/beenden: Icon und Live-Text müssen den tatsächlichen Zustand widerspiegeln.
5. Einrichtung unterbrechen, App neu öffnen und „Einrichtung fortsetzen“ wählen; Restseitenzahl und
   ursprüngliche STT-/TTS-Schritte prüfen. Toolbar- und System-Zurück sollen dieselben Schritte nutzen.
6. Home/Einstellungen wiederholt wechseln; Zurück aus Einstellungen führt zu Home, kein Tab-Stapel.
7. Android-Schriftgröße stark erhöhen und Tastatur öffnen: Abschluss-/Home-Bedienelemente erreichbar?
8. Weckerfreigaben einzeln entziehen/erteilen: verständliche Statuswerte und Systemlinks prüfen.
   Bei dauerhaft verweigerter Benachrichtigungsfreigabe auch den neuen Einstellungen-Link verwenden.

UIAutomator-Smoke-Test (oben genannter Klassenfilter) enthält nun Navigation/Zurück und Beispielentwurf.
Er ist in dieser Fassung kompiliert, **nicht auf einem Gerät ausgeführt**. Audiogeräte-/Breezy-Roundtrip,
Alarmton bei Sperre/Neustart sowie Latenz-/Akku-Messung bleiben offen.

Frühere Testanleitungen sind [historisch archiviert](docs/history/TESTANLEITUNG_PHASE1_2026-10-31.md) und gelten nicht für diese APK.
