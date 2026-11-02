# Aktueller Projektkontext (02.11.2026)

Aktiver Branch: `codex/unified-voice-ui`, Basis `codex/alexa2-m0-m1` (d693d98d), ursprünglich
`claude/iris-llm-first`. Nicht auf main arbeiten. Neuester Nutzerauftrag: sichtbare Dicio-UI ersetzen,
alle aktiven Einstellungen/Original-Marmalade-Seiten in einer Navigation, zusammenhängendes Onboarding
mit Seiten-/Restzahl, Home-Sprachchat, Zeit/datierter Wecker/Wetter morgen Paris. **Kein LLM.**

Wetterdienstwahl ist entschieden: **Breezy Weather per Gadgetbridge-Broadcast**, kein eigener Wetterdienst,
kein Open-Meteo/OWM-Fallback, keine stille Geokodierung. `docs/BREEZY_WEATHER.md` ist der Vertrag.
MainActivity → IrisRoot; neuer Code `iris/ui`, `iris/weather`, `iris/alarm`; Dicio bleibt Backend.
Marmalade-Modell-/Stimmen-/Diktat-/Reader-/Benchmark-Seiten bleiben eingebettet. Wakeword/Keepalive
wegen Leerlaufregel deaktiviert, originale Upstream-Quellen erhalten. Keine APKs/Schlüssel committen.

Automatischer letzter M1-Stand: 407 Tests/0 Fehler. Neue Ergebnisse: `reports/UNIFIED_UI_VERIFICATION.md`.
Keine Geräteprüfung in dieser Umgebung (`adb devices` leer). M0-STT-Abnahme, Alarmton bei Sperre/Neustart,
Breezy-Roundtrip, UI-Navigation und Leerlauf/Latenz auf Pixel weiterhin offen. Nicht M0–M7 als fertig melden.
Hand-off: `HANDOFF.md`, `IMPLEMENTATION_STATUS.md`, `TESTANLEITUNG.md`; jüngste Aktualisierungen stehen oben.

Aktuelle automatische Prüfung: **437 Tests / 0 Fehler**, APK-Build grün, AndroidTest-Kotlin kompiliert; Signatur und 16-KB-ZIP-Ausrichtung erfolgreich. Kein Gerät angeschlossen. APK-SHA-256 `45a76286eefbf999ec5dd4f8d2ac8b7371296cf563f8fbcfceff741ffead4ef2`.
