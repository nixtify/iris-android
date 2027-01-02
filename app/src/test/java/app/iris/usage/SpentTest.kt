package app.iris.usage

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import org.json.JSONObject

/** What is read from an answer: a number nobody named stays unknown and is never 0. */
class SpentTest : StringSpec({
    "a result of the core" {
        val all = """{"rounds":3,"input":9000,"output":120,"cached":4000,"cost_usd":0.002,"unknown_rounds":1,"parts":{"character":300,"tools":8000,"memory":0}}"""
        Spent.ofTurn(JSONObject(all)) shouldBe Spent(3, 9_000, 120, 4_000, 0.002, 1, mapOf(Part.CHARACTER to 300, Part.TOOLS to 8_000))
        Spent.ofTurn(JSONObject("""{"rounds":1,"unknown_rounds":1}""")) shouldBe Spent(1, unknownRounds = 1)
        // the phone answered
        Spent.ofTurn(JSONObject("""{"rounds":0,"unknown_rounds":0}""")) shouldBe null
    }

    "an answer the app asked for itself" {
        val usage = """"usage":{"prompt_tokens":700,"completion_tokens":40,"prompt_tokens_details":{"cached_tokens":100}}"""
        Spent.ofAnswer("""{$usage,"cost":{"usd":0.0004,"diem":0}}""") shouldBe Spent(1, 700, 40, 100, 0.0004)
        Spent.ofAnswer("""{$usage,"cost":{"usd":0.0004,"diem":0.2}}""") shouldBe Spent(1, 700, 40, 100, null)
        Spent.ofAnswer("""{"usage":{"prompt_tokens":700,"completion_tokens":40,"prompt_tokens_details":null,"cost":0.001}}""") shouldBe Spent(1, 700, 40, null, 0.001)
        Spent.ofAnswer("data: {\"choices\":[]}\n\ndata: {$usage}\n\ndata: [DONE]\n\n") shouldBe Spent(1, 700, 40, 100)
        for (nothing in listOf(null, "", "<html>", "{}", """{"usage":null}""", """{"usage":{"total_tokens":9}}""")) Spent.ofAnswer(nothing) shouldBe Spent(1, unknownRounds = 1)
    }

    "the list price" {
        // 10,000 tokens at 0.04 dollars a million are 0.0004 dollars, and 1,000 at 0.30 are 0.0003
        val price = ModelPrice(0.04, 0.3)
        price.of(Spent(1, 10_000, 1_000))!!.let { Math.round(it * 1e9) } shouldBe 700_000
        ModelPrice(0.04, 0.3, 0.01).of(Spent(1, 10_000, 1_000, cached = 10_000))!!.let { Math.round(it * 1e9) } shouldBe 400_000
        price.of(Spent(1, 10_000, 1_000, cached = 10_000)) shouldBe price.of(Spent(1, 10_000, 1_000))
        price.of(Spent(1, unknownRounds = 1)) shouldBe null
    }
})
