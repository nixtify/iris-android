# Native Musikerkennung im Iris-Chat

Neuer Nutzerauftrag hebt die vorherige Zurückstellung auf. Vor Einbettung wurde erläutert, dass
unverändertes Audile keinen exportierten Recognize-and-return-Dienst bietet. Eingebettet wird nur
sein GPL/SongRec-Fingerprint-Kern, keine zweite App-Oberfläche/Boot-/Hold-/Datenbankfunktion.
Source/Änderungen: `third_party/audile-songrecfp/IRIS_UPSTREAM.md`, Audile-Commit
ad381a1217c1fbd0af11645f92954cf114b1b3ae; Lizenzdatei bleibt dabei.

Ablauf: ausdrückliche Anfrage → Online-Freigabe → acht Sekunden sichtbare Mikrofonaufnahme →
16-kHz-Mono-Fingerabdruck lokal → Shazam-Request → echte Titel/Interpret/Cover-Daten im Chat.
Rohaufnahme nur im RAM, kein Speichern oder Wiederholen im Hintergrund. Verlassen/Abbrechen stoppt
Aufnahme/Request. Keine GPS-Daten, kein Accounttoken, kein dauerhafter Gerätebezeichner. Netzrequest
enthält Fingerabdruck, Zeitstempel, Zeitzone und normale Verbindungsdaten (z. B. IP-Adresse).

Musikdienstknöpfe verwenden echte installierte App-Logos, sonst einen neutralen Musikplatzhalter.
Sie öffnen explizit als **Suche** bezeichnete Links für Titel/Interpret, keine unbestätigte Wiedergabe.
Albumcover stammt nur aus dem tatsächlichen Erkennungsergebnis; kein generiertes/fingiertes Cover.

## Dienstbedingungen und technische Grenze

Gelesen am 02.11.2026: https://www.shazam.com/terms (Weiterleitung Apple Media Services),
https://www.apple.com/legal/internet-services/itunes/de/terms.html,
https://www.shazam.com/privacy. Die Bedingungen enthalten Beschränkungen für automatisierte
Nutzung/Extraktion und Zugang über fremde Software; die GPL-Lizenz des Fingerprint-Codes ist keine
Dienstlizenz von Apple. Dies ist eine **inoffizielle Kompatibilitätsanbindung**, kein zugesicherter
ShazamKit-Vertrag und keine Behauptung einer rechtlichen Freigabe oder dauerhafter Verfügbarkeit.
Kein Scrapingkorpus/Training, keine Konten-/Geräte-/Standort-Impersonation und kein Umgehen von
Authentifizierung oder Quoten. Dienstablehnung/Rate-Limit wird als Fehler ausgewiesen.
Offizielles ShazamKit für Android wäre separat hinsichtlich Entwicklerkonto/Token/SDK-Lizenz und
GPL-Verträglichkeit zu prüfen. AudD/ACRCloud mit eigenen Zugangsdaten bleiben weitere mögliche Adapter.

Build: Rust1.95.0 und NDK26.3, `tools/dev/build-music-fingerprint.sh` vor `:app:assembleDebug`.
Hosttests prüfen deterministische Signaturen; Android-JNI wird für arm64/API28 mit 16-KB-ELF-Seiten
gebaut. Kein erfolgreicher Geräte- oder Live-Erkennungstest behaupten, bevor er tatsächlich lief.

## Geprüfter Netzwerkvertrag

Ein einzelner echter Abgleich aus der Entwicklungsumgebung mit der synthetischen Hosttest-Tonfolge
liefert HTTP200 und `matches: []` ohne Track. Unveränderte Iris-Kennung, kein GPS/zufälliges Gerät,
Millisekunden-Zeitstempel. Damit ist die Anfrage aktuell akzeptiert; es ist kein Songerkennungs- oder
Pixel-Erfolg. Bericht: `../reports/SHAZAM_SYNTHETIC_PROTOCOL.json`.
