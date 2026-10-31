# Iris – Android-Assistent, Entwicklungsübergabe

**Unfertiger Integrationsstand. Keine auf einem Pixel getestete Gesamtversion.**

Ziel: eine APK für Pixel 9 mit GrapheneOS und Deutsch als Hauptsprache. Marmalade STT erkennt Sprache, ein lokales austauschbares LLM interpretiert Anfragen, Dicio führt kontrollierte Skills aus, Marmalade TTS spricht das tatsächliche Ergebnis. Modellverwaltung, Einrichtung und Berechtigungen gehören in diese App.

Die bisherigen Quellen, Integrationsänderungen, Buildprotokolle und eine ausführliche Übergabe sind hier gesichert. Die vorhandenen APKs unter artifacts/ sind ältere, klar bezeichnete Zwischenstände, **keine fertige Zusammenführung aller drei Projekte**.

- [Übergabe und Architektur](HANDOFF.md)
- [Aktueller Projektkontext](.ai/CONTEXT.md)
- [Herkunft und Lizenzen](UPSTREAMS.md)
- [Tatsächliche Buildprotokolle](reports/)

## Struktur

`dicio/` ist die aktuelle Integrationsbasis. Dort liegen die neue KI-Anbindung, Marmalade-Bibliotheksmodule und Dicios gesamte ursprüngliche Skill-/UI-Basis. `marmalade-stt/` und `marmalade-tts/` enthalten die gepinnten Ausgangsquellen einschließlich nativer Komponenten, Tests und Werkzeuge. Die neuen Bibliotheksmodule verwenden teilweise deren Ressourcen und Quellpfade; die Ordnerstruktur deshalb erhalten.

## Build

JDK 21 und JDK 17, Android SDK 36, NDK 26.3.11579264, CMake 3.22.1. `ANDROID_HOME` auf das SDK setzen. Gradle muss beide JDKs erkennen; gegebenenfalls in der persönlichen Gradle-Konfiguration `org.gradle.java.installations.paths` setzen. Keine Zugangsdaten oder lokalen SDK-Pfade sind mitgeliefert.

```sh
cd dicio
./gradlew --no-daemon --max-workers=2 :app:assembleDebug
```

Der letzte komplette Integrationsbuild ist gescheitert. Details und eine anschließend angewandte, noch nicht getestete Klassenpfadkorrektur stehen in HANDOFF.md. Keine CI wurde eingerichtet oder gestartet. Die Bibliotheksmodule übernehmen für den Prototyp die aus dem erfolgreichen STT-Build erzeugten JNI-Bibliotheken; entsprechender nativer Quellcode liegt bei. Eine saubere Gradle-Verknüpfung zum nativen Source-Build ist noch nötig.
