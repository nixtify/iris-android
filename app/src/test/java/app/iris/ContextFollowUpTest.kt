package app.iris

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import java.time.LocalDate
import org.stypox.dicio.iris.dialogue.ContextFollowUp
import org.stypox.dicio.iris.nlu.IntentKind
import org.stypox.dicio.iris.nlu.WeatherAdvice

class ContextFollowUpTest : StringSpec({
    val today = LocalDate.of(2026, 11, 5)
    "short weather follow-ups are understood" {
        listOf("und morgen?", "Und wie sieht es morgen aus?", "regnet es dort auch", "what about tomorrow", "und am Samstag").forEach {
            ContextFollowUp.weather(it, today)?.kind shouldBe IntentKind.WEATHER
        }
    }
    "tomorrow is the date and rain asks for the umbrella" {
        ContextFollowUp.weather("und morgen?", today)!!.date!!.date shouldBe today.plusDays(1)
        (WeatherAdvice.UMBRELLA in ContextFollowUp.weather("regnet es dort auch", today)!!.advice) shouldBe true
    }
    "other topics and long sentences are not weather follow-ups" {
        listOf("und mein Stundenplan morgen", "und morgen ein Termin", "stell einen Wecker für morgen", "wie spät ist es",
            "ich möchte wissen ob ich nächste Woche zum Arzt gehen kann und ob es dann regnet oder nicht").forEach {
            ContextFollowUp.weather(it, today) shouldBe null
        }
    }
})
