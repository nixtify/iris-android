# Direkte Lumo-Anbindung: tatsächlich geprüfter Stand (03.11.2026)

Branch `codex/iris-lumo-tools`, vom geprüften `codex/iris-shortcuts-music`. Kein Merge nach main.
Direkter normaler Lumo-Webclient; kein zusätzlicher Server, keine Early-Access-API und kein API-Key.

## Automatisch/lokal geprüft

- `:app:testDebugUnitTest :app:compileDebugAndroidTestKotlin`: erfolgreich in2m30s.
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

APK-Gesamtbuild, statische Paketprüfung und GitHub-Veröffentlichung folgen. APK/Keys nicht committen.
