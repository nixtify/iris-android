package app.iris.agent

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class AgentTextTest : StringSpec({
    "a longer state continues the one before" {
        val text = AgentText()
        text.begun shouldBe false
        text.write("Morgen")
        val before = text.state.value
        before shouldBe AgentText.State("Morgen", part = 1, working = false)
        text.write("Morgen ist der Zahnarzt.")
        text.state.value.continues(before) shouldBe true
    }
    "what comes after an action is a new part, even when it begins with the same words" {
        val text = AgentText()
        text.write("Ja")
        val before = text.state.value
        text.working()
        text.state.value shouldBe AgentText.State("Ja", part = 1, working = true)
        text.write("Ja, morgen um 15 Uhr.")
        text.state.value.part shouldBe 2
        text.state.value.continues(before) shouldBe false
    }
    "the model takes something back within a part" {
        val text = AgentText()
        text.write("Hm, <thi")
        val before = text.state.value
        text.write("Hm,")
        text.state.value.part shouldBe 1
        text.state.value.continues(before) shouldBe false
    }
    "a part begins with something to see" {
        val text = AgentText()
        text.write("Ich sehe nach.")
        text.working()
        text.write("\n")
        text.state.value shouldBe AgentText.State("Ich sehe nach.", part = 1, working = true)
    }
})
