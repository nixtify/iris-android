# Übergabe an die nächste KI / Entwicklung

Stand: 31.10.2026. Dieses Dokument ist maßgeblich; frühere Pläne und Statusnotizen sind historische Zwischenstände.

## Nutzerziel

Eine installierbare APK, keine separaten STT-/TTS-Installationen. Ein grober Chatverlauf mit Mikrofontaste reicht zunächst. Spracheingabe → lokales LLM → Dicio-Skill/Android-Aktion → gesprochene Antwort. Der Nutzer will testen, keine weitere reine Planung. Marmalades vollständige Einrichtung, Einstellungen, Modell- und Stimmenverwaltung erhalten. Offline als Standard, Cloud optional. Pixel 9, GrapheneOS, Deutsch. Alle technisch sinnvollen Dicio-Funktionen erhalten und später fehlende deutsche Skills ergänzen.

Testfälle: freie Formulierungen zu Wetter in Köln, Wecker stellen/anzeigen, aktuelle Zeit, App öffnen, Mediensteuerung/Lieder sowie Dicios weitere Funktionen. Wetterwerte ausschließlich aus Dicios Wettertool; keine allgemeine Webrecherche, keine erfundenen Werte. Bei fehlender Uhrzeit nachfragen. Ergebnisse und Fehler wahrheitsgemäß aussprechen.

## Gewählte Architektur und implementierter Code

Die eigentliche Integration liegt in `dicio/`, nicht im ursprünglichen leeren Iris-Checkout. Dicio bleibt Besitzer von Application, Assistenten-UI, Gesprächsverlauf, SkillEvaluator und Berechtigungsablauf. Die beiden Marmalade-Apps werden als Android-Libraries kompiliert und ihre Activities/Services im selben APK-Manifest zusammengeführt.

- `app/.../iris/LocalRouter.kt`: MediaPipe tasks-genai 0.10.24, Modellimport aus app-privatem Speicher, GPU standardmäßig oder explizit CPU. Ein Mutex serialisiert Inferenz. Modellantworten müssen JSON mit erlaubten Aktionsnamen sein; Felder, Zahlenbereiche und erwarteter Dicio-Zielskill werden geprüft. Ein vorheriger Dialogschritt wird als Kontext gehalten. Kein GGUF-Backend, kein nachgewiesener NPU-Pfad, keine automatische Modellauswahl oder getestete Modelldatei.
- `app/.../iris/ModelSetupActivity.kt`: einfache Modellimport-Oberfläche, GPU-Schalter, Einstieg in beide internen Marmalade-Activities und Dicio. Noch keine durchgehende geführte Einrichtung. Zwei Launcher-Einstiege.
- `app/.../eval/SkillEvaluator.kt`: direkte Dicio-Befehle zuerst; nur nicht erkannte Eingaben gehen ans LLM. Wetter, Zeit, App-Start und Medien werden auf kanonische deutsche Dicio-Befehle abgebildet. Berechtigungen bleiben bei Dicio. Antworten bestehender Skills werden direkt angezeigt/gesprochen, Wetterwerte nicht vom LLM erzeugt. Das ist noch keine vollständige strukturierte Tool-API für alle Skills.
- Wecker: explizite AlarmClock-Intents (SET_ALARM / SHOW_ALARMS). Die App meldet die Übergabe an die Uhr-App. Es gibt keinen zuverlässigen Speichernachweis und keine ausgelesene Weckerliste. Nicht „Wecker gestellt“ behaupten, solange die Speicherung nicht bestätigt werden kann.
- `app/.../iris/MarmaladeInput.kt`: Adapter von SpeechEngineManager/SttEvent auf Dicios SttInputDeviceWrapper/InputEvent. APPS-Surface, Deutsch, kurze Befehle. Bei fehlendem Modell öffnet sich die mitgelieferte Marmalade-STT-Einrichtung.
- `app/.../di/SttInputDeviceWrapper.kt`: Provider liefert den neuen Marmalade-Adapter.
- `app/.../io/speech/AndroidTtsSpeechDevice.kt`: Android-TTS wird explizit mit der eigenen Paket-ID initialisiert, damit der im selben APK registrierte Marmalade-TTS-Service verwendet wird. Diese Selbstbindung ist auf Gerät noch ungetestet.
- `app/.../App.kt`: startet die übernommenen STT- und TTS-Initialisierer. Marmalade Application-Klassen sind im Library-Modul zu injizierbaren ContextWrapper-Initialisierern umgewandelt; nur Dicio besitzt die echte Application.
- `marmalade-stt/` und `marmalade-tts/` innerhalb von `dicio/`: Bibliotheks-Buildskripte, kopierter Kotlin-Code, angepasste Manifeste ohne zweite Application/Launcher. STT-Preferences sind mit `@Named("iris-stt-settings")` getrennt; TTS nutzt eigene Preferences.
- Root-Nachbarordner `marmalade-stt/` und `marmalade-tts/`: Ausgangsquellen, Ressourcen, Tests, native Komponenten und Werkzeuge bleiben erhalten. STT textproc und die Marmalade-UI werden als weitere Module eingebunden.

## Tatsächliche Builds und Prüfungen

1. Unverändertes Marmalade STT: ARM64-Fdroid-Debug-APK erfolgreich gebaut. Native Lizenzprüfung bestand (kein espeak/piper im STT-APK). APK als separater Upstream-Zwischenstand unter artifacts/.
2. Marmalade-TTS-Unit-Tests: nach vielen Netzwerkfehlern beim Abruf von Robolectric-Testabhängigkeiten abgebrochen. Keine bestandene Suite behaupten.
3. Dicio plus LocalRouter, noch ohne Marmalade: `:app:assembleDebug` erfolgreich in 7m40s. apksigner-Signaturprüfung und aapt-Metadatenprüfung erfolgreich. APK SHA-256: `95d4a38b76b9a518b6c3571997e3380f06e8fbf1413196398b226bf66c10c1de`. Diese APK ist NICHT der jetzige vollständige Integrationsquellstand.
4. Gemeinsamer Build: beide Marmalade-Kotlinmodule kompilierten. Erster Manifestfehler durch XML-Namespace-Präfix korrigiert. Nächster Build scheiterte in `:app:hiltJavaCompileDebug`: `androidx.datastore.preferences.core.Preferences` fehlt auf dem Compiler-Klassenpfad der App. Protokoll: `reports/iris-all-build3.log`.
5. Danach wurden die `implementation`-Abhängigkeiten beider Marmalade-Librarymodule in `api` geändert, damit Hilt ihre Typen im App-Klassenpfad sieht. Diese Korrektur ist noch NICHT erneut gebaut. Prüfen, ob einzelne gezielte `api`-Abhängigkeiten genügen.
6. `adb devices` zeigte kein Gerät. Keine Installation, Audio-/Weckerprüfung, Modellinferenz, Benchmark oder GrapheneOS-Abnahme durchgeführt.

## Nächste konkrete Arbeiten

1. Integrationsbuild mit genügend Speicher erneut ausführen, Hilt-Graph und alle weiteren Compiler-/Manifest-/JNI-Konflikte lösen. Nicht mit dem älteren Dicio+LLM-APK verwechseln.
2. Nativen Marmalade-TTS-CMake-Build und Android-16-KB-Seitenausrichtung prüfen. Das neue Library-Skript hat nicht alle nativen Flags des Originals übernommen. STT-JNI liegt für diesen Snapshot aus dem erfolgreichen Originalbuild bei; zum Reproduzieren Original-STT-Build verwenden und nur sherpa-onnx-jni/marmalade-cpu übernehmen. ONNX Runtime wird gemeinsam auf 1.28.0 aufgelöst; TTS war ursprünglich 1.26.0. Beides auf echte Laufzeitverträglichkeit prüfen.
3. Frischen Installationsstart auf Pixel 9 prüfen: Hilt-Appinitialisierung, TTS-Katalog/Assets/Room-Seeding, STT-Modelldownload und Auswahl, deutscher TTS-Modell-/Stimmendownload. Es ist noch keine deutsche Stimme oder Parakeet-Installation in der Gesamtapp auf Gerät nachgewiesen.
4. Resource-Namenskollisionen der drei Apps prüfen. Namespaces allein verhindern keine finalen Android-Ressourcenkollisionen. Assets/Privacy-/Lizenzanzeigen und Manifest-Settings-Aliase kontrollieren.
5. Eine wirklich kompatible MediaPipe-Modelldatei auswählen, Lizenz/Download dokumentieren und testen. Beliebige `.task`-/`.bin`-Dateien sind nicht automatisch kompatibel. Unterscheiden zwischen allgemeiner Konversation, Rückfragen und tatsächlichen Toolresultaten. Verhindern, dass ein freier `reply`-Text Erfolge erfindet. Mehrturn-Kontext/Abbruch/Fehlerbehandlung verbessern; keine neue Modellinferenz während laufender Aktion unkontrolliert starten.
6. Modellimport/KI-, STT-, TTS-Einrichtung in einen verständlichen Ablauf bringen. Mikrofon, Benachrichtigungen, Medien-Benachrichtigungszugriff und Android-Assist-/IME-/TTS-Rollen nur bei Bedarf erklären und anfordern. Dicio-Inputeinstellungen passen noch nicht vollständig zum nun fest verdrahteten Marmalade-Adapter. TTS-Neuinitialisierung nach Stimmen-/Spracheinstellung prüfen.
7. Alle Dicio-Skills als kontrollierte strukturierte Tools abdecken; aktuell gibt es nur die oben genannten LLM-Routen. Die ursprüngliche Dicio-Skillbasis liegt vollständig bei, aber nicht jeder Skill besitzt deutsche Satzdefinitionen oder eine KI-Tooldefinition.
8. End-to-End-Tests und aussagekräftige Validator-/Fehlertests ergänzen. Erst danach einen als Gesamtversion bezeichneten APK-Prerelease liefern.

## Bekannte Grenzen / dritte Perspektive

Die Architektur ist ein schnell erstellter Integrationsprototyp, keine nachgewiesene ideale Lösung. Prüfen, ob dedizierte STT-/TTS-Facades statt System-Service-Selbstbindung und vollständigen UI-Modulen robuster sind. Die aktuelle LLM-Anbindung normalisiert Text für Dicios Satzmatcher; langfristig besser direkt typisierte Skills ansprechen. Auch das JSON-Verhalten eines kleinen Modells muss getestet werden; ein Prompt ist keine technische Garantie gegen Halluzinationen. Wecker prüfen/lesen braucht mehr als ACTION_SHOW_ALARMS.

Dicios Wettertool ruft OpenWeatherMap current weather auf, nicht eine Vorhersage. Ohne Stadt nutzt der Originalcode IP-Ortung über ipinfo.io. Für den ersten Test reichen aktuelle Werte mit ehrlicher Kennzeichnung. Wetter braucht Netzwerk; Sprache und LLM sollen lokal bleiben.

Pixel 9 hat Tensor G4. Keine NPU-Nutzung ist bewiesen. Marmalades eingecheckte Untersuchungen nennen Einschränkungen der verfügbaren Tensor-SDK-Pfade; Aussagen vor Umsetzung anhand aktueller Herstellerdokumentation prüfen. GPU ist in LocalRouter lediglich angefordert, nicht auf Pixel gemessen. CPU ist bei STT/TTS nicht pauschal ineffizienter: Operatorunterstützung, Latenz, Energie und Temperatur auf dem Gerät vergleichen.

## Umgebung / Reproduktion

Die ursprüngliche Cloud hatte ein 7.9-GB-Laufwerk; es lief voll. Caches, CLDR und erzeugte native STT-/TTS-Zwischendateien wurden ohne Löschung nach `/tmp/iris-build-cache` verschoben und am Ursprungsort verlinkt. `/tmp` ist flüchtig. Diese Pfade sind keine Voraussetzung des hochgeladenen Quellstands. Toolchains und Originaltests wurden erhalten. Buildskripte nutzen SDK/JDK aus der jeweiligen Umgebung; keine API-Schlüssel für optionale Cloud-Anbieter wurden hinzugefügt. Dicios öffentlicher Upstream-Wettercode enthält seine vorhandene API-Konfiguration.
