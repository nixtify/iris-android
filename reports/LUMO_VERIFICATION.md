> Historischer Stand vor der reproduzierten Kotlin-Sendeabbruch-Korrektur. Aktuell:
> [LUMO_REQUEST_CANCELLATION.md](LUMO_REQUEST_CANCELLATION.md).

> Historischer Nachweis der ersten Lumo-Fassung (Release8). Nach dem Nutzer-Gerätetest:
> [aktuelle Korrekturen/Prüfung](LUMO_WEBVIEW_FIXES.md). Die Behebung am Pixel ist noch offen.

# Direkte Lumo-Anbindung: tatsächlich geprüfter Stand (03.11.2026)

Branch `codex/iris-lumo-tools`, vom geprüften `codex/iris-shortcuts-music`. Kein Merge nach main.
Direkter normaler Lumo-Webclient; kein zusätzlicher Server, keine Early-Access-API und kein API-Key.

## Automatisch/lokal geprüft

- `:app:testDebugUnitTest :app:compileDebugAndroidTestKotlin`: lokal erfolgreich in 2m30s.
  **713 JVM-Tests, 0 Fehler, 0 übersprungen**. Drei neue Regressionen verwenden tatsächliche,
  sanitisiert aufgezeichnete Lumo-Ausgaben und prüfen deren Route bis zum bestehenden Iris-Router.
- Host-ICU76: **86 tatsächlich exportierte Muster, 5 Unicodefälle**, negative Kontrolle abgewiesen.
- Chromium154 / Playwright1.62.1: **23 Offline-Browser-Fixtures, 0 Fehler** am Produktions-JavaScript:
  keine Fremd-Origin/Kontoseiten, stabile neue Antwortblöcke, Request-ID-Bindung, alte Antworten/
  Callbacks, Abbruch, keine Datei-/Bild-/Edit-Umdeutung, natives Callback-Ergebnis und Ein-Aufruf-Budget.
- Native WebView-/Navigationstests wurden nur kompiliert. Kein Android-Gerät/Emulator angeschlossen.

## Tatsächliche Live-Prüfung des normalen Lumo-Webclients

`tools/dev/probe-lumo-live.cjs --live` benutzt den unveränderten Webclient in einem echten Browser,
keine Early-Access-API und keine externen Proxy-APIs. Keine Anmeldung, Cookies oder Tokens exportiert.
Drei synthetische Fragen, im selben temporären Browserkontext:

1. Uhrzeitfrage: **natives `iris_skill`-Callback** mit `skill=current_time`, passende Request-ID.
2. Wetter morgen Paris: **natives Callback** mit `skill=weather`, Paris/morgen erhalten.
3. Wecker ohne Uhrzeit: JSON-Ask-Slot `time`, keine erfundene Uhrzeit und kein angelegter Wecker.

Alle3 Fälle gültig, davon2 native Funktionsaufrufe. Details `LUMO_LIVE_BROWSER.json`;
Fixture-Zusammenfassung `LUMO_BROWSER_FIXTURES.json`. Beobachtete Browserzeiten ca.7,8s/8,1s/19,6s
sind **keine Pixel- oder NPU-Messung**. Die Callback-Antwort im Live-Test war ausdrücklich
„nicht ausgeführt: kein Android-Gerät“; keine reale Uhr-/Wetter-/Weckeraktion wurde vorgetäuscht.

Frühere Versuche waren nicht alle erfolgreich: Eine komplette Assistant-Karte enthielt Statuslabel
außerhalb der eigentlichen Antwort, eine weitere Antwort war freie Prosa statt Protokoll. Der Adapter
liest daher nur die Antwort-Markdownblöcke bzw. echte Native-Callbacks. Die Lumo-Identität bleibt
unverändert; Iris wird als separate Anwendung mit lokal ausgeführten Funktionen beschrieben.
Eine Formatkorrektur ist einmal erlaubt und findet immer vor lokaler Ausführung statt.

## Noch nicht abgenommen

Pixel-/GrapheneOS-WebView, echter Konto-/2FA-Login, Mikrofon/STT/TTS, Google Clock, Kalender-/Kontakt-
provider, MediaSessions, echte Breezy-Daten, Rotation/Abbruch bei Gerätesperre und Akku/RAM/Latenz.
Ein erfolgreicher Browseraufruf ist kein bestandener Android-Gerätetest. Alle bisherigen Clock-/
Timer-/Shortcut-/Provider-Grenzen bleiben. Pro Turn höchstens eine Iris-Funktion; keine vollautomatische
Claude-Code-artige Mehrschrittausführung und keine Datei-/Bild-/Projektintegration im nativen Chat.

## Auslieferung

App-Commit `7c8f6c5c2e565da80580fa703eddf92475d4f153`, Branch `codex/iris-lumo-tools`, Basis `codex/iris-shortcuts-music`; main unverändert.
[GitHub-Testrelease](https://github.com/madebycli/Iris/releases/tag/iris-test-8-7c8f6c5c) · [APK](https://github.com/madebycli/Iris/releases/download/iris-test-8-7c8f6c5c/iris-test-arm64.apk) · [CI](https://github.com/madebycli/Iris/actions/runs/41615033694) · [PR #7](https://github.com/madebycli/Iris/pull/7)
SHA-256 `3870e9177322ce02b4b289ca0c6e3f7893268a321e0be84bca56f2c07db1769e`, 218497533 Bytes, ARM64, minSdk28/targetSdk36, Paket `app.iris.assistant.debug`.

**713 JVM-Tests, 0 Fehler, 0 übersprungen**; Gesamt-APK-Build und AndroidTest-Kotlin erfolgreich.
23 echte Offline-Chromium-Fixtures/0 Fehler. Drei tatsächliche Lumo-Webclient-Fragen gültig,
davon zwei native `iris_skill`-Aufrufe; im Browser ausdrücklich keine Android-Aktion ausgeführt.
Native Host-ICU: 86 echte Muster/5 Unicodefälle und negative Kontrolle, ein Rust-Hosttest;
ARM64-JNI/API28 gebaut, APK-Signatur/16-KB-ZIP-Ausrichtung geprüft. Alle acht öffentlichen Release-
Assets vollständig gelesen, Größen/GitHub-Digests/SHA256SUMS geprüft. **Keine Android-/Pixel-/
Login-/Audio-/Provider-Geräteabnahme**. Browsererfolg bestätigt keine reale OS-Aktion.

Tag vorab mit autorisierten Git-Rechten angelegt, Veröffentlichung durch Actions. APK/Keys nicht committen.
