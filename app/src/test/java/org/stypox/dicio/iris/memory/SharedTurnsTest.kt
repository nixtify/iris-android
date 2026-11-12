package org.stypox.dicio.iris.memory

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import org.json.JSONObject

class SharedTurnsTest : StringSpec({
    beforeTest { SharedTurns.clear() }
    "turns expire, are bounded and keep the route" {
        SharedTurns.add(TurnRoute.LOCAL, "spiele Atemlos", "Anfrage übergeben", now = 0)
        SharedTurns.lastRoute(now = 1000) shouldBe TurnRoute.LOCAL
        SharedTurns.lastRoute(now = SharedTurns.MAX_AGE_MS + 1) shouldBe null
        repeat(10) { SharedTurns.add(TurnRoute.CLOUD, "u$it", "r$it", now = 5) }
        SharedTurns.recent(now = 6).size shouldBe SharedTurns.MAX_TURNS
        SharedTurns.lastRoute(now = 6) shouldBe TurnRoute.CLOUD
    }
    "the online AI sees what the local function did, as data" {
        SharedTurns.add(TurnRoute.LOCAL, "Spiele Atemlos durch die Nacht", "Anfrage übergeben: Musikanfrage Atemlos durch die Nacht", now = 0)
        val json = JSONObject(SharedTurns.withReceipt(null, now = 10)!!)
        json.getJSONArray("recent_turns_context_only").getJSONObject(0).getString("route") shouldBe "iris_local_function"
        val merged = JSONObject(SharedTurns.withReceipt("""{"handled_locally":true}""", now = 10)!!)
        merged.getBoolean("handled_locally") shouldBe true
        SharedTurns.withReceipt(null, now = SharedTurns.MAX_AGE_MS + 1) shouldBe null
    }
    "follow-up detection" {
        listOf("Spiel das", "Du sollst das spielen", "und morgen?", "ja bitte", "mach das", "play that", "yes please", "den ersten", "Und in Köln").forEach { SharedTurns.isFollowUp(it) shouldBe true }
        listOf("Wetter morgen in Köln", "Stell einen Wecker auf sieben Uhr dreißig für Montag früh bitte", "Taschenlampe an", "").forEach { SharedTurns.isFollowUp(it) shouldBe false }
    }
    "long texts are shortened" {
        SharedTurns.add(TurnRoute.LOCAL, "x".repeat(1000), "y".repeat(1000), now = 0)
        SharedTurns.recent(now = 1).single().user.length shouldBe SharedTurns.MAX_TEXT
    }
})
