package org.stypox.dicio.iris.nlu

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.assertions.throwables.shouldThrow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate

class AndroidRegexCompatibilityTest : StringSpec({
    "Java-only Unicode flags are rejected before they can reach Android" {
        shouldThrow<IllegalArgumentException> { nluRegex("(?U)word") }
    }
    "Unicode boundaries preserve German words without matching inside another word" {
        nluRegex("\\böffne\\b").containsMatchIn("öffne die Uhr") shouldBe true
        nluRegex("\\böffne\\b").containsMatchIn("geöffnet") shouldBe false
        Normalizer.normalize("sieben\u00a0Uhr") shouldBe "7 uhr"
    }
    "the actual corpus patterns are exported for the separate native ICU checker" {
        for (language in listOf("de","en")) {
            javaClass.classLoader!!.getResource("nlu/$language.tsv")!!.readText().lineSequence()
                .filter { it.isNotBlank() && !it.startsWith('#') }
                .forEach { IntentRouter.route(it.substringBefore('\t'),language,LocalDate.of(2026,11,2)) }
        }
        val cases=JSONArray()
        for ((pattern,text,wanted) in listOf(
            Triple("\\böffne\\b","öffne Wetter",true),Triple("\\böffne\\b","geöffnet",false),
            Triple("\\bsieben\\b","siebenundzwanzig",false),Triple("\\s+","\u00a0\u202f",true),
            Triple("\\b(?:köln|cologne)\\b","Wetter in Köln".lowercase(),true))) {
            val compiled=nluRegex(pattern)
            compiled.containsMatchIn(text) shouldBe wanted
            cases.put(JSONObject().put("pattern",compiled.pattern).put("text",text).put("find",wanted))
        }
        // Iris: include cloud-claim and confirmation gates independently of test-spec order.
        for (question in listOf("Wetter morgen in Paris", "Wie funktioniert ein Wecker?", "Erledigt.", "Hello")) {
            org.stypox.dicio.iris.lumo.LumoClaims.requiresTool(question)
            org.stypox.dicio.iris.lumo.LumoClaims.unsupportedCompletion(question)
        }
        for (id in listOf("alarm", "timer", "open", "media", "weather")) org.stypox.dicio.iris.lumo.LumoRouting.needsConfirmation(org.stypox.dicio.iris.lumo.LumoReply.Tool(id, "Wann ist mein nächster Wecker?"))
        val patterns=NluRegex.patterns()
        patterns.any { it.contains("(?U)") } shouldBe false
        val file=File(System.getProperty("iris.regex.report") ?: File(System.getProperty("java.io.tmpdir"), "iris-regex-report.json").path)
        file.parentFile.mkdirs()
        file.writeText(JSONObject().put("patterns",JSONArray(patterns)).put("cases",cases).toString())
    }
})
