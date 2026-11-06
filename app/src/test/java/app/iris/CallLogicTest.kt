package app.iris

import app.iris.skills.FuzzyTitle
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class CallLogicTest : StringSpec({
    "names are ranked, a first name finds the full name" {
        val names = listOf("Anna Müller", "Anja Schmidt", "Tom Becker", "Annabelle Roth")
        FuzzyTitle.rank("anna", names).first() shouldBe "Anna Müller"
        FuzzyTitle.rank("zzzz qqqq", names) shouldBe emptyList()
        FuzzyTitle.rank("tom", names) shouldBe listOf("Tom Becker")
    }
})

class NavigationLogicTest : StringSpec({
})
