# Wetterdienstprüfung vor M2

Gelesen am 02.11.2026:
- https://open-meteo.com/en/terms
- https://open-meteo.com/en/licence

Noch keine neue Wetter-API implementiert. Der Nutzer wurde nach Open-Meteo versus Ausbau des bestehenden OpenWeatherMap-Wegs gefragt; die Entscheidung steht aus.

## Open-Meteo

Die freie API ist nur für nicht kommerzielle Nutzung vorgesehen. Die Bedingungen nennen private/nicht gewinnorientierte Apps ohne Werbung oder Abonnements als zulässig. Limits: unter 10.000 Anfragen/Tag, 5.000/Stunde und 600/Minute. Eine spätere kommerzielle Bereitstellung muss gesondert geprüft werden; die Datenlizenz allein erlaubt nicht automatisch die Nutzung des freien API-Endpunkts für kommerzielle Apps.

Daten stehen unter CC BY 4.0; Namensnennung, Lizenzlink und Kennzeichnung von Änderungen sind erforderlich. Die Lizenzseite führt weitere Datenquellen einschließlich GeoNames auf. Beim Einbau müssen Wetterkarte und Über-/Datenschutzbereich Attribution und Lizenzlinks enthalten; Aggregation/Einheitenumrechnung als Verarbeitung dokumentieren.

Datenschutz: Die freie API darf IP-Adressen aus technischen Gründen verarbeiten. Serverprotokolle können geografische Koordinaten enthalten und werden laut Bedingungen nach 90 Tagen gelöscht. Für Iris wäre vorgesehen, nur den gewünschten Stadtnamen für die Geokodierung und dessen Koordinaten für die Wetterabfrage zu senden, keinen Sprachmitschnitt, Gesprächsverlauf oder Gerätebezeichner. Keine stille IP-Ortung oder Standortberechtigung. Vor Nutzung in der App verständlich erklären.

Technische Leitplanken bei Auswahl: nur nutzerinitiierte Abfragen, keine Polling-/Hintergrundarbeit; begrenzte Timeouts; explizite Fehler bei fehlenden Daten; keine erfundenen Werte und keine automatische Umschaltung auf einen anderen Anbieter. Forecast-Zeiten anhand der Zeitzone des Zielorts auswerten, Datenverfügbarkeit/Horizont prüfen. Tests mit Fake-Netz unabhängig von Live-Dienst und API-Schlüsseln.

## OpenWeatherMap

Der bestehende Dicio-Code liefert aktuelles Wetter. Forecast-Zugang, Geokodierung, Nutzungsbedingungen und Schlüsselinhaberschaft müssen vor einer Erweiterung geprüft werden. Kein neuer Schlüssel wird eingecheckt. Aus dem Erfolg einer aktuellen Wetterabfrage darf nicht auf verfügbaren Forecast-Zugang geschlossen werden.
