package app.iris

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import java.io.File
import org.stypox.dicio.iris.nlu.IntentClassifier

class IntentClassifierTest : StringSpec({
    val model = File("src/main/assets/nlu/intent-model.txt").useLines { IntentClassifier.parse(it) }

    "the model file loads" { model shouldNotBe null }

    "the app computes the same answers as the trainer (parity)" {
        val lines = File("src/test/resources/nlu/parity.tsv").readLines().filter { it.contains('\t') }
        (lines.size >= 20) shouldBe true
        for (line in lines) {
            val (text, label, p) = line.split('\t')
            val got = model!!.predict(text)
            got?.label shouldBe label
            (Math.abs(got!!.probability - p.toFloat()) < 0.002f) shouldBe true
        }
    }

    "typical sentences land on the right intent" {
        model!!.predict("wie wird das wetter morgen in berlin")?.label shouldBe "weather"
        model.predict("what is my next lesson")?.label shouldBe "school_next_lesson"
        model.predict("taschenlampe an")?.label shouldBe "flashlight_on"
    }

    "garbage never becomes an action: no answer, a weak one, or the none class" {
        for (g in listOf("xqzv jklw", "kfjdh sldkfj", "lorem ipsum dolor")) {
            val p = model!!.predict(g)
            (p == null || p.label == "none" || p.probability < 0.5f) shouldBe true
        }
    }
})
