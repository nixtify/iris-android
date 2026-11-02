# Breezy Weather → Iris (Gadgetbridge-Weitergabe)

Entscheidung 02.11.2026, ausdrücklicher Nutzerwunsch: Wetterdienst, Download und Standortverwaltung
bleiben bei Breezy Weather. Iris implementiert ausschließlich das lokale Interoperabilitätsformat.
Keine eigene HTTP-Wetterabfrage, kein API-Schlüssel, kein IP-Ortungs- oder Geokodierungsfallback.
Breezy ist dafür eine separate optionale Datenquelle; STT/TTS/Dicio bleiben vollständig in Iris.

## Geprüfte Quellen / Lizenz

Breezy Weather, `main` geprüft am 02.11.2026, Commit
`e17cb94d6a7d72b920740347f7e72bb190a6d088`:

- [GadgetbridgeService.kt](https://github.com/breezy-weather/breezy-weather/blob/e17cb94d6a7d72b920740347f7e72bb190a6d088/app/src/main/kotlin/org/breezyweather/sources/gadgetbridge/GadgetbridgeService.kt)
- `sources/gadgetbridge/json/GadgetbridgeData.kt`, `GadgetbridgeDailyForecast.kt`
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
- `forecasts` enthält Folgetage, nicht heute. `hourly` existiert upstream, wird hier noch nicht ausgewertet.

Grenzen: 1 MiB komprimiert, 2 MiB entpackt, 20 Orte, 32 Folgetage pro Ort. Fehlerhafte, übergroße oder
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

Aktuell: aktuelles Wetter und Tages-Min/Max für heute/morgen/Wochentag, soweit übermittelt. Einheiten
aus den bisherigen Dicio-Wettereinstellungen. Jacke-Regel: Tagesminimum < 15 °C. Schirm-Regel:
Regenwahrscheinlichkeit ≥ 40 %. Fehlende Regenwerte werden nicht als null interpretiert.
Explizite Uhrzeiten / nächste Stunden werden als noch nicht verfügbar gemeldet; kein Tageswert als
Stundenvorhersage. Antworten nennen Ort, Zeitraum und echte Werte. Es gibt keine freie Wetterrecherche.

## Noch erforderliche Gerätetests

`TESTANLEITUNG.md`: echte Empfängerauswahl in Breezy, Paris-Refresh, gzip-Mehrortdaten, Min/Max und
Sonnenaufgangsdatum vergleichen, veraltete Daten und fehlenden Ort testen, Opt-out prüfen.
Bisher nur JVM-Protokolltests und Android-Compile, kein Breezy-/Pixel-Roundtrip in dieser Umgebung.
