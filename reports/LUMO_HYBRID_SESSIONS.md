# Iris: lokale Befehle zuerst, kurze Lumo-Unterhaltungen und Gast-Wiederanlauf

03.11.2026, Branch codex/iris-hybrid-sessions von codex/iris-lumo-request-cancel; main unverändert.

## Nutzerauftrag und konkret implementierter Ablauf

- Standard bei aktiviertem Lumo: Iris-Slots/Android-Adapter, dann Dicio-Satzmuster, zuletzt Lumo für
  nicht erkannte Texte. Lokale Folgefragen/Bestätigungen bleiben lokal. Optional Cloud-zuerst schaltbar;
  bei pausiertem Cloudzugang bleiben bekannte lokale Befehle auch dann verfügbar. Cloud selbst bleibt
  standardmäßig aus, bis der Nutzer ausdrücklich aktiviert.
- Vollständige Regeln/Skillbeispiele einmal vorbereiten. Automatisch nach Laden/Refresh, solange Iris
  sichtbar ist; danach kompakte Anfragen mit neuer Request-ID, Gerätezeit, Sprache, erlaubten Skill-IDs
  und höchstens einem redigierten echten Ergebnis. Bei ungültigem Protokoll einmal volle Formatkorrektur,
  vor jeder Android-Aktion. Die Regeln werden nicht unkontrolliert gekürzt; kein Versprechen, dass ein
  externer LLM-Kontext unbegrenzt erhalten bleibt. Jede Aktion wird weiterhin lokal validiert.
- Gewünschtes Modell/Antwortmodus in Iris-Preferences speichern und nach Refresh prüfen/wiederherstellen,
  soweit Proton die Auswahl erlaubt. Sperren/Quoten nicht überschreiben, fehlende Wiederherstellung
  anzeigen. Init-Prompt nur nach Modellprüfung; keine Passwörter/Cookies/Sitzungsschlüssel auslesen.
- Gast-Privatsphäre/Reparatur: standardmäßig automatische Webdaten-Bereinigung vor mehr als 20 Iris-
  Anfragen im Kontext sowie nach erkanntem Providerlimit. Verbindungstests, Init und Reparaturen zählen
  mit; Zähler über Prozessstarts speichern. Konservativ Platz für Init/Reparatur reservieren, daher
  gegebenenfalls schon vor20 eine neue Unterhaltung. Aktuelle Quelle: LumoConversationState.
- Nutzerpräzisierung: Es geht um veraltete Webdaten nach dem Tageslimit und Wiederanlauf, nicht um
  zusätzliche Kontingente. Ein gemeldetes Limit samt Tag bleibt deshalb in Iris-Preferences erhalten,
  auch nach Cookie-/WebStorage-Bereinigung. Keine Modell-Anfragenserie nach dem Limit. Beim Öffnen an
  einem folgenden lokalen Tag darf ein normaler Verfügbarkeitsversuch wieder stattfinden; bei erneutem
  Limit wieder pausieren. Keine Behauptung, dass Proton nur IPs zählt oder exakt um Mitternacht freigibt.
- Automatisches Bereinigen nur für Gastzugang; angemeldete Konten nicht automatisch abmelden. Optional
  abschaltbar. Manuelles Abmelden/Webdaten-Löschen bleibt und deaktiviert Lumo nicht mehr. Bleibt die
  App während der Bereinigung nicht sichtbar, abbrechen und bei erneutem Öffnen nachholen. Kein Dienst,
  Wakeword, Dauerpolling oder Hintergrund-Modellstart. Der Startprompt wird bei verfügbarem Dienst und
  sichtbarer App vorbereitet; nach erkanntem Limit erst nach Freigabe/erneutem normalen Versuch.

## Tatsächlich geprüft vor dem Gesamtbuild

-39 Offline-Chromium-Fixtures am Produktions-JavaScript grün: vorhandene31 und acht zusätzliche Fälle
  für Composer-Bereitschaft, Initialisierung ohne Tools, kurze Skill-ID-Liste, Kontextbindung, Abbruch
  einer ungenutzten Cloud-Fortsetzung und begrenzte Gast-Dialogbedienung. Kein Netzwerk im Fixturetest.
- Acht ursprüngliche Kotlin-Request-Lifecycle-Fälle erneut grün. Kleine pure Kotlin-Probe prüft Kontext-
  Budget, Quotenblock und Routing sowie die echten Prompt-Templates. Bei drei Beispielskills: kurzer
  Nutztext304 statt vollem2832 Zeichen (ca.89 Prozent kleiner); echte UUID erhöht beide geringfügig.
- Compile-only Vorprüfung von Session/Preferences/Runner/Templates mit Android-SDK36 und Platzhalter-
  Typen für unabhängige Protokollteile erfolgreich. Dies ist KEIN vollständiger App-/Compose-Build und
  kein Android-Runtime-Test. Der vollständige Build und die erwarteten754 JVM-Tests folgen in CI.
- Ein tatsächlicher mobiler Browserlauf lieferte korrektes Init-Ack, Begrüßung und native Zeit-/Wetter-
  Aufrufe mit kurzen Prompts: ca.7,1/8,1/5,3/4,5 Sekunden. Kein Android ausgeführt, kein Pixelbenchmark.
  Neue-Unterhaltung-DOM-Verifikation lief dabei in einen Timeout. Ein weiterer Versuch antwortete zwar
  mit requestgebundenem JSON-Reply, aber nicht dem exakt erwarteten Ack-Wort. Deshalb ist die App nun
  an validierte Reply-Struktur/Nonce gebunden; Android-Aktionen sind im Init weiterhin ausgeschlossen.
  Browser-Livebericht LUMO_HYBRID_INITIAL_LIVE.json ist ein früherer, teilweise fehlgeschlagener Versuch;
  er wird nicht als vollständiger Erfolg oder Cookie-Reset-/Geräteabnahme ausgegeben.

## Noch offen / Handy-Abnahme

Erster vollständiger CI-Lauf41667755226 scheiterte vor den Tests an einer fehlenden Deklaration von
lumoConfiguration in der SkillEvaluator-Schnittstelle. Die Implementierung war bereits vorhanden;
Schnittstelle und Screenshot-Fake wurden ergänzt. Dieser fehlgeschlagene Lauf ist kein Testnachweis.

Automatisches Cookie-/WebStorage-Löschen auf Vanadium, Unterbrechen/Fortsetzen, App-Neustart und
Wiederanlauf am nächsten Tag, Modelleinstellung/Proton-Freigaben und voller Sprachpfad. Init/Folge-
prompts können extern länger dauern; keine garantierten2Sekunden. Authentifizierter Neue-Unterhaltung-
DOM-Pfad benötigt weitere Abnahme; Gast-Reparatur verwendet direkte native Webdaten-Bereinigung.
Breezy-Wetter, Clock-Datumsgrenzen, prozessgebundene Timer und alle bisherigen offenen Skills bleiben.
Raw-Nutzerlogs nicht committen, APK/Schlüssel nicht ins Git. Neuer APK-/Integritätsnachweis folgt nach
wirklich erfolgreichem vollständigem GitHub-Build.
