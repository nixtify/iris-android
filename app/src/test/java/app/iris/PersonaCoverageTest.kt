package app.iris

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import org.stypox.dicio.iris.agent.PersonaDefaults
import org.stypox.dicio.iris.agent.Situation

class PersonaCoverageTest : StringSpec({
    "every situation the assistant says has a template in both languages" {
        for (lang in listOf("de", "en")) {
            val pack = PersonaDefaults.pack(lang)
            val missing = Situation.entries.filter { pack.responses[it].isNullOrEmpty() }.map { it.name }
            println("MISSING $lang: $missing")
            missing shouldBe emptyList()
        }
    }
})
