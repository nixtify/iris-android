# Breezy Weather → Iris (Gadgetbridge-Weitergabe)

Entscheidung 02.11.2026, ausdrücklicher Nutzerwunsch: Wetterdienst, Download und Standortverwaltung
bleiben bei Breezy Weather. Iris implementiert ausschließlich das lokale Interoperabilitätsformat.
Keine eigene HTTP-Wetterabfrage, kein API-Schlüssel, kein IP-Ortungs- oder Geokodierungsfallback.
Breezy ist dafür eine separate optionale Datenquelle; STT/TTS/Dicio bleiben vollständig in Iris.

## Geprüfte Quellen / Lizenz

Breezy Weather, `main` geprüft am 02.11.2026, Commit
`e17cb94d6a7d72b920740347f7e72bb190a6d088`:

- [GadgetbridgeService.kt](https://github.com/breezy-weather/breezy-weather/blob/e17cb94d6a7d72b920740347f7e72bb190a6d088/app/src/main/kotlin/org/breezyweather/sources/gadgetbridge/GadgetbridgeService.kt)
- `sources/gadgetbridge/json/GadgetbridgeData.kt`, `GadgetbridgeDailyForecast.kt`, `GadgetbridgeHourlyForecast.kt`
- `common/source/BroadcastSource.kt`, `sources/RefreshHelper.kt` (Empfängerauswahl/Versand)

Upstream: LGPL-3.0. Kein Breezy-Quellcode oder Wetterdienst-SDK übernommen, eigenständiger Parser mit
Protokolltests. Iris-Gesamtwerk bleibt GPL-3.0 (Dicio/espeak-ng); bestehende Lizenzdateien bleiben erhalten.
Breezy-Wetteranbieter und deren Nutzungs-/Datenschutzbedingungen werden in Breezy konfiguriert, nicht
von Iris festgelegt. Die frühere Open-Meteo-Recherche begründet keinen Einbau oder API-Aufruf.

## Vertrag

Broadcast-Action: `nodomain.freeyourgadget.gadgetbridge.ACTION_GENERIC_WEATHER`.
Iris registriert einen zunächst deaktivierten, exportierten Manifest-Receiver. Erst der Schalter in
Einstellungen → Wetterverbindung aktiviert ihn. Breezy kann Iris anschließend in seiner Empfängerauswahl
finden und explizite Paket-Broadcasts senden. Kein laufender Dienst, keine periodische Abfrage.

- `WeatherGz`: gzip-komprimiertes JSON-Array aller konfigurierten Orte; bevorzugter Eingang.
- `WeatherJson`: unkomprimiertes Einzelobjekt des ersten Ortes, Rückwärtskompatibilität.
- `location`: Ortsname. `timestamp`: Unix-Sekunden der Datenaktualisierung.
- `currentTemp`, `todayMinTemp`, `todayMaxTemp`, `forecasts[].minTemp/maxTemp`: Kelvin.
- `currentConditionCode` / `forecasts[].conditionCode`: OWM-Zustandskode, kein eigener OWM-Zugriff.
- `precipProbability`: Prozent. `sunRise`: Unix-Sekunden, auch in Tagesvorhersagen.
- `forecasts` enthält Folgetage, nicht heute. `hourly` liefert echte Stundenwerte mit `timestamp` (Unix-Sekunden), `temp` (Kelvin), `conditionCode` und `precipProbability` (Prozent).

Grenzen: 1 MiB komprimiert, 2 MiB entpackt, 20 Orte, 32 Folgetage und 192 Stundenzeilen pro Ort. Zeitstempel und Prozent-/Zustandskodes müssen ganzzahlig sein; unplausible Temperaturen bleiben fehlende Daten. Fehlerhafte, übergroße oder
unbrauchbare Nutzdaten werden ignoriert, der letzte gültige Snapshot bleibt gespeichert.
Kein Signaturrecht authentifiziert den Absender dieses öffentlichen Protokolls. Nach Opt-in können
auch andere installierte Apps den Action-Namen verwenden; Iris behauptet keine kryptografisch
verifizierte Herkunft. Payloads werden begrenzt/validiert und nie als Code ausgeführt.

## Ehrliche Auswahl / Prognose

Nur exakter oder eindeutig qualifizierter Ortsname (z. B. `Paris, France`); keine Auswahl eines zufälligen
Paris bei mehreren Treffern. Ohne Ort: konfigurierter Dicio-Standardort oder einziger empfangener Ort;
sonst Rückfrage, Datum und Jacke/Schirm-Wunsch bleiben erhalten.

Daten älter als sechs Stunden oder mehr als zehn Minuten in der Zukunft werden nicht vorgelesen.
Die Tagesliste enthält **kein explizites Datum und keine Zeitzone**. Iris wählt nur Tageszeilen mit einem
realen Sonnenaufgangszeitstempel am angefragten Datum in der konfigurierten Zeitzone. Kein Raten über
Arraypositionen. Für Paris `Europe/Paris` verwenden. Ohne solchen Zeitstempel (u. a. polare Orte) meldet
Iris den Tag als nicht verfügbar. Für mehrere Zeitzonen vor der Anfrage passend umstellen.

Aktuell unterstützt:

- Aktuelle Temperatur ohne behauptete aktuelle Regenwahrscheinlichkeit.
- Tages-Min/Max für heute/morgen/Wochentag, sofern die Tageszeile einen echten Datums-Zeitstempel hat.
- Explizite Uhrzeiten, wenn genau dieser Zeitstempel einmal im Stundenpayload steht. Keine Rundung
  von 17:30 auf 17:00, keine stillen DST-Fold-/Gap-Annahmen.
- Vormittag 06–11 Uhr, Nachmittag 12–17 Uhr, Abend 18–23 Uhr. Bei bereits begonnener Tageszeit
  nur noch nicht vergangene Stundenwerte; die Antwort nennt deren tatsächlichen Anfang und Ende.
- Nächste 1–168 Stunden: kommende volle Ortsstunden, beginnend nach der aktuellen Stunde.
  Bei 13:20 und drei Stunden sind das 14:00/15:00/16:00. Die Antwort nennt „Stundenwerte“ und
  den tatsächlichen Timestamp-Bereich, über Mitternacht mit beiden Daten, bei Offsetwechsel mit Offsets.
- Kleidungsempfehlung ohne Zeitraum: nächste drei Stunden, ausdrücklich so in der Antwort benannt.

Jede angefragte Stundenzeile muss genau einmal und mit gültiger Temperatur existieren. Lücken,
Duplikate, vergangene oder widersprüchliche Zeiträume werden gemeldet. Keine Interpolation,
kein Tageswert als Ersatz für eine Stunde, keine Wochenaggregation. Die gewählte Wetterzeitzone
bleibt global; Orte mehrerer Zeitzonen benötigen eine passende Einstellung vor der Anfrage.
Einheiten kommen aus den bestehenden Dicio-Einstellungen.

Jacke-Regel: Minimum der ausgewählten Werte < 15 °C. Schirm-Regel: mindestens eine gemeldete
Regenwahrscheinlichkeit ≥ 40 %. Aus Stundenwahrscheinlichkeiten wird **keine Gesamtwahrscheinlichkeit**
erfunden: genannt wird der höchste gemeldete Stundenwert. Bei fehlenden Regenwerten wird eine
niedrige Schirmwahrscheinlichkeit nicht behauptet. Wetterzustände stammen nur aus den ausgewählten
Kodes; unbekannte Kodes sind keine Behauptung von klarem Himmel.

Die Wetterverbindung zeigt Ort, wirklichen Datenstand, Aktualisierungsbedarf und Anzahl vorhandener
Temperatur-Stundenwerte. Cache-Löschen deaktiviert die Weitergabe nicht; eine neue Breezy-Aktualisierung
kann wieder Daten liefern. Opt-out deaktiviert weiterhin den Receiver. Kein zusätzlicher Netzabruf.

## Noch erforderliche Gerätetests

`TESTANLEITUNG.md`: echte Empfängerauswahl in Breezy, Paris-/Köln-Refresh, gzip-Mehrortdaten, Stunden-/Tageszeiten, Min/Max und
Sonnenaufgangsdatum vergleichen, veraltete Daten und fehlenden Ort testen, Opt-out prüfen.
Bisher nur JVM-Protokolltests und Android-Compile, kein Breezy-/Pixel-Roundtrip in dieser Umgebung.
