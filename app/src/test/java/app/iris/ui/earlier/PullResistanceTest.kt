package app.iris.ui.earlier

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.floats.plusOrMinus
import io.kotest.matchers.floats.shouldBeLessThan
import io.kotest.matchers.shouldBe

class PullResistanceTest : StringSpec({
    val pull = PullResistance(120f, 72f)

    "the chat follows less and less and never further than its most" {
        pull.shift(0f) shouldBe 0f
        pull.shift(120f) shouldBe (75.85f plusOrMinus .01f)
        val steps = (0..20).map { pull.shift(it * 50f) }
        steps.zipWithNext().forEach { (near, far) -> (far >= near) shouldBe true }
        steps.zipWithNext { a, b -> b - a }.zipWithNext().forEach { (before, after) -> (after <= before) shouldBe true }
        pull.shift(1_000f) shouldBeLessThan 120.001f
    }
    "the circle is full at 72, which a finger reaches after about 110" {
        pull.threshold shouldBe (109.95f plusOrMinus .01f)
        pull.shift(pull.threshold) shouldBe (72f plusOrMinus .001f)
        pull.share(pull.threshold) shouldBe 1f
        pull.share(pull.threshold - .1f) shouldBeLessThan 1f
        pull.share(500f) shouldBe 1f
    }
    "a pull that is caught on its way back goes on from there" {
        listOf(0f, 1f, 50f, 109f, 300f).forEach { pull.finger(pull.shift(it)) shouldBe (it plusOrMinus .1f) }
    }
})
