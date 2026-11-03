# Lumo: Selbstabbruch vor dem Senden reproduziert und korrigiert (03.11.2026)

Branch `codex/iris-lumo-request-cancel`, Basis `codex/iris-lumo-webview-fixes`; main unverändert.
Der Nutzer meldet für Release10 erneut einen fehlgeschlagenen Verbindungstest. Neues Log lokal
geprüft, vollständige Datei und personenbezogene Inhalte nicht ins Repository übernommen.

## Evidenz und konkrete Ursache

Im neuen Log: wiederholt `page_loaded_ready_true`, aber kein `request_preparing`, `request_sent`,
`request_timeout` oder `request_no_foreground_client`. Ein früher `page_error_network` im Login-
Verlauf wird später von bereitem Webclient gefolgt und erklärt nicht allein den fehlenden Sendebeginn.

Der Android-Code hatte folgenden Aufruf:

```kotlin
suspend fun ask(...) = supervisorScope {
    cancel()
    val task = async(Dispatchers.Main.immediate) { /* send */ }
    task.await()
}
```

**`cancel()` bindet hier an `CoroutineScope.cancel`, nicht an die gleichnamige LumoSession-Methode.**
Damit wird die neue Scope vor Start des Sendearbeiters abgebrochen. Das erklärt, warum selbst der
Verbindungstest die Website nicht anspricht und warum die Sendestufen im Log fehlen.

Das Verhalten wurde mit dem echten Kotlin-Compiler und kotlinx-coroutines reproduziert:
Unqualifizierter Aufruf → CancellationException, weder Member-Methode noch Sendebody erreicht.
Expliziter Member-Aufruf → Sendebody ausgeführt, Antwort zurückgegeben, Aufrufer weiterhin aktiv.
Die Reproduktion bleibt als absichtliche Negativkontrolle in den neuen gemeinsamen Tests erhalten.

## Korrektur

`LumoRequestRunner` führt den gemeinsamen Lifecycle für Android-Chat und Verbindungstest aus:
explizite Worker-Referenzen, registrierter Lazy-Start, nur vorherigen Worker abbrechen und dessen
Cleanup abwarten. Statusrücksetzung nur für den zugehörigen Auftrag. Stoppen, Fehler und Schließen
lassen keinen verspäteten Sendebeginn zu. Keine neuen Dienste, Netzwerk-Endpunkte oder Rechte.
`LumoSession.ask` verwendet diesen Runner; der mehrdeutige Scope-Aufruf ist entfernt. Zusätzlich
`request_entered` als Diagnose vor der Worker-Registrierung. Settings verschlucken echte Owner-
Cancellation nicht mehr als allgemeine Verbindungsfehlermeldung.

## Tatsächlich ausgeführt

- Acht gemeinsame Kotlin-Fälle gegen den **Produktionsrunner** mit deterministischem In-Process-
  Transport, direkt kompiliert/ausgeführt: 0 Fehler. Dieselben Fälle sind als Kotest-Tests eingebunden.
  Enthält Negativkontrolle, erste/zweite Anfrage, Fehler, Stoppen, Ersatz/Cleanup, Owner-Schließen und
  Abbruch eines Ersatzauftrags während alter Bereinigung. Keine Cloud- oder Android-Aufrufe dabei.
- 31 Offline-Chromium-Fixtures am unveränderten Browseradapter: 0 Fehler.
- Der neue Logbefund ist ein Nutzer-Gerätetest von Release10, **kein Gerätetest dieser Korrektur**.
  Frühere Live-Browserantworten beweisen keine erfolgreiche Android-Anfrage; genau diese Lücke
  wird durch den neuen gemeinsamen Lifecycle-Test ergänzt, aber ein Pixel-End-to-End-Test bleibt nötig.

Ein vollständiger lokaler Android-/Gradle-Build wurde in dieser Sitzung nicht ausgeführt: nach
Umgebungsneustart waren temporäre Projekt-/Maven-Caches weg; wenig persistenter Platz. Aktuell
sparsamer Checkout `/workspace/iris-lumo-request-fix`. Vollständigen Build/728 JVM-Tests und APK-
Veröffentlichung führt GitHub Actions aus; Ergebnis und Integritätsprüfung folgen erst nach Erfolg.

## Erneuter Handytest

KI / Lumo → Seite laden → Verbindung testen. Im neuen Log müssen nun `request_entered`,
`request_preparing`, `request_sent` und danach `model_reply_received` oder ein konkreter Fehler
erscheinen. Erfolg erst bei tatsächlicher Antwort. Dann Chat erst mit getippter Uhrzeit, danach per
Mikrofon/TTS testen; Breezy-Wetter und bewusst bestätigten Testwecker separat prüfen. Stoppen und
App-Hintergrund dürfen keine spätere Aktion auslösen. Bestehende Cloud-/Modell-/Clock-/Timergrenzen
bleiben. Kein Cookie-/Passwortexport. Debug-Signatur kann eine Daten löschende Neuinstallation verlangen.
