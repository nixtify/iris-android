# Aktueller Ausbau: Hybrid-Routing und Gast-Wiederanlauf (03.11.2026)

Nutzer bestätigt APK11 größtenteils funktionsfähig. Neuer Branch codex/iris-hybrid-sessions. Lokale
Iris-/Dicio-Funktionen vor Cloud (Standard), einmalige Regeln und kurze Folgeprompts. Modell-/Modus-
wunsch speichern, nach Refresh tatsächlich prüfen. Automatische Gast-Webdaten-Bereinigung an der
20-Anfragen-Kontextgrenze und nach erkanntem Limit; Aktivierung/Modellwunsch erhalten. Providerlimit
samt Tag bleibt über Webdaten-Löschen/Prozessneustart gespeichert. Keine Anfragenserie bei Limit;
normaler Verfügbarkeitsversuch beim Öffnen an einem folgenden Tag. Angemeldete Konten nicht automatisch
abmelden. Manuelles Löschen schaltet Lumo nicht mehr aus. Details: reports/LUMO_HYBRID_SESSIONS.md.
39 Browser-Fixtures und acht Request-Lifecycle-Fälle grün; vollständiger Build/754 Tests/APK folgen.
Kein eigener Geräte-/Tageswechseltest. Unten verlinkte APK11 ist der Vorgänger dieses Ausbaus.

# Iris: aktueller Projektkontext (03.11.2026)

Der zweite Nutzerlog von Release10 zeigt einen bereiten Webclient, aber keinen Sendebeginn.
Konkrete Ursache reproduziert: `cancel()` in `supervisorScope` wählte `CoroutineScope.cancel`
statt der gleichnamigen LumoSession-Methode. Die neue Anfrage brach sich vor dem Senden selbst ab.
Der gemeinsame Produktions-RequestRunner für Chat und Verbindungstest stoppt jetzt gezielt den
vorherigen Worker, wartet auf Cleanup und startet den neuen Auftrag. Status und Aufrufer bleiben
korrekt getrennt; Owner-Schließen verhindert einen späteren Sendebeginn. Kein neuer Server/Dienst
oder neue Berechtigung. Die früheren Browsertests deckten diese Kotlin-Aufrufstelle nicht ab.
Die Korrektur ist durch echte Kotlin-Regressionen und Gesamtbuild geprüft; **auf dem Pixel ist der
vollständige STT → Lumo → Skill → TTS-Ablauf weiterhin nicht bestätigt**.

App-Commit `d1d4b7ebd49123ced9f636d3055839b4ed7b5c31`, Branch `codex/iris-lumo-request-cancel`, Basis `codex/iris-lumo-webview-fixes`; main unverändert.
[GitHub-Testrelease](https://github.com/madebycli/Iris/releases/tag/iris-test-11-d1d4b7eb) · [APK](https://github.com/madebycli/Iris/releases/download/iris-test-11-d1d4b7eb/iris-test-arm64.apk) · [CI](https://github.com/madebycli/Iris/actions/runs/41633804939) · [PR #9](https://github.com/madebycli/Iris/pull/9)
SHA-256 `d4ff0dd679eae296fc4aebbbebc3234b72cc4b46769104e7ac4e575b40bab696`, 218547381 Bytes, ARM64, minSdk28/targetSdk36, Paket `app.iris.assistant.debug`.

Optionaler direkter Lumo-Webclient von Proton mit nativen Iris-/Dicio-Funktionsaufrufen.
Kein zusätzlicher Server, keine Early-Access-API, kein API-Key. Marmalade STT/TTS bleiben lokal;
klassische Bedienung ohne Cloud bleibt Standard. Zehn Einstellungsbereiche, Setup maximal sieben
Schritte mit Restzähler, keine Tastatur-/Systemrollen-Einrichtung. Alle Testwerkzeuge erhalten.

Der ausdrückliche spätere Nutzerauftrag ersetzt den früheren LLM-Ausschluss. Protons normaler
Webclient bleibt für Anmeldung/Gastzugang/Modellwahl zuständig. Keine Cookies/Passwörter exportieren.
Client-Tools über window.LumoConnectors/iris_skill; DocumentStart auf exakter Lumo-Origin, sonst
validiertes JSON. Request-ID/aktivierte Skill-ID/Kommando streng prüfen, Scope vor IntentBridge-
Prepare abgleichen. Rechte/Bestätigungen und echte Ergebnisquellen bleiben lokal. Kein Javascript-
Android-Interface und keine freie Ausführung von Modellcode. Lokale Dialoge haben Vorrang.

## Tatsächlicher Prüfstand

**728 JVM-Tests, 0 Fehler, 0 übersprungen**, Gesamt-APK-Build und AndroidTest-Kotlin erfolgreich.
Darin acht neue Request-Lifecycle-Fälle einschließlich Reproduktion des alten Fehlers; dieselben
acht Fälle zusätzlich per Kotlin-CLI gegen den Produktionsrunner ausgeführt, kein zusätzlicher
separater Testsatz. 31 Offline-Chromium-Fixtures/0 Fehler. ICU86 Muster/5 Unicodefälle/negative
Kontrolle, ein Rust-Hosttest, ARM64/JNI/API28 und APK-Signatur/16-KB-ZIP geprüft. Alle zehn öffentlichen
Release-Assets vollständig gelesen; Größen/GitHub-Digests/SHA256SUMS stimmen. **Kein eigener Pixel-/
Android-End-to-End-/Login-/Audio-Gerätetest dieser Korrektur; keine neue Live-Cloudanfrage in dieser
Sitzung.** Frühere Browser-Liveberichte sind ausdrücklich historische Referenzen.

## Grenzen und nächste Arbeit

- Pro Nutzerturn eine Iris-Funktion; keine fertige native Datei-/Bild-/Projektintegration und kein autonomer Mehrschritt-Agent. Der Webclient-Vertrag kann sich bei Proton ändern.
- Google Clock: nur nächste tatsächliche Uhrzeit-Vorkommnis über öffentliche API. Keine beliebigen einmaligen Daten oder vollständige Fremd-Weckerliste. „Bestätigt“ nur aus tatsächlichem Android-Status.
- Bestehende Dicio-Timer bleiben prozessgebunden. Keine Zuverlässigkeitszusage nach Prozessende.
- Wetter ausschließlich echte Breezy-/Gadgetbridge-Daten; Orte dort speichern/aktualisieren/weitergeben. Kein eigener Wetterdienst/Geocoder, keine erfundenen Werte.
- Kalender-, Kontakt- und Benachrichtigungsinhalte werden nicht als Cloud-Toolresultate übertragen. Eingaben mit Namen gehen bei aktiviertem Lumo an Proton; andere kurze lokale Ergebnisse können als Callback und späterer Kontext übertragen werden.
- Öffentliche App-/Web-/CREATE_SHORTCUT-Verknüpfungen; private dynamische Launcher-Shortcuts nicht allgemein zugänglich. WLAN/Daten/Flugmodus öffnen Systemeinstellungen, keine privilegierten Toggles.
- Tasks.org/Notizen/persistente Timer/WhatsApp-RemoteInput/mehrstufige Automationen/Extension-Updates und private Usage/Kiyori/Untis-Daten bleiben offen. AI Usage/Kiyori nicht geändert.
- Keine gemessenen Pixel-Latenz-/RAM-/Akkuwerte oder NPU-Zusage. Website nur bei aktivem Cloudmodus und geöffneter App; keine eigene Hintergrunddienst-/Leerlauf-Pollschleife. Original-Website kann eigene Netzwerkverbindungen unterhalten.
- CI-Debugsignaturen können abweichen: vor nötiger Neuinstallation Daten/Modelle sichern; Deinstallation löscht lokale Daten. Dauerhafte private Signaturverwaltung noch offen. APKs/Schlüssel nicht committen.

Aktueller persistenter Sparse-Checkout: /workspace/iris-lumo-request-fix; vollständiger Build auf GitHub.
Lokale Kotlin-Tests verwenden denselben Produktionsrunner und dieselben acht Fälle wie die JVM-Suite.
Neues Log bei erneutem Fehler: IrisLumo-Zustände ohne Inhalte. Native Konto-Anmeldeseite/Pop-ups
und neuer begrenzter Container sind noch nicht am Pixel geprüft.
Zuerst Pixel-Abnahme gemäß TESTANLEITUNG.md, besonders Login/WebView → STT → Lumo → Skill → TTS,
Bestätigung/Abbruch/Hintergrund und deaktivierter Modus. M0–M7 nicht insgesamt abgenommen.
Persönlichkeit: Situationen + echte Slots via PersonaPack. Neuer Code unter …/iris/, kleine Dicio-
Eingriffe mit „Iris:“ markieren. Lizenzen/Originalquellen/Testtools erhalten, keine APKs/Schlüssel
committen, main nicht ändern. Keine Arbeit in AI Usage/Kiyori. Details: HANDOFF.md,
docs/LUMO_INTEGRATION.md, reports/LUMO_REQUEST_CANCELLATION.md. Frühere widersprüchliche Stände:
docs/history/STATE_BEFORE_LUMO_REQUEST_FIX.md; frühere APK nicht als aktuelle Lumo-Fassung ausgeben.
