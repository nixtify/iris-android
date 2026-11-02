# Natürliche Formulierungen und vorsichtiges Fuzzy Matching

## Nutzerziel

„Ich bin gerade in Köln kannst du mir sagen wie das Wetter morgen hier wird“ muss als
WEATHER / Köln / morgen verstanden werden. Die Wortreihenfolge ist kein festes Satzkommando.
Kein LLM. Wetterquelle bleibt ausschließlich der lokal empfangene Breezy-Snapshot.

## In dieser Erweiterung implementiert

- Ort endet an einer erkannten Satzteilgrenze, statt den gesamten Text hinter „in“ zu übernehmen.
- Explizite Ortsangabe im selben Satz kann „hier“/„dort“ auflösen, auch vor der Wetterfrage.
- „Ich bin in Köln … Wetter morgen in Paris“ verwendet die ausdrücklich angefragte Stadt Paris.
- Verschiedene gleichrangige Ortsangaben und „hier“/„dort“ ohne genannten Ort führen zu
  `PLACE_UNCLEAR` und einer Ortsrückfrage. IntentBridge lässt dabei keinen Standardort-Fallback zu.
- Eine Ortsantwort auf die Rückfrage behält das angefragte Datum. Kein verstecktes Speichern
  des Aufenthaltsortes, keine GPS-/IP-Annahme und kein Übertragen des Ortes aus älteren Befehlen.
- Mehrere verschieden erkannte Uhrzeiten / explizite „sieben oder siebzehn“-Alternativen führen
  zu einer Uhrzeitrückfrage. Ungültige Alternativen können nicht durch die erste gültige Zeit
  verdeckt werden. Zahlwort-Tippfehler werden nicht auf einen ausführbaren Wecker geraten.
- DE-/EN-Beispiele und Negativfälle im Golden-Korpus und `NluCompositionTest`.

Das ist eine Erweiterung bekannter Grammatiken, noch kein allgemeines Sprachverständnis. Nicht jede
freie Formulierung oder regionale Uhrzeit wird unterstützt. Der Parser hat keinen semantischen
Weltwissens-Kontext. Stadtaliasnamen und Erkennungsfehler werden noch nicht fuzzy aufgelöst.

## Spätere Ausbaustufen

1. **Getrennte Tokenansichten:** Originaltext für Eigennamen erhalten, normalisierte Tokens für
   Absichten und Zahlen. Zahlwörter innerhalb von Ortsnamen nicht global in Ziffern umwandeln.
2. **Absicht + Slots statt fertiger Sätze:** Satzteile zu Ortsnennung, Wetterfrage, Datum und Uhrzeit
   getrennt erfassen. Verneinung, Korrektur („nicht Köln, sondern Paris“) und Zeitbezüge ergänzen.
   Andere Befehle weiterhin an Dicio weitergeben, bestehende Skills nicht durch eine generische
   Fuzzy-Suche verdrängen.
3. **Gezieltes Fuzzy Matching:** nur bekannte Schlüsselwörter/Aliasse; begrenzte Edit-Distanz,
   Mindestlänge und klarer Abstand zum zweitbesten Treffer. Eigennamen gegen die tatsächlich
   empfangenen Breezy-Orte/Aliasse prüfen. Mehrdeutige Treffer vorschlagen und bestätigen lassen.
   Kein Volltext-Ähnlichkeitswert, der aus irgendeinem Satz irgendeine Android-Aktion macht.
4. **Uhrzeitgrammatik:** Zahlwörter, Uhr/Minuten, halb/viertel/vor/nach, morgens/abends und
   regionale Formen getrennt testen. „Siebzehn“ nicht durch Ähnlichkeit in „sieben“ verwandeln.
   Widersprüche oder unsichere Erkennungen ergeben eine gezielte Rückfrage, keine Aktion.
5. **Optionaler Dialogkontext:** erst ausdrücklich bestätigten Ort/Zeitraum kurz und nur während
   einer Sitzung merken; sichtbar zurücksetzen. „Hier“ darf keinen dauerhaften oder unbestätigten
   Standort behaupten. Noch nicht implementiert.
6. **Golden-Tests vor jeder Regel:** Umsortierungen, Füllwörter, STT-Fehler, unbekannte Orte,
   widersprüchliche Zeitangaben und Verneinungen. Gemessene Treffer-/Fehlaktionsquote und
   Router-Latenz auf dem Pixel dokumentieren. Keine erfundenen Performance-Werte.

Der Aktionspfad führt Tools erst bei eindeutigen Slots aus; Persönlichkeiten formulieren anschließend
nur reale Ergebnisse über die bestehenden Situationen. Ein zukünftiges Ähnlichkeitsverfahren darf
weder die Berechtigungsprüfung noch die Bestätigungsregeln der Wecker umgehen.
