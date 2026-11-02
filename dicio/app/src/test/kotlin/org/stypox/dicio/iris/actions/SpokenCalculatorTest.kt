package org.stypox.dicio.iris.actions

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import java.util.Locale

class SpokenCalculatorTest : StringSpec({
    mapOf("zwei plus drei mal vier" to "14", "(2 + 3) * 4" to "20", "minus fünf plus zwei" to "-3",
        "Wurzel aus neun" to "3", "zwei hoch drei" to "8", "20 Prozent von 80" to "16", "2,5 plus 1,5" to "4",
        "zwei komma fünf plus eins" to "3,5").forEach { (input,wanted) ->
        "German arithmetic $input" { SpokenCalculator.calculate(input, Locale.GERMAN)?.number shouldBe wanted }
    }
    mapOf("two plus three times four" to "14", "square root of nine" to "3", "20 percent of 80" to "16", "2.5 plus 1.5" to "4").forEach { (input,wanted) ->
        "English arithmetic $input" { SpokenCalculator.calculate(input, Locale.ENGLISH)?.number shouldBe wanted }
    }
    listOf("2 unbekannt 3", "3 geteilt durch 0", "Wurzel aus -1", "2(3+4)", "2 3", "2 plus", "2 ^ 10000", "x + 1").forEach { input ->
        "invalid arithmetic $input cannot become guessed addition" { SpokenCalculator.calculate(input, Locale.GERMAN) shouldBe null }
    }
    "a failed legacy calculation cannot be restyled as a successful result" {
        org.stypox.dicio.iris.classic.OutputMapper.map(org.stypox.dicio.skills.calculator.CalculatorOutput(null,"","")) shouldBe null
    }
    "rounding is marked" { SpokenCalculator.calculate("1 / 3",Locale.GERMAN)!!.rounded shouldBe true }
    "all search engines encode query as data" { SearchProvider.entries.forEach { java.net.URI(it.url("a & b?# Köln")).scheme shouldBe "https" } }
    "web pages reject executable schemes and userinfo" {
        WebAddress.parse("example.org/path?q=test") shouldBe "https://example.org/path?q=test"
        listOf("javascript:alert(1)","file:///etc/passwd","intent://test","https://user:pass@example.org","hello world").forEach { WebAddress.parse(it) shouldBe null }
    }
})
