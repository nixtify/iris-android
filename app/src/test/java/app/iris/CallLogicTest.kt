package app.iris

import app.iris.skills.CallCommands
import app.iris.skills.FuzzyTitle
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class CallLogicTest : StringSpec({
    "call requests are recognised in German and English" {
        CallCommands.parse("Ruf Anna an", "de") shouldBe "anna"
        CallCommands.parse("Rufe bitte Max Mustermann an", "de") shouldBe "max mustermann"
        CallCommands.parse("Anna anrufen", "de") shouldBe "anna"
        CallCommands.parse("call Anna Meyer", "en") shouldBe "anna meyer"
        CallCommands.parse("Wie wird das Wetter", "de") shouldBe null
        CallCommands.parse("ruf einen Taxi an", "de") shouldBe null
    }
    "names are ranked, a first name finds the full name" {
        val names = listOf("Anna Müller", "Anja Schmidt", "Tom Becker", "Annabelle Roth")
        FuzzyTitle.rank("anna", names).first() shouldBe "Anna Müller"
        FuzzyTitle.rank("zzzz qqqq", names) shouldBe emptyList()
        FuzzyTitle.rank("tom", names) shouldBe listOf("Tom Becker")
    }
})

class NavigationLogicTest : StringSpec({
    "destinations are recognised" {
        app.iris.skills.NavigationCommands.parse("Navigiere nach Hamburg", "de") shouldBe "hamburg"
        app.iris.skills.NavigationCommands.parse("wie komme ich zum Bahnhof", "de") shouldBe "bahnhof"
        app.iris.skills.NavigationCommands.parse("navigate to the airport", "en") shouldBe "the airport"
        app.iris.skills.NavigationCommands.parse("wie wird das Wetter", "de") shouldBe null
    }
})
