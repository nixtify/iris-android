# Testanleitung – Entwurf, noch keine Abnahme

Die neue KI-Anbindung liegt im Dicio-Quellbaum und ist noch keine Verbindung aller drei Projekte. Erst nach erfolgreichem Build installieren und prüfen.

1. Über „Iris KI einrichten“ ein mit MediaPipe 0.10.24 kompatibles Modell importieren. Eine beliebige GGUF-Datei genügt nicht. GPU ist Standard, NPU wird nicht behauptet.
2. Dicio starten, Deutsch wählen, Mikrofonzugriff erlauben und die vorhandene Sprach- und Berechtigungseinrichtung durchgehen. Ohne Marmalade-Port nutzt dieser Zwischenstand Dicios ursprüngliche STT-/TTS-Anbindung.
3. Direkte Befehle und freie Umschreibungen vergleichen: aktuelle Zeit, Wetter Köln, App öffnen, Musik pausieren/fortsetzen. Mediensteuerung benötigt eine aktive Mediensitzung sowie Dicios Benachrichtigungszugriff.
4. „Stelle einen Wecker für 7 Uhr 30“, „Zeige meine Wecker“ und Wecker ohne Uhrzeit testen. Nach Rückfrage antworten. Android-Uhr-App auf tatsächliche Speicherung prüfen; Übergabe ist keine garantierte Speicherung.
5. Flugmodus, fehlendes oder ungeeignetes Modell, verweigerte Berechtigungen und fehlende Uhr-App prüfen. Fehler dürfen keine Erfolgsantwort erzeugen.

Bisher kein Pixel-9-Test durchgeführt. Keine Latenz-, Energie- oder Qualitätsmessung vorhanden.
