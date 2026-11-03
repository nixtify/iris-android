# Neue Abnahme: schnell lokal, kurzer Lumo-Kontext und Gast-Wiederanlauf

Neue APK folgt nach Gesamtbuild. Zuerst KI / Lumo → „Lokale Befehle zuerst“ eingeschaltet lassen.
„Öffne WhatsApp“, Uhrzeit, Kalender und Timer prüfen: direkt lokal, keine neue Lumo-Anfrage zählen.
Unbekannte Frage/Freigespräch → Lumo. Auf „Regeln vorbereitet“ warten; Folgeprompt im Webclient muss
kurz sein. Neue Skills/App-Sprache oder Refresh → neu vorbereiten, jede Aktion weiterhin prüfen.
Modell/Modus wählen, anschließend manuell Webdaten löschen: Lumo bleibt aktiviert, gewünschte Auswahl
wird nach Laden geprüft. Bei Proton-Sperre Wiederherstellungshinweis statt erfundener Erfolgsmeldung.

Gast-Bereinigung standardmäßig an. Init, Verbindungstest und Formatkorrekturen zählen zur20-Grenze.
Vor mehr als20 Iris-Anfragen automatisches Bereinigen/Neuaufbau; Profil bleibt in Iris gespeichert.
Bei echtem Providerlimit: eine verständliche Meldung, automatische Bereinigung und pausierte Cloud;
lokale Befehle weiter benutzbar. App schließen/öffnen am gleichen Tag darf kein neues Kontingent
behaupten. Nach tatsächlichem Tageswechsel öffnen: ein normaler Versuch, bei Ablehnung wieder Pause.
Kein Dauerpolling über Nacht. Nicht durch absichtliches massenhaftes Senden Tests erzwingen.
Angemeldetes Konto: keine automatische Abmeldung; Gastoption/Opt-out und manuelle Löschung prüfen.
Unterbrechen/Sperre/Rotation bei Bereinigung prüfen; keine spätere Android-Aktion oder Audioausgabe.

Hier kein eigener Pixel-, Cookie-Reset- oder Tageswechseltest. Daten/Modelle vor einer möglicherweise
nötigen Neuinstallation sichern. Details: reports/LUMO_HYBRID_SESSIONS.md. Alte Nachweise unten historisch.

# Neuer Pflichtcheck: Verbindungstest nach Coroutine-Korrektur

[GitHub-Testrelease](https://github.com/madebycli/Iris/releases/tag/iris-test-11-d1d4b7eb) · [APK](https://github.com/madebycli/Iris/releases/download/iris-test-11-d1d4b7eb/iris-test-arm64.apk) · [CI](https://github.com/madebycli/Iris/actions/runs/41633804939) · [PR #9](https://github.com/madebycli/Iris/pull/9)

**728 JVM-Tests, 0 Fehler, 0 übersprungen**, Gesamt-APK-Build und AndroidTest-Kotlin erfolgreich.
Darin acht neue Request-Lifecycle-Fälle einschließlich Reproduktion des alten Fehlers; dieselben
acht Fälle zusätzlich per Kotlin-CLI gegen den Produktionsrunner ausgeführt, kein zusätzlicher
separater Testsatz. 31 Offline-Chromium-Fixtures/0 Fehler. ICU86 Muster/5 Unicodefälle/negative
Kontrolle, ein Rust-Hosttest, ARM64/JNI/API28 und APK-Signatur/16-KB-ZIP geprüft. Alle zehn öffentlichen
Release-Assets vollständig gelesen; Größen/GitHub-Digests/SHA256SUMS stimmen. **Kein eigener Pixel-/
Android-End-to-End-/Login-/Audio-Gerätetest dieser Korrektur; keine neue Live-Cloudanfrage in dieser
Sitzung.** Frühere Browser-Liveberichte sind ausdrücklich historische Referenzen.
 KI / Lumo → Seite laden → Verbindung testen.
Erwartete Diagnose: request_entered → request_preparing → request_sent → model_reply_received
oder konkrete Fehlermeldung. Eine geladene Website allein ist kein bestandener Verbindungstest.
Danach getippte Uhrzeit, gesprochene Uhrzeit samt TTS und erst dann bestätigten Testwecker/Breezy-Wetter
prüfen. Stoppen/Verlassen: keine spätere Ausgabe/Aktion. Befund: reports/LUMO_REQUEST_CANCELLATION.md.
Die vollständige Kette wurde hier noch nicht auf einem Pixel geprüft. Alte Tests unten sind historisch.

# Erneuter Lumo-Gerätetest nach Release8

[GitHub-Testrelease](https://github.com/madebycli/Iris/releases/tag/iris-test-11-d1d4b7eb) · [APK](https://github.com/madebycli/Iris/releases/download/iris-test-11-d1d4b7eb/iris-test-arm64.apk) · [CI](https://github.com/madebycli/Iris/actions/runs/41633804939) · [PR #9](https://github.com/madebycli/Iris/pull/9)

**720 JVM-Tests, 0 Fehler, 0 übersprungen**, Gesamt-APK-Build und AndroidTest-Kotlin erfolgreich.
31 Offline-Chromium-Fixtures/0 Fehler. Mobile Browseremulation: drei echte synthetische Lumo-Fragen
beantwortet (Text, Zeit-/Wetter-Tool), Anbieter-Auswahlsperre korrekt erkannt; vier gültige Fälle.
Keine Android-Aktion ausgeführt. ICU86 echte Muster/5 Unicodefälle/negative Kontrolle, ein Rust-
Hosttest, ARM64/JNI/API28, APK-Signatur/16-KB-ZIP geprüft. Alle neun öffentlichen Release-Assets
vollständig gelesen, Größen/GitHub-Digests/SHA256SUMS stimmen. **Kein eigener Pixel-/Login-/WebView-/
Mikrofon-/TTS-/Provider-Gerätetest.** Browsererfolg beweist keine erfolgreiche Android-Aktion.

Details/Befund: reports/LUMO_REQUEST_CANCELLATION.md.

1. KI / Lumo → Seite neu laden. Die Website muss vollständig unter der kompakten Iris-Leiste liegen.
   Obere Proton-Buttons, Tastatur, Hoch-/Querformat und große Schrift prüfen. Home-Symbol rechts oben
   führt in den Iris-Sprachchat, der Pfeil/Android-Zurück geht in der Website zurück bzw. schließt Pop-ups.
2. „Bei Proton anmelden“ öffnet direkt die echte Proton-Anmeldeseite innerhalb von Iris. Passwort/2FA
   dort eingeben. Kein Passwortformular von Iris. Nutzerinitiierte Anmeldefenster dürfen keine zweite
   App starten oder hinter der Toolbar verschwinden. Anmeldung/Geräte-WebView hier noch ungetestet.
3. Zurück zu KI / Lumo → Status aktualisieren. Native Modell-/Modusknöpfe berücksichtigen Proton-
   Freigaben und Kontingente. Im beobachteten Gastzugang ist beides gesperrt: korrekter Hinweis statt
   wirkungsloser Auswahl. Nur nach tatsächlichem Wechsel darf „Auswahl von Lumo bestätigt“ erscheinen.
4. „Verbindung testen“ muss eine tatsächliche Modellantwort prüfen. Laufzeit/Stoppen sichtbar; bei
   Fehlern verständlicher Hinweis. Danach Home → zunächst „Wie viel Uhr ist es?“ tippen, dann sprechen;
   freies Gespräch, danach echtes Breezy-Wetter und ein bewusst bestätigter Wecker. Mit Uhr/Clock/
   Breezy vergleichen, nicht aus einem angezeigten Tool-Aufruf auf erfolgreiche OS-Ausführung schließen.
5. Bei fehlender Antwort Zeit/Phase und Anzeige festhalten, danach ein neues Log teilen. `IrisLumo`
   enthält jetzt page_loading/page_loaded_ready/request_sent/native_tool_received/model_reply_received/
   Wartezeit/Fehlerklasse/Abbruch. Keine Gesprächsinhalte, Tokens oder Passwörter dafür erforderlich.
6. Stoppen, neues Mikrofon, Hintergrund/Sperre, Cloud aus und lokale Bedienung prüfen. Keine verspätete
   Aktion/Antwort. Keine neuen Bluetooth-/MTE-/Systemrollen-Freigaben wegen der Initialisierungswarnungen.

Die folgenden Schritte gelten weiterhin; alte Buildzahlen sind historische Nachweise.

# Lumo am Handy testen

[GitHub-Testrelease](https://github.com/madebycli/Iris/releases/tag/iris-test-11-d1d4b7eb) · [APK](https://github.com/madebycli/Iris/releases/download/iris-test-11-d1d4b7eb/iris-test-arm64.apk) · [CI](https://github.com/madebycli/Iris/actions/runs/41633804939) · [PR #9](https://github.com/madebycli/Iris/pull/9)

**720 JVM-Tests, 0 Fehler, 0 übersprungen**; Gesamt-APK-Build und AndroidTest-Kotlin erfolgreich.
31 echte Offline-Chromium-Fixtures/0 Fehler. Drei tatsächliche Lumo-Webclient-Fragen gültig,
davon zwei native `iris_skill`-Aufrufe; im Browser ausdrücklich keine Android-Aktion ausgeführt.
Native Host-ICU: 86 echte Muster/5 Unicodefälle und negative Kontrolle, ein Rust-Hosttest;
ARM64-JNI/API28 gebaut, APK-Signatur/16-KB-ZIP-Ausrichtung geprüft. Alle neun öffentlichen Release-
Assets vollständig gelesen, Größen/GitHub-Digests/SHA256SUMS geprüft. **Keine Android-/Pixel-/
Login-/Audio-/Provider-Geräteabnahme**. Browsererfolg bestätigt keine reale OS-Aktion.


1. Die normale Iris-STT/TTS-Einrichtung bleibt unverändert (maximal7 Schritte). Unter Einstellungen
   nun zehn Bereiche, darunter KI / Lumo. Standard ohne Cloud, keine zweite App installieren.
2. Datenhinweis lesen, Checkbox aktivieren, „Lumo aktivieren und verbinden“. Nur der normale
   Proton-Webclient wird geladen. Gastzugang oder eigene normale Anmeldung; kein API-Key nötig.
   Falls GrapheneOS das Netzwerkrecht der App entzogen hat, für die Cloud-Nutzung wieder erlauben.
3. Gewünschtes verfügbares Lumo-Modell im Webclient wählen, danach „Zum Iris-Sprachchat“.
   „Webclient geladen“ ist noch kein Modell-Erfolg; „Verbindung testen“ sendet einen echten Testtext.
4. Erst tippen, dann sprechen: Uhrzeit; Wetter morgen Paris (vorher echte Breezy-Daten übertragen).
   Zeit und Wetter müssen aus dem realen lokalen Skill kommen. In KI / Lumo darf „natives Tool-Calling
   empfangen“ nur nach einem echten Callback stehen, nicht bloß nach dem Laden der Webseite.
5. „Stelle mir einen Wecker“ → Zeitrückfrage. Einen vollständig angegebenen KI-Wecker zuerst mit Nein
   ablehnen: kein Wecker. Neu starten, konkrete Zeit prüfen und mit Ja bestätigen. Google-Clock-
   Datumsgrenzen gelten weiterhin; zum Klingeltest einen Wecker eine Minute voraus verwenden.
6. Kontakt mit mehreren Treffern → „den ersten“ → erst Nein, dann in separatem bewussten Test Ja/Yeah.
   Kandidaten und Zustimmung bleiben lokal, kein Kontakt-/Benachrichtigungsinhalt wird als Ergebnis
   hochgeladen. Kalender verlangt wie bisher einen vollständigen Entwurf vor der Schreibbestätigung.
7. Bei laufender Lumo-Anfrage Stoppen/Mikrofon/App-Hintergrund testen: keine verspätete Aktion oder
   Antwort. Cloud bei einer Vorschau ausschalten; ein späteres Ja darf die alte Vorschau nicht ausführen.
8. Cloud ausschalten → klassische Uhrzeit/Timer/etc. weiter benutzen, kein Webclient im Hintergrund.
   Lokale Sitzung löschen und optional neu verbinden. Das löscht keine gespeicherte Proton-Historie
   auf dem Server und keine lokalen STT-/TTS-Modelle. Login/2FA/Rotation am Pixel separat prüfen.

Ein Funktionsaufruf ist kein bestätigter OS-Erfolg. Pro Turn eine Iris-Funktion. Bild-/Datei-/Projekt-
verwaltung von Lumo und autonome Mehrschrittautomation sind noch keine Native-Chat-Funktionen.
Bei Signaturkonflikt kann Neuinstallation nötig sein; sie löscht lokale Daten/Modelle. Die folgenden
älteren Schritte gelten für die enthaltene Basis, nicht als bereits bestandene Gerätetests.

# Iris-Testanleitung: Sprachaktionen und Musik

[Neue GitHub-Test-APK](https://github.com/madebycli/Iris/releases/tag/iris-test-11-d1d4b7eb) → Assets → `iris-test-arm64.apk`.
**Hier wurde kein Gerätetest ausgeführt.** 720 JVM-Tests/Build und ein Rust-Hosttest sind keine
Audio-/Wecker-Zuverlässigkeitszusage. Paket `app.iris.assistant.debug`, ARM64, Pixel 9/GrapheneOS.
Bei Signaturkonflikt Daten/Modelle sichern; nötige Deinstallation löscht die App-Daten.

## Einrichtung und erforderliche Freigaben

1. Iris öffnen, Mikrofon erlauben, STT-Modell installieren, TTS-Modell und Stimme auswählen/anhören,
   Sprachtest abschließen. Höchstens 7 Seiten, passende Gesamt-/Restzahl. Kein Keyboard-, externer STT-
   oder Standard-TTS-Dienst nötig. Einrichtwechsel STT→TTS darf nicht abstürzen. Zurück/Rotation/
   verweigertes Mikrofon/Abbrechen und Wiederaufnehmen testen; „Weiter“ erst bei installiertem Modell.
2. Einstellungen: zehn Bereiche plus getrennte Debug-Testwerkzeuge. STT-Aufnahmeende/Modelle,
   TTS-Stimmen/Modelle/Laufzeit, Dicio-Sprache/Skills und Design über denselben NavHost erreichbar.
   Große Schrift/Tastatur/Zurück prüfen. Keine Beispielwerbung im leeren Home.
3. Nur die tatsächlich verwendete Fähigkeit freigeben: Kontakte/Telefon beim Anruf, Kalender-Lesen
   bei Terminauskunft, Kalender-Schreiben erst nach Entwurfsbestätigung. Medien/Benachrichtigungen
   brauchen den von Iris verlinkten Android-Benachrichtigungszugriff. Für Panels keine Root-/Launcher-
   Rolle vergeben. Shazam-Abgleich hat eigene freiwillige Online-Zustimmung.
4. Neue Wecker brauchen die installierte **Google Clock**; Android-/Clock-Freigaben dort prüfen.
   Alte native Iris-Wecker separat in Iris verwalten. Keine beliebigen Datumsübergaben erwarten.
5. Wetter: Orte in Breezy Weather speichern/aktualisieren, Gadgetbridge-Weitergabe an Iris aktivieren.
   In Iris Wetterverbindung/Datenstand/Zeitzone kontrollieren. Kein eigener Wetterdienst.

## Sprache, Kontext und Alltagsfunktionen

Zuerst über Text senden, dann dieselben Varianten sprechen und das unveränderte Live-Transkript prüfen.

- „Wie viel Uhr ist es?“, „Hallo Iris, kannst du mir bitte die Uhrzeit sagen?“
- „Wetter morgen in Köln“, „Kannst du mir Wetter morgen in Köln sagen?“, „Wettr morgen in Köln“.
  „Ich bin gerade in Köln kannst du mir sagen wie das Wetter morgen hier wird“ → Köln/morgen.
  „Ich bin in Köln … Wetter morgen in Paris“ → Paris. Unklarer Ort → Rückfrage, dann „Köln“;
  Datum bleibt erhalten. „Hier“ ohne selben-Satz-Ort ist kein gespeicherter GPS-Aufenthaltsort.
- Breezy-Wetter morgen Vormittag/Nachmittag/17 Uhr/nächste3 Stunden mit echten Daten vergleichen;
  fehlende Stunden nicht durch Tageswerte ersetzen. Temperatur als „Grad Celsius“, keine Symbolkette.
- „Berechne zwei plus drei mal vier“, „Wurzel aus neun“, „20 Prozent von 80“, „2,5 plus 1,5“.
  Unbekannte Operatoren/Division durch null müssen fehlschlagen; gerundete Werte benennen.
- Suchanbieter unter Fähigkeiten → Suche wechseln: Google/Bing/Brave/Startpage/DDG/Ecosia/Qwant.
  „Suche mit Brave nach Kotlin“, „Suche nach Pixel 9 mit Startpage“, „Öffne example.org“.
  Browserübergabe, keine vorgelesenen erfundenen Suchtreffer.
- Musik-App spielen lassen, Benachrichtigungszugriff bewusst erteilen: „Pause“, „halte die Musik an“,
  „spiele weiter“, „nächstes Lied“, „Wie heißt das aktuelle Lied?“, „Welches Lied wird gerade gespielt?“.
  Reale aktive MediaSession nötig; Übergabe ist keine garantierte Wiedergabebestätigung.
- „Wie viel Akku habe ich?“ mit Android vergleichen. „Lies meine WhatsApp-Benachrichtigungen“:
  nur echte aktive Meldungen, Gruppenzusammenfassungen nicht doppelt. Noch keine Nachrichtenantwort.
- Mehrere Testkontakte für „Ruf Anna an“: unklare Antwort → „den ersten“ → zuerst „Nein“.
  Keine Wahl ausführen. Neu anfangen → „Yeah“/„Y-A“. Echte Anrufe nur an geeigneten Testkontakt.
  „Ja, aber nicht anrufen“ darf nie wählen; nach „abbrechen“ darf ein neues Ja nichts starten.
  Unklare Antwort behält Kandidaten, Ablauf nach 5 Minuten. Neue explizite Aufgabe beendet alte Zusage.

## Kalender, Google Clock und Timer

- „Habe ich morgen Termine?“, „Habe ich morgen Zeit?“ mit realen sichtbaren Kalendern vergleichen.
  Leerer Kalender ist keine garantierte Freizeit. Rechte verweigern → klare Grenze.
- „Erstelle Donnerstag um 18:30 für 90 Minuten einen Termin namens Training“: Kalender wählen,
  Entwurf prüfen, erst **Nein** testen und echten Kalender kontrollieren. Neu beginnen, mit Ja/Yeah
  bestätigen, Start/Ende/Titel/Kalender im Provider prüfen. Fehlende Slots rückfragen. Bei unbestätigtem
  Speichern vor Wiederholung prüfen, damit keine Doppeltermine entstehen.
- Google-Clock-Wecker eine Minute voraus bewusst testen: Systemwecker/Herkunft vergleichen, sperren,
  Ton/Snooze/Notification/Stopp prüfen. „Welche Wecker laufen?“ öffnet die Clock-Liste. Iris kann diese
  vollständige Fremdliste nicht auslesen. „morgen 13 Uhr“ geht nur, wenn das die nächste echte 13-Uhr-
  Vorkommnis ist; andernfalls klare Grenze, kein stiller Wochenwecker.
- „Timer für zehn Minuten namens Nudeln“, „Welche Timer laufen?“, „Stoppe Timer namens Nudeln“.
  **Timer bleiben prozessgebunden.** Prozessende/Neustart ist noch keine unterstützte Zuverlässigkeitszusage.

## Musikerkennung im Chat

1. „Wie heißt dieses Lied?“, „Was ist das für ein Song?“, „Kannst du das Lied hier erkennen?“.
   Online-Zustimmung erst ablehnen: keine Erkennung/Übertragung. Neu starten und bewusst erlauben.
2. Bei sichtbarer Iris-App bekannte Musik über einen Lautsprecher abspielen. Acht Sekunden Aufnahme,
   dann Fingerabdruck und Netzphase. Keine Rohaufnahme wird hochgeladen/gespeichert. Ergebnis nur bei
   echtem Titel/Interpret, gegebenenfalls echtem Cover. Kein Treffer/Netzfehler nicht mit Erfolg verwechseln.
3. Knöpfe für YouTube Music/Spotify/YouTube/Deezer/Amazon/Apple öffnen **Suchlinks**. Installierte
   App-Logos, sonst neutraler Platzhalter. Suche ist noch keine bestätigte Wiedergabe.
4. Während Aufnahme/Netz Home verlassen, Mikrofonknopf drücken oder neuen Text senden: abbrechen,
   keine alte spätere Antwort und kein Mikrofon im Hintergrund. Freigabe unter Fähigkeiten → Musik
   erkennen widerrufen; nächster Versuch fragt wieder. About zeigt GPL/Crates/Runtime offline.
5. „Welches Lied wird gerade gespielt?“ muss die MediaSession abfragen; „Öffne Shazam“ bleibt
   App-Aufruf, keine verdeckte Aufnahme. Datenvertrag: `docs/MUSIC_RECOGNITION.md`.

## Eigene Aktionen und Android-Panels

- Einstellungen → Eigene Aktionen: „Manga weiterlesen“ und Varianten je Zeile, installierte Lese-App
  wählen. Speichern startet nichts. Erst Bestätigung aktiv: Nein tut nichts, Yeah öffnet das Ziel.
  Tippfehler-Treffer fragen immer nach. Gleiche Variante bei zwei Aktionen wird nicht gespeichert.
- Öffentliche Kurzbefehle anzeigen oder in der App erstellen. Nur echte angebotene Funktionen wählen.
  „Weiterlesen“ wird nicht erfunden, falls ComiQ/Reader keine öffentliche Schnittstelle bereitstellt.
  Private/dynamische Launcher-Verknüpfungen sind normalen Apps nicht allgemein zugänglich.
- „Schalte WLAN aus“, „mobile Daten aus“, „Flugmodus an“: Android-Panel, kein vorgetäuschter Erfolg.
  „Ist WLAN an?“/„Ist Flugmodus an?“ mit OS vergleichen. „Öffne WiFi Analyzer“ bleibt App-Aufruf.
- Keine mehrstufigen Automationen oder ausführbaren GitHub-Pakete implementiert. Tasks.org/Notizen/
  Usage/Kiyori/Untis/WhatsApp-Antworten stehen im Ausbauplan, keine erfundenen privaten Werte.

## Automatik am angeschlossenen Gerät und Leerlauf

```sh
cd dicio
./gradlew :app:connectedDebugAndroidTest \
 -Pandroid.testInstrumentationRunnerArguments.class=org.stypox.dicio.iris.IrisNavigationTest,org.stypox.dicio.iris.AndroidNluCompatibilityTest
```

Navigation/Zurück/TTS-Setup und400 DE/EN-Korpussätze unter Android-Regex; hier nur kompiliert.
Alte Screenshot-/LLM-Testwerkzeuge bleiben im Quellbaum; alte Drawer/Home-Bildtests sind ignoriert
und zählen nicht als bestanden. Nach Home-Verlassen: kein Mikrofonindikator/Erkennungsdienst,
keine Vorladung. Explizite Downloads und gesetzte Wecker sind separate Nutzeraktionen.
Akku/RAM/Latenz und NPU-Nutzung noch nicht gemessen. Fehler mit Satz/Locale/Schritten melden,
Logcat ohne private Nachrichten/Kontakte/Schlüssel sichern.

[Prüfbericht](reports/SHORTCUTS_MUSIC_VERIFICATION.md) · [Fähigkeiten](docs/CAPABILITIES.md) ·
[Restplan](docs/roadmap/IRIS_EXPANSION.md). Frühere Anleitungen im historischen Zustandsarchiv.
