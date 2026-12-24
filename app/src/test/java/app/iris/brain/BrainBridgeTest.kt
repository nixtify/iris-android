package app.iris.brain

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import org.json.JSONObject

/** The app and the core's network talk in JSON: the conversation goes in, acts and heads come out. */
class BrainBridgeTest : StringSpec({
    "the core's answer is read: acts likeliest first, every head with its confidence" {
        val u = Understanding.parse("""{"acts":[{"label":"weather","p":0.91},{"label":"time","p":0.05},{"label":"none","p":0.01}],"heads":{"date":{"label":"tomorrow","p":0.8},"nav":{"label":"none","p":0.97}}}""")!!
        u.act shouldBe Understanding.Scored("weather", 0.91f)
        u.acts.map { it.label } shouldBe listOf("weather", "time", "none")
        u.head("date") shouldBe "tomorrow"
        u.head("nav") shouldBe "none"
        u.head("missing") shouldBe "none"
        u.toString() shouldBe "act=weather@91 time@5 none@1 date=tomorrow"
    }

    "an answer without an act is no understanding" {
        Understanding.parse("""{"acts":[],"heads":{}}""") shouldBe null
    }

    "what a sentence rules out is read, and an answer without the field rules out nothing" {
        val pick = """"acts":[{"label":"op_pick","p":0.99}],"heads":{}"""
        Understanding.parse("""{$pick,"rules_out":true}""")!!.rulesOut shouldBe true
        Understanding.parse("""{$pick}""")!!.rulesOut shouldBe false
    }

    "the conversation is sent with every field the core reads" {
        val o = JSONObject(BrainContext(last = "school_next_lesson", last2 = "weather", shown = "lesson", titles = listOf("Mathe", "Englisch"), focus = 0,
            has = listOf("date"), age = 1, expect = "slot", slot = "time", lang = "de").toJson())
        o.getString("last") shouldBe "school_next_lesson"
        o.getString("last2") shouldBe "weather"
        o.getString("shown") shouldBe "lesson"
        o.getJSONArray("titles").let { a -> List(a.length()) { a.getString(it) } } shouldBe listOf("Mathe", "Englisch")
        o.getInt("focus") shouldBe 0
        o.getJSONArray("has").getString(0) shouldBe "date"
        o.getInt("age") shouldBe 1
        o.getString("expect") shouldBe "slot"
        o.getString("slot") shouldBe "time"
        o.getString("lang") shouldBe "de"
    }

    "an empty conversation has no focus" {
        JSONObject(BrainContext().toJson()).getInt("focus") shouldBe -1
    }
})
