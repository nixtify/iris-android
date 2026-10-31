package org.stypox.dicio.iris.agent

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain

class ParsersTest : StringSpec({
    "tool call with tags" {
        val p = ToolCallParser.parse("Moment.\n<tool_call>\n{\"name\":\"a\",\"arguments\":{\"x\":1}}\n</tool_call><|im_end|>")
        p.text shouldBe "Moment."
        p.calls.single().name shouldBe "a"
        p.calls.single().arguments.getInt("x") shouldBe 1
    }
    "bare json fallback and broken json" {
        ToolCallParser.parse("{\"name\":\"b\",\"arguments\":{}}").calls.single().name shouldBe "b"
        val bad = ToolCallParser.parse("<tool_call>{name: kaputt</tool_call>")
        bad.calls.size shouldBe 0
        bad.malformed shouldBe true
    }
    "unterminated tool call at max tokens" {
        ToolCallParser.parse("<tool_call>{\"name\":\"c\",\"arguments\":{}}").calls.single().name shouldBe "c"
    }
    "sentence splitter keeps decimals, abbreviations and ordinals together" {
        val s = SentenceSplitter()
        val out = s.push("Es hat 3.5 Grad, z. B. in Köln. Am 3. Mai ist Dr. Müller da! Ende") + listOfNotNull(s.flush())
        out shouldContainExactly listOf("Es hat 3.5 Grad, z. B. in Köln.", "Am 3. Mai ist Dr. Müller da!", "Ende")
    }
    "stream gate never leaks tool calls or partial tags" {
        val g = StreamGate()
        val out = StringBuilder()
        for (c in listOf("Ich schau", " nach. <to", "ol_ca", "ll>{\"name\":\"x\"}</tool_call>")) out.append(g.push(c))
        out.append(g.finish())
        out.toString() shouldBe "Ich schau nach. "
        val g2 = StreamGate()
        (g2.push("{\"na") + g2.push("me\":1}") + g2.finish()) shouldBe ""
    }
    "stream gate passes ordinary less-than text at finish" {
        val g = StreamGate()
        (g.push("2 < 3 ist wahr") + g.finish()) shouldBe "2 < 3 ist wahr"
    }
    "number guard" {
        NumberGuard.isConsistent("12 Grad", listOf("12,0 Grad")) shouldBe true
        NumberGuard.isConsistent("13 Grad", listOf("12 Grad")) shouldBe false
        NumberGuard.isConsistent("Hallo", listOf()) shouldBe true
    }
    "number guard understands German number words" {
        NumberGuard.numbers("Zwölf Grad und fünfundzwanzig Prozent") shouldBe setOf("12", "25")
        NumberGuard.numbers("einundzwanzig") shouldBe setOf("21")
        NumberGuard.numbers("Wind 4, sieben bis neun") shouldBe setOf("4", "7", "9")
        NumberGuard.isConsistent("Es sind zwölf Grad.", listOf("Köln: 12 Grad")) shouldBe true
        NumberGuard.isConsistent("Es sind fünfundzwanzig Grad.", listOf("Köln: 12 Grad")) shouldBe false
        NumberGuard.isConsistent("Es sind zwölf Grad.", listOf("Köln: zwölf Grad")) shouldBe true
        NumberGuard.isConsistent("Ein Tag wie jeder andere.", listOf("Köln: 12 Grad")) shouldBe true
    }
    "chat templates" {
        val m = listOf(ChatMessage(Role.SYSTEM, "S"), ChatMessage(Role.USER, "U"))
        ChatTemplate.CHATML.format(m) shouldBe "<|im_start|>system\nS<|im_end|>\n<|im_start|>user\nU<|im_end|>\n<|im_start|>assistant\n"
        ChatTemplate.GEMMA.format(m) shouldContain "<start_of_turn>user\nS\n\nU<end_of_turn>"
        ChatTemplate.CHATML.clean("Hi<|im_end|>blah") shouldBe "Hi"
    }
})
