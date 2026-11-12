package app.iris.brain

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import java.io.File

/** The app must tokenise exactly like the trainer, otherwise the network sees different input than it was trained on. */
class TokenizerGoldenTest : StringSpec({
    val tok = File("src/main/assets/brain/pieces.tsv").useLines { Tokenizer.parse(it) }
    val rows = File("src/test/resources/brain/golden.tsv").readLines().filter { it.isNotBlank() }.map { it.split('\t') }
    for ((i, r) in rows.withIndex()) {
        "golden $i: ${r[1]}" {
            val ctx = BrainContext.parse(r[0])
            val c = tok.encode(ctx.compose()).take(BrainModel.MAX_CTX); val u = tok.encode(r[1]).take(BrainModel.MAX_UTT)
            val ids = listOf(0) + c + listOf(2, 2) + u + listOf(2)
            ids.joinToString(" ") shouldBe r[2]
            (1 + c.size + 2).toString() shouldBe r[3]
        }
    }
})
