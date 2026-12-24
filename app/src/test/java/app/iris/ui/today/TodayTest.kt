package app.iris.ui.today

import app.iris.assistant.ChatCard
import app.iris.assistant.WeatherKind
import app.iris.skills.Glance
import app.iris.skills.WeatherService
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import org.stypox.dicio.iris.overview.OverviewEvent

/** What the header picks from the day. Times are plain numbers here, "now" is 100. */
class TodayTest : StringSpec({
    val weather = ChatCard.Weather("Musterstadt", "Heute", WeatherKind.CLOUD, "Bewölkt", "4°", "1° bis 6°", 20)
    fun event(title: String, begin: Long, end: Long) = OverviewEvent(title, "$begin", false, begin, end)
    fun wholeDay(title: String) = OverviewEvent(title, null, true)
    fun today(vararg events: OverviewEvent) = Today.of(Glance("Mittwoch", weather, events.toList(), null), 100)!!

    "nothing known is no day" {
        Today.of(Glance("Mittwoch", null, null, null), 100) shouldBe null
        Today.of(Glance("Mittwoch", null, null, "07:00"), 100)!!.alarm shouldBe "07:00"
    }

    "what is over is gone, and that is not called a free day" {
        val day = today(event("Frühsport", 10, 20))
        day.events.shouldBeEmpty()
        day.next shouldBe null
        day.nothingPlanned shouldBe false
        today().nothingPlanned shouldBe true
    }

    "the next one is the next to begin, then one going on, then one for the whole day" {
        today(wholeDay("Ferien"), event("Schule", 50, 150), event("Zahnarzt", 200, 250)).next?.title shouldBe "Zahnarzt"
        today(wholeDay("Ferien"), event("Schule", 50, 150)).next?.title shouldBe "Schule"
        today(wholeDay("Ferien")).next?.title shouldBe "Ferien"
    }

    "at most three, those with a time first" {
        val day = today(wholeDay("Ferien"), event("A", 50, 150), event("B", 200, 250), event("C", 300, 350), event("D", 400, 450))
        day.events.map { it.title } shouldBe listOf("A", "B", "C")
        today(wholeDay("Ferien"), event("A", 50, 150)).events.map { it.title } shouldBe listOf("A", "Ferien")
    }

    "it changes when an event begins or ends" {
        val glance = Glance("Mittwoch", null, listOf(wholeDay("Ferien"), event("A", 50, 150), event("B", 120, 250)), null)
        Today.changesAt(glance, 100) shouldBe 120L
        Today.changesAt(glance, 120) shouldBe 150L
        Today.changesAt(glance, 250) shouldBe null
    }

    "a notice only stands in for missing weather" {
        Today.of(Glance("Mittwoch", null, null, null, WeatherService.Notice.STALE), 100)!!.notice shouldBe WeatherService.Notice.STALE
        Today.of(Glance("Mittwoch", weather, null, null, WeatherService.Notice.STALE), 100)!!.notice shouldBe null
    }
})
