package org.stypox.dicio.iris.provider

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldEndWith
import io.kotest.matchers.string.shouldNotContain

/** What the research AI and Lumo's web chat receive, and how their answers are read (through the core). */
class ResearchPromptTest : StringSpec({
    "the research AI gets only an answer instruction and the bare question" {
        val p = uniffi.iris_ffi.researchPrompt("de", "Wer war der 17. Präsident der USA?")
        p shouldEndWith "Frage: Wer war der 17. Präsident der USA?"
        p shouldNotContain "Iris"; p shouldNotContain "JSON"; p shouldNotContain "IRIS_REQUEST_ID"
    }

    "Lumo's chat gets a plain request with no protocol, and the memory only when given" {
        val first = uniffi.iris_ffi.researchChat("de", "Ich fühle mich heute kacke.", "name: Alex")
        first shouldContain "name: Alex"; first shouldEndWith "Ich fühle mich heute kacke."
        first shouldNotContain "Iris"; first shouldNotContain "JSON"
        uniffi.iris_ffi.researchChat("de", "Und jetzt?", "") shouldNotContain "Hintergrund"
    }

    "answers read as prose: no Markdown, lists, links or introduction" {
        uniffi.iris_ffi.researchClean("Hier ist die Antwort:\n- **Andrew Johnson** war der 17. Präsident [1]\n- Mehr bei [Wikipedia](https://de.wikipedia.org).") shouldBe
            "Andrew Johnson war der 17. Präsident. Mehr bei Wikipedia."
        uniffi.iris_ffi.researchClean("```\n```") shouldBe null
    }
})
