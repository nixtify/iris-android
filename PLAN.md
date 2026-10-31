# Entwicklungsplan: integrierter Android-Assistent

Stand: 31.10.2026. Status: Recherche begonnen; noch keine integrierte App und keine APK.

## Quellen und Entscheidung

- Dicio `3d1c15434f1cae94670dead51cfb127bb4f16705`, GPL-3.0: Assistent und Skill-System als Ausgangspunkt prüfen; vorhandene Sprachverarbeitung nutzt Vosk.
- Marmalade STT `c51648c0fe7cca8f92a7300809efd1c0a51261ce`, MIT: vollständige Einrichtung, Modelleinstellungen, RecognitionService, Diktieroberfläche und native STT-Engine übernehmen. Parakeet Ultra unterstützt laut Projekt Deutsch, Modellgröße ca. 671 MB.
- Marmalade TTS `cac6fc7397543230523108609c1b3337027dd251`, MIT-Quellen; ausgelieferte APK wegen eingebundenem espeak-ng GPL-3.0-or-later. Vollständige Engine-, Stimmen-, Alias- und Effektverwaltung sowie TextToSpeechService übernehmen.

Empfehlung: ein gemeinsames Android-Anwendungsmodul mit logisch getrennten STT-, TTS- und Skill-Modulen; Dicio als Ausgangspunkt für Skills evaluieren, aber Marmalade-Einrichtung und UI vollständig portieren. Das ist ein Architekturvorschlag, noch kein nachgewiesener Integrationsbuild. Android-Manifest, Ressourcen, Abhängigkeiten, JNI-Namen und Paketnamen zusammenführen. Lizenzen und Notices einschließlich Modelllizenzen im Ergebnis beilegen; APK als GPL-konformes Gesamtwerk behandeln und entsprechende Quellen bereitstellen.

## Umsetzung

1. SDK 36, JDK 21, NDK 26.3.11579264 und CMake 3.22.1 einrichten; gepinnte Submodule der Marmalade-Projekte initialisieren. Originaltests und Buildwerkzeuge beibehalten. Drei Ausgangs-Builds und Tests dokumentieren.
2. Gemeinsamen Gradle-Build mit einer Application-ID anlegen. STT samt Onboarding, Modellkatalog, Download, Einstellungen, RecognitionService und IME übernehmen. TTS samt Engine- und Stimmenverwaltung, Einstellungen und Android-TTS-Service übernehmen. Konflikte bei nativen Bibliotheken und ONNX Runtime lösen, Schutzprüfungen erhalten.
3. Assistentenoberfläche mit Mikrofon, Teiltranskripten, Textdialog und lokaler Sprachausgabe implementieren. Android-Assist-Einstieg und Berechtigungsabläufe testen.
4. Dicio-Skills und deutsche Satzdefinitionen integrieren; fehlende Übersetzungen ergänzen. Timer, Medien, Wetter, Rechner, Benachrichtigungen, Lampe, Suche und App-Start einzeln prüfen. Wetter und Websuche ausdrücklich als Netzwerkfunktionen kennzeichnen.
5. Lokale LLM-Laufzeit für austauschbare quantisierte Modelle einbinden; geeignete deutsch- und toolfähige Modelle anhand realer Gerätetests und ihrer Lizenzen auswählen. Validiertes JSON-Tool-Schema, Allowlist, Argumentprüfung und Bestätigung bei schreibenden Aktionen implementieren. Direkte Befehle vor LLM-Routing ausführen. Kalender, Tasks.org, Notizen und Wecker mit expliziten Android-Integrationen ergänzen.
6. Modellverwaltung mit Download-Integritätsprüfung, Speicherplatzanzeige und Löschung; optionalen Cloud-Anbieter nur nach ausdrücklicher Auswahl aktivieren. Offline-Betrieb und Fehlerfälle testen.
7. Unit- und Integrationstests, Lizenzprüfung, ARM64-Debug-APK und Pixel-9/GrapheneOS-Gerätetests: Modellinstallation, Offline-STT/TTS, Popup, Diktat, Skills, Berechtigungen, Hintergrundverhalten und Abbruch. Gerätetests nur nach tatsächlicher Ausführung als bestanden melden.

## Offene Punkte und Grenzen

Alle Ausgangsprojekte müssen noch gebaut und die tatsächliche Portierbarkeit geprüft werden. SDK 36 und NDK fehlen in der vorgefundenen Toolchain. Die Marmalade-Submodule sind noch nicht initialisiert. Die Stimme „Thomas“ konnte in einer ersten Quelltextsuche nicht bestätigt werden; verfügbare deutsche Stimmen und ihre Lizenzen müssen anhand des Modellkatalogs geprüft werden. Ein LLM wurde noch nicht evaluiert. Kein Gerätetest wurde durchgeführt.

## Ergänzung Pixel 9 und Arbeitsstand

Iris nutzt lokal Marmalade STT als Ausgangspunkt, um Einrichtung, Diktat und Modellverwaltung zu erhalten. Die native Integration von TTS und Dicio steht noch aus. Pixel 9 hat Tensor G4; der von Marmalade dokumentierte Google-Tensor-SDK-Pfad unterstützt laut deren Untersuchung G5, nicht nachweislich G4. GPU-, NNAPI- und CPU-Pfade müssen auf dem Zielgerät mit tatsächlicher Operator-Zuordnung, Latenz, Energie und Wärme gemessen werden; keine NPU-Nutzung vortäuschen. Android-Systemrollen für Assistent, Eingabemethode und TTS im Onboarding mit konkreten Einstellungen erklären; Laufzeitberechtigungen erst für die jeweilige Funktion anfragen.

## Priorität: Sprachbefehl bis Ergebnis

Marmalade-Einrichtung und Funktionsumfang erhalten. Die erste durchgängige Funktion ist „Wecker stellen“: STT-Endergebnis an einen lokalen Router geben, Uhrzeit und Absicht strukturiert ermitteln, bei fehlenden Angaben nachfragen und ausschließlich über eine validierte Tool-Schnittstelle ausführen. Das Sprachmodell darf weder Android-Intents noch beliebige Aktionen direkt ausführen. Die TTS-Antwort muss den bestätigten tatsächlichen Status wiedergeben: ACTION_SET_ALARM mit EXTRA_SKIP_UI kann von der Uhr-App anders behandelt werden und liefert keinen verlässlichen Nachweis, dass der Wecker gespeichert wurde; bei fehlender Bestätigung daher nur mitteilen, dass die Uhr-App geöffnet beziehungsweise die Anfrage übergeben wurde. Laufzeit und Modell müssen austauschbar sein, mit messbaren Hardware-Backends. Keine Cloud als Voraussetzung.

## Konkrete Abnahmeszenarien

- Wetter: unterschiedliche deutsche Formulierungen („Wie wird das Wetter in Köln?“, „Kannst du mir sagen, wie das Wetter in Köln wird?“) müssen das Wetter-Tool aufrufen. Antwort nur aus dessen Ergebnis; bei Fehler oder fehlender Information ehrlich nachfragen bzw. Fehler ausgeben. Dicios vorhandene Implementierung ruft OpenWeatherMap /data/2.5/weather auf und liefert aktuelle Bedingungen, keine Vorhersage. Bei Fragen nach künftigem Wetter muss ein Vorhersage-Endpunkt ergänzt oder die fehlende Vorhersage klar mitgeteilt werden; nicht aktuelle Werte als Prognose ausgeben. Das ist keine allgemeine Webrecherche, aber ein Netzwerkabruf. Ohne angegebene Stadt fällt Dicio aktuell auf IP-Ortung über ipinfo.io zurück; das im Produkt transparent machen und möglichst vermeiden.
- Wecker setzen und anzeigen, aktuelle Zeit, Lied/Mediensteuerung und installierte Apps öffnen; Aktionen mit Berechtigungen, fehlenden Ziel-Apps und wirklichem Ergebnis prüfen. Unterschiede bei Geräteherstellern und GrapheneOS berücksichtigen.
- LLM-Ausgabe darf Wetterwerte, Tool-Ergebnisse und Aktionsbestätigungen nicht erfinden. Nach Ausführung der Tools resultierende Daten unverändert bzw. mit validierter Darstellung ausgeben; bei Fehlschlag keine Erfolgsmeldung.
