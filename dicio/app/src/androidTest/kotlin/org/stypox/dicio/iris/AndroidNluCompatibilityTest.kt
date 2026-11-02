package org.stypox.dicio.iris

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import org.stypox.dicio.iris.nlu.IntentRouter
import java.time.LocalDate

/** Runs the golden commands using the real Android ICU regex implementation. */
class AndroidNluCompatibilityTest {
    @Test fun goldenCorpusRunsOnAndroid() {
        val assets = InstrumentationRegistry.getInstrumentation().context.assets
        var count = 0
        for (language in listOf("de", "en")) assets.open("nlu/$language.tsv").bufferedReader().useLines { lines ->
            lines.filter { it.isNotBlank() && !it.startsWith('#') }.forEach { line ->
                val cells = line.split('\t')
                val routed = IntentRouter.route(cells[0], language, LocalDate.of(2026, 11, 2))
                assertEquals(cells[0], cells.drop(1), listOf(
                    routed?.kind?.name ?: "UNKNOWN", routed?.place ?: "-",
                    routed?.date?.date?.toString() ?: "-", routed?.date?.period?.name ?: "-",
                    routed?.time?.toString() ?: "-", routed?.duration?.seconds?.toString() ?: "-",
                    routed?.clarification?.name ?: "-"))
                count++
            }
        }
        org.junit.Assert.assertTrue("Full bilingual corpus", count >= 400)
    }
}
