package app.iris.skills

import app.iris.skills.TrackerContract.Action
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class TrackerContractTest : StringSpec({
    val item = WatchingItem(1, "Show", null, null, 3, 5, 4, null, null)
    "writes are checked before they leave Iris" {
        TrackerContract.check(Action.SetProgress(1, 4), item, 12) shouldBe null
        TrackerContract.check(Action.SetProgress(1, 13), item, 12) shouldBe "beyond_total"
        TrackerContract.check(Action.SetProgress(1, -1), item, 12) shouldBe "negative"
        TrackerContract.check(Action.SetProgress(1, 9000), item, null) shouldBe "too_big"
        TrackerContract.check(Action.SetProgress(1, 4), null, 12) shouldBe "not_in_list"
        TrackerContract.check(Action.SetStatus(1, "PAUSED"), item, null) shouldBe null
        TrackerContract.check(Action.SetStatus(1, "REPEATING"), item, null) shouldBe "bad_status"
    }
    "status words" {
        TrackerContract.parseStatus("setze Frieren auf pausiert") shouldBe "PAUSED"
        TrackerContract.parseStatus("ich schaue jetzt Frieren") shouldBe "CURRENT"
        TrackerContract.parseStatus("ich schaue das nicht mehr") shouldBe "DROPPED"
        TrackerContract.parseStatus("put it on hold") shouldBe "PAUSED"
        TrackerContract.parseStatus("mark as completed") shouldBe "COMPLETED"
        TrackerContract.parseStatus("auf geplant setzen") shouldBe "PLANNING"
        TrackerContract.parseStatus("wie wird das wetter") shouldBe null
    }
    "the rate limit stops bursts" {
        var now = 0L
        val limiter = TrackerContract.RateLimiter(3, 1000) { now }
        (1..3).all { limiter.tryAcquire() } shouldBe true
        limiter.tryAcquire() shouldBe false
        now = 2000
        limiter.tryAcquire() shouldBe true
    }
    "capabilities default to read only" {
        TrackerContract.parseCapabilities(null) shouldBe TrackerContract.Capabilities.NONE
        TrackerContract.parseCapabilities(mapOf("contract_version" to 2, "write_progress" to true, "write_status" to true, "refresh" to true, "extension_times" to true)) shouldBe
            TrackerContract.Capabilities(2, true, true, true)
        TrackerContract.parseCapabilities(mapOf("contract_version" to 2, "write_progress" to true)).write shouldBe false
    }
    "the confirmation names exactly what is sent" {
        TrackerContract.describe(Action.SetProgress(1, 5), "Frieren", true) shouldBe "Soll ich bei „Frieren“ den Fortschritt auf Folge 5 setzen? Kiyori bekommt nur die Anime-Nummer und diese Zahl."
    }
})
