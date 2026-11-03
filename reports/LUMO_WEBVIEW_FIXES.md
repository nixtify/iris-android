# Lumo: Korrekturen nach dem Handytest (03.11.2026)

Branch `codex/iris-lumo-webview-fixes` von `codex/iris-lumo-tools`, main unverändert.
Der Nutzer hat Release8 auf seinem Gerät getestet: keine Antwort, überlagerte obere Webansicht,
Modell-/Anmeldebedienung nicht erreichbar. Sein vollständiges Log bleibt außerhalb des Repositorys.

## Was das Log tatsächlich zeigt

- Lokale STT liefert ein finales Ergebnis; TTS-Ausgaben vor dem Cloudtest sind protokolliert.
- Vanadium-WebView156 wird geladen. Nach einer RELRO-Warnung wird die Chromium-Bibliothek erfolgreich
  geladen. In diesem Mitschnitt kein FATAL EXCEPTION oder bestätigter App-Absturz.
- Die MTE-/DNS-/Bluetooth-/Trace-Initialisierungsmeldungen beweisen keine Ursache für die fehlende
  Lumo-Antwort. Dafür werden keine zusätzlichen Rechte oder GrapheneOS-Sicherheitsausnahmen verlangt.
- Release8 enthält keine brauchbare Lumo-Phasendiagnose. Ob die Frage angenommen, ein Limit erreicht
  oder die Seite unbereit war, ist aus diesem Mitschnitt **nicht sicher feststellbar**.

## Korrigiert

- WebView bleibt normal gerendert hinter dem vollständig deckenden nativen Chat, statt Alpha0 und
  deaktiviertem WebView. Verdeckte Eingaben/Fokus/Accessibility bleiben gesperrt. Hintergrund pausiert
  weiterhin Website/Anfrage; nach Renderer-Verlust Wiederherstellung erst bei sichtbarem, angehängtem Fenster; kein eigener Hintergrunddienst oder Leerlauf-Polling.
- Android-FrameLayout und Compose clippen Hauptansicht/Kindfenster auf den Scaffold-Inhaltsbereich.
  Bereits behandelte System-Inset-Werte werden nicht erneut an den Browser weitergegeben. Kompakte
  obere Leiste statt zusätzlicher Rückkehrzeile, Home-Symbol führt zum Iris-Sprachchat.
- Nutzerinitiierte `window.open`-Fenster bleiben innerhalb dieses Bereichs; Zurück schließt sie.
  Nur erlaubte HTTPS-Proton-/Lumo-Ziele, keine Web-Mikrofon-/Kamerarechte, kein Cookie-/Passwortexport.
- Native Iris-Schaltfläche „Bei Proton anmelden“ führt direkt zur offiziellen Konto-Anmeldeseite.
  Das Passwortformular bleibt die echte Proton-Seite; kein nachgebautes natives Passwortformular.
- Native Modell-/Antwortmodus-Buttons lesen die tatsächlichen Provider-Freigaben und Zustände.
  Begrenzte öffentliche Client-Methoden, keine frei wählbaren JS-Methoden/Modelle. Erfolg erst nach
  Rücklesen des gewählten Werts. Im aktuellen Gastzugang Modell- und Moduswahl nicht freigegeben.
- Erkennbare Provider-/Limitfehler werden über den vorhandenen Composer-Fehlerkanal übernommen.
  Nicht angenommene Fragen werden erkannt, statt ohne Erklärung auf eine nicht vorhandene Antwort
  zu warten. Aktive Anfrage zeigt verstrichene Sekunden, Stoppen und eine begrenzte Wartezeit.
- Debug-Log `IrisLumo`: Laden/Bereitschaft/Senden/Antworttyp/Wartezeit/Abbruch/Fehlerklasse; keine
  Prompts, Antwortinhalte, Webseiten-Konsolen, Cookies, Passwörter oder Sitzungsschlüssel.

Die vollständige Ursache des Nutzerfehlers und die Behebung auf dessen Pixel sind damit noch nicht
bewiesen. Layout/Pop-ups/Login/Sprachpfad benötigen einen erneuten Gerätetest mit dieser APK.

## Tatsächlich ausgeführte Prüfungen

- Erster lokaler JVM-/AndroidTest-Kompilierlauf erfolgreich: 720 JVM-Tests/0 Fehler, 2m45s.
- 31 Offline-Chromium-Fixtures/0 Fehler am Produktionsadapter; Modellfreigabe/-sperre, nur angefragte
  Auswahl ohne gefälschten Zustand, Provider-Limit und nicht angenommener Prompt zusätzlich geprüft.
- Normaler Lumo-Webclient in mobiler Playwright-Browseremulation (Pixel7-Profil, **kein Android**):
  vier gültige Prüffälle. Anbieter-Sperre korrekt erkannt, drei echte synthetische Lumo-Fragen:
  Verbindungstext ~5,3s; Zeit als natives Tool ~8,6s; Paris-Wetter als natives Tool ~4,6s.
  Keine Android-Aktion: native Callback-Antwort ausdrücklich nicht ausgeführt/kein Gerät.
- Ein früherer Mobile-Lauf hatte drei gültige Fragen, aber einen fehlgeschlagenen Moduswechsel:
  Die öffentliche Methode nahm die Anfrage an, der Provider-Zustand wechselte nicht. Deshalb nun
  Provider-Freigabe berücksichtigen UND tatsächlichen Zustand zurücklesen. Beide Berichte erhalten:
  `LUMO_MOBILE_INITIAL_PROBE.json` und `LUMO_MOBILE_BROWSER.json`.

Nach zusätzlicher Lifecycle-Korrektur nochmals lokal erfolgreich in 2m20s: 720 Tests/0 Fehler.
Host-ICU76: 86 tatsächliche Muster/5 Unicodefälle, negative Kontrolle abgewiesen.
GitHub-Gesamtbuild/Veröffentlichung und öffentliche Download-Prüfung stehen noch aus. Keine eigene Pixel-/Login-/WebView-/Audio-Abnahme; alte Bestandsprüfungen bleiben historisch.

CI41621076202 (Quellstand a3fc7ace) für die zusätzliche Lifecycle-Korrektur ausdrücklich abgebrochen.
Kein erfolgreicher Gesamtbuild/Release dieses Laufs behauptet; endgültige Auslieferung folgt separat.
