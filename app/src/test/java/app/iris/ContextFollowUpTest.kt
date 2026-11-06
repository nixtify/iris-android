package app.iris

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import java.time.LocalDate
import org.stypox.dicio.iris.nlu.IntentKind
import org.stypox.dicio.iris.nlu.WeatherAdvice

class ContextFollowUpTest : StringSpec({
    val today = LocalDate.of(2026, 11, 5)
})
