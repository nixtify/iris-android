> Android-Aufruf korrigiert nach Nutzerlog von Release10: kein unqualifiziertes cancel() in
> supervisorScope. Gemeinsamer LumoRequestRunner für Chat/Verbindungstest mit acht tatsächlichen
> Kotlin-Regressionen; [Nachweis](../reports/LUMO_REQUEST_CANCELLATION.md). Browser-Livetests allein
> decken den Android-Aufruf nicht ab. Pixel-End-to-End weiterhin offen.

# Lumo direkt in Iris (03.11.2026)

Der neue Nutzerauftrag ersetzt den früheren Ausschluss von LLMs. Lumo ist optional; der klassische
Iris-Modus und die lokalen Marmalade-STT/TTS-Modelle bleiben erhalten. Keine externe Middleware,
keine Early-Access-API, keine Schlüsselgenerierung und kein Export von Proton-Sitzungen.

## Architektur

Marmalade STT → Lumo-Webclient in Android WebView → strukturierter Iris-Skill → vorhandener
Dicio-/Iris-Handler mit Android-Rechten/Bestätigung → echte lokale Ausgabe und Marmalade TTS.

Der originale Lumo-Webclient wird von `https://lumo.proton.me` geladen. Anmeldung/Gastzugang,
Verschlüsselung und Kontingente erledigt der originale Webclient. Iris bietet native Modell-/Modus-
Schaltflächen über changeModelTier/changeResponseMode; nur freigegebene Optionen, Erfolg erst nach
Rücklesen des echten Zustands. Keine Freischaltung gesperrter Modelle. Die native Anmeldeschaltfläche
öffnet direkt https://account.proton.me/lumo innerhalb von Iris; das Formular stammt von Proton. Iris liest weder
Passwörter noch Cookies aus. Der Client ist nicht als öffentliche stabile Plugin-API zugesichert.

Für native Client-Tools implementiert Iris Protons veröffentlichten `window.LumoConnectors`-Vertrag
mit dem eigenen Werkzeug `iris_skill`. Die Funktionsparameter enthalten Request-ID, freigegebene
Skill-ID und Kommando. Ein AndroidX-Document-Start-Skript registriert den Connector vor dem
Webclient-Start. Fehlt diese WebView-Funktion, wird das geprüfte JSON-Textprotokoll verwendet.
Native Client-Tool-Aufrufe und JSON-Textanfragen werden im Prüfbericht unterschieden.

Quellvertrag untersucht bei ProtonMail/WebClients Commit
`91a97d5abcf04bde6f164df4a576924fd2cd5b9b`:

- `applications/lumo/src/app/remote/nativeComposerBridge.ts` (sendPrompt/getState/abortPrompt).
- `packages/lumo-api-client/core/desktop-tools.ts` (LumoConnectors/getOpenAITools/executeToolCall).
- `packages/lumo-api-client/core/client-tools.ts` (ClientToolExecutor und Ergebnisvertrag).
- `applications/lumo/src/app/lib/lumoApiClientRedux.ts` (Einbindung des Client-Tool-Connectors).

Iris lädt die Original-Webanwendung; diese Quellen sind Referenz für Interoperabilität, kein in der
APK kopierter Proton-Frontend-Fork. Eigener Kotlin-/JavaScript-Adapter unter der Iris-GPL-Lizenz.
AndroidX WebKit ist Apache-2.0, keine Google-Play-Services-Abhängigkeit.

## Grenzen des Funktionskanals

Nur die tatsächlich aktivierten Iris-/Dicio-Skills werden angeboten, zusätzlich die vorhandenen
Iris-Wecker-/Datumsadapter. Der Scope wird **vor** dem potenziell ausführenden IntentBridge geprüft;
ein Wetteraufruf darf nicht als Wecker oder Anruf ausgeführt werden. Legacy-Skills werden erneut
gegen die erwartete Skill-ID geprüft. Unbekannte/deaktivierte Skills, alte Request-IDs, doppelte
JSON-Schlüssel, zusätzliche Felder und ausführbarer Fremdcode werden abgewiesen.

Pro Nutzerturn wird höchstens ein Iris-Funktionsaufruf angenommen. Weitere native Aufrufe bekommen
„nicht ausgeführt“, keine erfundene Erfolgsmeldung. Vollständige KI-Wecker-/Timeraufträge und eigene
Aktionen werden lokal zur Prüfung angezeigt. Kalender und Anrufe behalten ihre vorhandene eigene
Bestätigung; reversible Medien-/App-/Taschenlampenaktionen benötigen keine doppelte Bestätigung.
Fehlende Slots erzeugen native Rückfragen. Bestätigungen und Kontakt-/Kalenderauswahl bleiben lokal.

Echte lokale Antworten werden sofort im Iris-Chat gezeigt/gesprochen. Native Lumo-Toolcallbacks
bekommen einen statusgebundenen Ergebnisbeleg; eine Übergabe wird nicht als verifizierter Erfolg
umgedeutet. Kalender-, Kontakt- und Benachrichtigungsinhalte bleiben aus dem Cloud-Ergebnis heraus.
Andere kurze lokale Antworten können als natives Callback-Ergebnis und im nächsten Cloud-Turn als Kontext übermittelt werden.

Wetter bleibt ausschließlich Breezy/Gadgetbridge. Für Iris-Anfragen wird Lumos automatische
Websuche deaktiviert. Der native Chat bietet keine Bild-/Datei-Uploads oder Lumo-Projektverwaltung;
ein größerer Claude-Code-artiger Mehrschritt-Agent ist keine fertige Funktion dieser Testfassung.

## Daten und Lebensdauer

Die Aktivierung erklärt, dass Texteingaben einschließlich darin genannter Namen an Proton gehen.
Kein Roh-Audio-Upload für das LLM. Die Web-Sitzung liegt ausschließlich im privaten WebView-Bereich;
Backup ist im Ausgangsmanifest deaktiviert und die vorhandenen Regeln sichern nur SharedPreferences.
Kein JavaScriptInterface zum Aufrufen beliebiger Android-Methoden. Nur die exakte HTTPS-Lumo-Origin
wird durch den nativen Controller ausgewertet, keine Konto-Anmeldeseite oder fremde Frames.
TLS-Fehler werden abgewiesen. Keine Logcat-Ausgabe von Webseiten-Konsole, Prompts oder Tokens.

Ein geclippter Android-Container hält die Website normal gerendert unter dem deckenden nativen
Chat. Verdeckter Fokus/Eingaben/Accessibility sind gesperrt; keine Alpha0-/Disabled-WebView. Nutzer-
initiierte Pop-ups bleiben im begrenzten Inhaltsbereich, Zurück schließt sie. Kompakte Iris-Leiste
mit Home-Symbol; bereits behandelte Fenster-Inset-Werte nicht doppelt an WebView weiterreichen.

Die Website läuft nur bei aktivierter Option und geöffneter Iris-App. Kein eigener Dienst/Worker,
keine eigene Leerlauf-Pollschleife; die Original-Website kann eigene Verbindungen unterhalten. Eine konkrete Frage wird befristet beobachtet; Stoppen/App-Hintergrund beendet
sie. Alte Antworten werden über Request-ID/DOM-Nachrichtenbindung ausgeschlossen. Der Cloud-Modus
kann ausgeschaltet, die lokale Sitzung gelöscht oder die normale Lumo-Seite neu geladen werden.
Tatsächlicher Akku-/RAM-/Pixel-Verbrauch ist damit noch nicht gemessen.

## Recherche und Bedingungen

Gelesen: https://proton.me/legal/terms und https://proton.me/support/lumo. Normale, nutzerinitiierte
Anfragen über den unveränderten Webclient; keine automatisierte Kontoerstellung, kein Umgehen von
CAPTCHA/Quoten, keine Identitäts-/User-Agent-Täuschung und keine Extraktion privater Auth-Schlüssel.
Dienstbedingungen/Verfügbarkeit können sich ändern. Der Nutzer erledigt Anmelde-/Limitdialoge selbst.

`carlostkd/Lumo-Api-V2` war ein Browser-Automations-Referenzprojekt, wird nicht gebündelt. Der später
verlinkte API-Tracker beschreibt eine gesonderte Early-Access-API; diese ist auf ausdrücklichen
Nutzerwunsch **nicht** Produktionsbestandteil. Kein externer Server und kein API-Key werden verlangt.

## Prüfen

- JVM: Protokoll/Requestbindung/Scope/Ergebnisredaktion/Formatkorrektur und vorhandene Regressionen.
- `node tools/dev/test-lumo-adapter.cjs`: Offline-Chromium-Fixtures für den tatsächlichen Adapter.
- `node tools/dev/probe-lumo-live.cjs --live /tmp/iris-live.json`: ausdrücklich drei synthetische
  Fragen an den normalen Lumo-Webclient; keine Android-Aktion. Benötigt Playwright und Chromium.
- `node tools/dev/probe-lumo-mobile.cjs --live /tmp/iris-mobile.json`: drei synthetische Fragen und
  Provider-Auswahlkontrolle in mobiler Browseremulation, kein Android-WebView-/Pixeltest.
- Debug-Diagnose `IrisLumo`: ausschließlich Ablauf/Fehlerklasse/Sekunden, keine Gesprächs-/Authdaten.
- Pixel: Aktivierung/Gast-/Loginweg, echte Modellantwort, Uhrzeit, Breezy-Wetter, Wecker mit Nein/Ja,
  Kontakt-Folgefrage, Mikrofon/TTS, Stoppen/Rotation/Hintergrund, Cloud aus und lokale Nutzung.

Prüfergebnisse erst im jeweiligen Bericht als bestanden nennen; Browserprüfung ist kein Gerätetest.
