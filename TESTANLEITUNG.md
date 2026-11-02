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
5. Einstellungen: nur acht Iris-Bereiche plus Einrichtung/Testwerkzeuge. STT: Modelle/Aufnahmeende;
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
2. **STT:** ursprüngliche Marmalade-Schritte durchlaufen. Mikrofon erlauben, gewünschtes Modell installieren
   (z. B. Parakeet Ultra). Diktat-Tastatur/System-Spracherkennung nur bei Bedarf aktivieren.
3. **TTS:** anschließend die originalen Stimm-/Modellschritte durchführen, verfügbare deutsche Stimme wählen
   und Ton prüfen. Die ursprünglichen Funktionen bleiben über gemeinsame Einstellungen erreichbar.
4. **Wecker:** alle angezeigten Freigaben erteilen: genaue Alarme (ab Android 12), Benachrichtigungen,
   Vollbildalarme (ab Android 14). Die Seite zeigt tatsächliche Freigaben und direkte Systemlinks.
   Alarmlautstärke/DND in Android prüfen. Überspringen erlaubt; dann muss Iris einen Wecker klar ablehnen.
5. **Wetter:** Breezy Weather separat installieren (auf ausdrücklichen Wunsch externer Datenlieferant),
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
9. **Navigation:** STT-/TTS-Einstellungen, Modelle, Stimmen, Effekte, Wörterbuch, Snippets, Reader,
   Datenschutz/Lizenzen/Benchmarks öffnen; Zurück führt in dieselbe App. Theme ändern und beide
   Bereiche vergleichen; Einrichtung erneut öffnen. Bei Bildschirmdrehung Fortschritt kontrollieren.
10. **Leerlauf:** Home verlassen, prüfen: kein Mikrofonindikator, kein Wakeword-/Keepalive-Dienst.
    Explizite Downloads, Diktat in anderen Apps und gesetzte Alarme sind getrennte Nutzeraktionen.
    Akku-/RAM-/Antwortzeitmessung auf dem Pixel steht aus.

Erwartete Grenzen: keine freien KI-Gespräche; Kalender/Notizen/Tasks.org noch nicht aktiv. Wetter nur
für in Breezy gespeicherte, übermittelte Orte, aktuelle/frische Daten und Tagesvorhersagen mit datierbarem
Sonnenaufgang. Kein stündlicher Forecast. Orte außerhalb derselben Zeitzone benötigen eine passende
Zeitzoneneinstellung. Bei Fehlern bitte Satz, App-Sprache, Schritte und `adb logcat` ohne private Inhalte sichern.

# Testanleitung – Pixel 9 mit GrapheneOS (Phase 1, ohne KI)

Stand 31.10.2026. Bitte jeden Punkt mit ✓ / ✗ und dem beobachteten Verhalten zurückmelden (bei ✗ am besten mit dem Logcat, wie bisher).
APK: `app-debug.apk`, Paket `app.iris.assistant.debug`, SHA-256 in `artifacts/README.md`. Kommt die Datei als `….apk.zip` an, `.zip` entfernen.
Wichtig: **Bitte erst deinstallieren** (alte Version mit Absturz), dann installieren.

## 1. Spracherkennung (Marmalade STT)

Beim ersten Start öffnet sich „Iris – Sprache und Persönlichkeit". „Spracherkennung (Marmalade STT)" öffnen → Modell wählen und laden (z. B. Parakeet),
Mikrofon erlauben. ✓/✗ **Kein Absturz mehr in der Modellauswahl** (das war der Fehler im letzten Log).

## 2. Sprachausgabe (Marmalade TTS)

„Sprachausgabe (Marmalade TTS)" → deutsche Stimme (bei dir „Thomas" bzw. die geladene) wählen, Testsatz abspielen. ✓/✗

## 3. Befehle (Mikrofon-Taste im Hauptbildschirm)

| Sage | Erwartet |
|---|---|
| „Wie spät ist es?" | Uhrzeit, sofort |
| „Wie wird das Wetter in Köln?" | Wetterkarte (aktuell, keine Vorhersage), braucht Internet |
| „Stell mir einen Wecker auf 17 Uhr." / „Timer für 17 Uhr" | Uhr-App stellt den Wecker. Iris sagt „bestätigt" nur, wenn Android den nächsten Wecker so meldet, sonst „an die Uhr-App übergeben" |
| „Wann klingelt mein nächster Wecker?" | nennt den nächsten Wecker |
| „Stell einen Timer auf zehn Minuten." | Timer läuft |
| „Mach die Taschenlampe an / aus." | Lampe schaltet |
| „Spiel das nächste Lied." / „Pause" | Medientaste (Player muss laufen) |
| „Öffne die Kamera." | App startet; unbekannte App → ehrliche Absage |
| „Was ist siebzehn mal dreiundzwanzig?" | Ergebnis |
| „Lies meine Benachrichtigungen vor." | braucht Benachrichtigungszugriff |

Zu melden: **Wie viele Sekunden** vom Ende deines Satzes bis zur gesprochenen Antwort (grob gestoppt), und ob das Mikrofon-Tippen die Ausgabe sofort stoppt.

## 4. Persönlichkeit

Einstellungen → Iris. Standard: **Sekretär (Jarvis)** („Sehr wohl.", „Verstanden."). Stile durchprobieren (z. B. Frech: „Ja, wie du willst, Chef.").
**Import:** „Vorlage für die KI kopieren" → in Lumo/ChatGPT/… einfügen, Persönlichkeit hinten beschreiben → Antwort in Iris einfügen → „Prüfen und importieren".
✓/✗ Import klappt; bei Fehlern: genaue Meldung von Iris notieren. Danach Befehle aus Punkt 3 erneut: Antworten klingen im neuen Stil, **Werte bleiben korrekt**.

## 5. Diktat in anderen Apps (optional)

Einstellungen → System → Tastatur → Bildschirmtastatur: „Marmalade voice typing" aktivieren und wählen. ✓/✗ (KI-Textkorrektur gibt es nicht.)

## 6. Fehlerfälle

Flugmodus + Wetter → ehrliche Fehlermeldung. Berechtigung verweigern → keine Erfolgsmeldung. Unverständlicher Satz → „nicht verstanden" statt Fantasieantwort.

## M0/M1 – zusätzliche Abnahme (02.11.2026)

1. **M0 offen:** STT-Einrichtung und Modellauswahl öffnen. Stürzt sie weiterhin ab? Ohne echten Gerätetest wird der Punkt nicht als bestanden markiert.
2. „Wetter morgen in Köln“ und „Wie wird das Wetter morgen in Hamburg?“: M1 nennt Ort und morgen, meldet aber noch fehlende Vorhersage (M2). Es darf keine Stadt namens „morgen in Köln“ angefragt und kein aktueller Wert als Prognose gesprochen werden.
3. „Wetter Berlin“: aktueller Dicio-Wetterabruf für Berlin. „Was sagt das Wetter heute?“ ohne Ort: Rückfrage nach Stadt; danach „Köln“ sagen. Noch kein automatischer Standardort im neuen Router.
4. „Stell einen Wecker auf halb sieben“: Zielzeit 06:30 an Uhr-App; „bestätigt“ nur nach dem vorhandenen Android-Nachweis. „Wecker morgen früh“: Rückfrage nach Uhrzeit; datierte Ausführung bleibt M3.
5. „Timer für zehn Minuten“, Rückfrage „Timer“ → „zehn Minuten“, Timer abfragen/stoppen. Dicios bestehende Timer-Bestätigungen bleiben bestehen.
6. App-Sprache Englisch wählen: „Weather tomorrow in London“, „set an alarm for 6:30“, „set a timer for ten minutes“. **Noch offen bis M6:** STT-/TTS-Sprache folgt noch nicht durchgängig der App-Sprache; englische Befehle nötigenfalls tippen.
7. „Habe ich morgen Zeit?“/„When do I have to get up tomorrow?“ werden als Kalender-/datierte Weckerfrage erkannt, aber nur im bereits nachweisbaren Umfang beantwortet; keine Termine oder Wecker erfinden.
8. Eine neue klare Frage während einer Rückfrage ersetzt den offenen Dialog („Wetter morgen“ → „Wie spät ist es?“). Unverständliches bekommt Beispielsätze.

Keine Neuinstallation/Deinstallation pauschal nötig. Beim Wechsel von Signaturen Installation nicht erzwingen; im Zweifel Fehlermeldung melden. Keine dieser Geräteprüfungen wurde hier ausgeführt.

### Automatischer Navigationstest am angeschlossenen Gerät

Mit USB-Debugging und autorisiertem `adb devices`:

```sh
cd dicio
./gradlew :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=org.stypox.dicio.iris.IrisNavigationTest
```

Prüft Home → gemeinsames Menü → Original-STT/TTS-Einstellungen → Zurück, ohne Mikrofon oder
Modellinstallation. Hier nur zum Kompilieren vorgesehen; noch nicht ausgeführt.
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

1. Im leeren Home einen Beispielsatz antippen: landet nur im Entwurf, führt noch keine Aktion aus.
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
