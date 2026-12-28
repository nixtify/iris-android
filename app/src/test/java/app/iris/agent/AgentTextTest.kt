package app.iris.agent

import app.iris.agent.AgentText.Interim
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class AgentTextTest : StringSpec({
    "a text grows and then stands, and the next one follows below it" {
        val text = AgentText()
        text.begun shouldBe false
        text.write(1, "Ich sehe")
        text.write(1, "Ich sehe nach.")
        text.state.value shouldBe AgentText.State(id = 1, text = "Ich sehe nach.")
        text.stands(1, "Ich sehe nach.")
        text.state.value shouldBe AgentText.State(listOf(Interim(1, "Ich sehe nach.")), id = 1)
        text.write(3, "Um 15 Uhr")
        text.state.value shouldBe AgentText.State(listOf(Interim(1, "Ich sehe nach.")), id = 3, text = "Um 15 Uhr")
    }
    "a sentence less than two seconds after the last one goes on in its bubble" {
        var now = 0L
        val text = AgentText { now }
        for ((id, at) in listOf(1 to 0L, 2 to 1_999L, 3 to 3_998L, 4 to 5_998L, 5 to 9_000L)) { now = at; text.stands(id, "Satz $id.") }
        text.state.value.interims.map { it.joins } shouldBe listOf(false, true, true, false, false)
    }
    "what broke off goes, what stood stays" {
        val text = AgentText()
        text.stands(1, "Ich sehe nach.")
        text.write(2, "Thom")
        text.drop()
        text.state.value shouldBe AgentText.State(listOf(Interim(1, "Ich sehe nach.")), id = 2)
        text.begun shouldBe true
    }
})
