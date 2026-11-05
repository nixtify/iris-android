package app.iris

import io.kotest.core.spec.style.StringSpec
import java.io.File
import java.time.LocalDate
import org.stypox.dicio.iris.nlu.IntentClassifier
import org.stypox.dicio.iris.nlu.IntentRouter
import org.stypox.dicio.iris.untis.UntisCommands

/** Measures the network against the keyword rules on this computer's JVM (not on a phone). Writes build/nlu-bench.txt; asserts nothing about speed. */
class NluBenchmarkTest : StringSpec({
    "benchmark: load, memory and per sentence time, network versus rules" {
        val modelFile = File("src/main/assets/nlu/intent-model.txt")
        val sentences = listOf("../nlu/data/blind2.tsv", "../nlu/data/test.tsv").flatMap { p -> File(p).readLines().filter { it.contains('\t') }.map { it.substringAfter('\t') } }
        val today = LocalDate.of(2026, 11, 5)
        fun median(l: List<Long>) = l.sorted()[l.size / 2]
        fun p95(l: List<Long>) = l.sorted()[(l.size * 95) / 100]

        val rt = Runtime.getRuntime()
        System.gc(); Thread.sleep(200); val before = rt.totalMemory() - rt.freeMemory()
        val loads = (1..5).map { val t0 = System.nanoTime(); modelFile.useLines { IntentClassifier.parse(it) }; (System.nanoTime() - t0) / 1_000_000 }
        val keep = modelFile.useLines { IntentClassifier.parse(it) }!!
        System.gc(); Thread.sleep(200); val after = rt.totalMemory() - rt.freeMemory()

        repeat(3) { sentences.forEach { keep.predict(it) } } // JIT warm-up
        val net = ArrayList<Long>(); repeat(5) { sentences.forEach { s -> val t0 = System.nanoTime(); keep.predict(s); net.add((System.nanoTime() - t0) / 1000) } }

        fun rules(s: String) {
            UntisCommands.parse(s, today); org.stypox.dicio.iris.nlu.IntentRouter.route(s, "en", today); org.stypox.dicio.iris.nlu.IntentRouter.route(s, "de", today)
            app.iris.skills.TrackerCommands.parse(s, "en", today); org.stypox.dicio.iris.device.SystemCommands.parse(s, "en")
            org.stypox.dicio.iris.actions.ExtraCommandParser.parse(s, "en"); app.iris.skills.SongCommands.matches(s, "en"); app.iris.skills.TaskCommands.read(s, today)
        }
        repeat(3) { sentences.forEach { rules(it) } }
        val old = ArrayList<Long>(); repeat(5) { sentences.forEach { s -> val t0 = System.nanoTime(); rules(s); old.add((System.nanoTime() - t0) / 1000) } }

        val out = """
            model file: ${modelFile.length() / 1024} KB
            load time (ms, 5 loads, first is cold): $loads
            heap held by the loaded model: ${(after - before) / 1024} KB (rough, JVM)
            sentences: ${sentences.size}
            network per sentence (microseconds): median ${median(net)}, p95 ${p95(net)}
            keyword rules per sentence, all parsers run (microseconds): median ${median(old)}, p95 ${p95(old)}
        """.trimIndent()
        File("build/nlu-bench.txt").writeText(out + "\n")
    }
})
