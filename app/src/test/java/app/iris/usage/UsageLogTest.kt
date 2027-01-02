package app.iris.usage

import android.app.Application
import java.io.File
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.stypox.dicio.iris.provider.CloudProviderId

/** The sums per day and model. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class UsageLogTest {
    @get:Rule val folder = TemporaryFolder()
    private lateinit var file: File
    private val log get() = UsageLog(file)
    private val today = LocalDate.of(2026, 3, 1)
    private val one = Source(Use.ASSISTANT, CloudProviderId.VENICE, "model-one")
    private val two = one.copy(model = "model-two")
    private val research = two.copy(use = Use.RESEARCH)

    @Before fun setUp() { file = File(folder.root, "usage.json") }

    private fun took(tokens: Long) = Sums(1, tokens, 10, named = 0.5)

    @Test fun eachDayStandsForItself() {
        log.add(today.minusDays(1), one, took(100)); log.add(today, one, took(200)); log.add(today, one, took(300))
        assertEquals(listOf(one to Sums(2, 500, 20, 1.0)), log.period(today, 1).lines)
        assertEquals(Sums(3, 600, 30, 1.5), log.period(today, 30).total)
        assertEquals(Sums(), log.period(today.plusDays(1), 1).total)
    }

    @Test fun aModelChangedOnTheSameDayHasItsOwnSums() {
        log.add(today, one, took(100)); log.add(today, research, took(900)); log.add(today, two, took(200)); log.add(today, one, took(50))
        assertEquals(listOf(two, one, research), log.period(today, 1).lines.map { it.first })
        assertEquals(listOf(200L, 150L, 900L), log.period(today, 1).lines.map { it.second.input })
    }

    @Test fun thirtyDaysAreShownAndNinetyKept() {
        log.add(today.minusDays(90), one, took(1)); log.add(today.minusDays(89), one, took(2)); log.add(today.minusDays(30), one, took(4)); log.add(today.minusDays(29), one, took(8))
        log.add(today, one, took(16))
        assertEquals(24, log.period(today, 30).total.input)
        assertEquals(30, log.period(today, 1000).total.input)
        assertFalse("2025-12-01" in file.readText())
    }

    @Test fun whatIsOverGoesWithoutANewRequest() {
        log.add(today, one, took(1)); log.add(today.plusDays(50), one, took(2))
        assertTrue(log.tidy(today.plusDays(89))); assertEquals(3, log.period(today.plusDays(89), 1000).total.input)
        assertTrue(log.tidy(today.plusDays(90))); assertFalse("2026-03-01" in file.readText())
        assertFalse(log.tidy(today.plusDays(140))); assertFalse(file.exists())
    }

    /** From Tokyo to Los Angeles: what was counted "tomorrow" is not today's, and not lost either. */
    @Test fun aDayThatIsAheadAfterAFlightCounts() {
        log.add(today.plusDays(1), one, took(100)); log.add(today, one, took(5))
        assertEquals(5, log.period(today, 1).total.input)
        assertEquals(105, log.period(today, 30).total.input)
    }

    @Test fun theRestOfARequestIsNoRequestOfItsOwn() {
        log.add(today, one, took(100)); log.add(today, one, took(50).copy(requests = 0))
        assertEquals(Sums(1, 150, 20, 1.0), log.period(today, 1).total)
        // ticked after midnight: that day has nothing else
        log.add(today.plusDays(1), one, took(50).copy(requests = 0))
        assertEquals(1, log.period(today.plusDays(1), 1).total.requests)
    }

    @Test fun nobodyNamedAPrice() {
        log.add(today, one, Sums(1, 100, 10, noCost = 1))
        assertNull(log.period(today, 1).total.cost)
        log.add(today, one, Sums(1, 100, 10, listed = 0.25))
        assertEquals(0.25, log.period(today, 1).total.cost!!, 1e-9)
        // a model that costs nothing is not one whose price is unknown
        log.add(today, two, Sums(1, 100, 10))
        assertEquals(0.0, log.period(today, 1).lines.first { it.first == two }.second.cost!!, 0.0)
    }

    @Test fun aBrokenFileIsEmptyAndWrittenAnew() {
        for (broken in listOf("", "{", """{"yesterday":[]}""", """{"2026-03-01":7}""")) {
            file.writeText(broken)
            assertEquals(Period(), log.period(today, 30))
            log.add(today, one, took(1)); assertEquals(1, log.period(today, 1).total.requests)
        }
        log.clear(); assertEquals(Period(), log.period(today, 30)); assertFalse(file.exists())
    }
}
