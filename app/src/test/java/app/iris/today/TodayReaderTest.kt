package app.iris.today

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.iris.capabilities.Capabilities
import app.iris.capabilities.ExampleCapability
import app.iris.capabilities.HostArgs
import app.iris.capabilities.HostResult
import app.iris.capabilities.HostResult.Code
import app.iris.skills.StoredLogin
import app.iris.skills.StoredLogin.Companion.anotherLogin
import app.iris.today.Reading.Why
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** When what is read, and what stands there meanwhile. The clock is the test's; it is 07:00 on an invented Wednesday. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class TodayReaderTest {
    private val berlin = ZoneId.of("Europe/Berlin")
    private val wednesday = LocalDate.of(2027, 1, 13)
    private val prefs = ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("example-school", Context.MODE_PRIVATE)
    private val login = StoredLogin(prefs)
    private val asked = mutableListOf<String>()
    private val answers = mutableMapOf<String, suspend () -> HostResult>()
    private val changed = Part.entries.associateWith { MutableSharedFlow<Unit>() }
    private var timers = listOf<DayEntry>()
    private var phoneFails = false

    private fun ok(json: String) = HostResult.Ok(JSONObject(json))
    private fun lessons(vararg rows: String) = ok("""{"days":[{"date":"$wednesday","lessons":[${rows.joinToString()}]}]}""")
    private fun lesson(subject: String, start: String, end: String, state: String = "regular") = """{"start":"$start","end":"$end","subject":"$subject","room":"B12","teacher":"","state":"$state"}"""
    private fun at(time: String, day: LocalDate = wednesday): Instant = Instant.from(java.time.LocalDateTime.parse("${day}T$time").atZone(berlin))

    private inner class Stage(private val test: TestScope) {
        val clock = object : Clock() {
            override fun getZone() = berlin
            override fun withZone(zone: ZoneId) = throw UnsupportedOperationException()
            override fun instant(): Instant = at("07:00").plusMillis(test.testScheduler.currentTime)
        }
        val pace = Pace(30.minutes, { login }) { test.testScheduler.currentTime }
        private val phone = object : DayPhone {
            override fun own(part: Part) = when (part) { Part.TIMERS -> if (phoneFails) error("the database is gone") else timers; Part.REMINDERS, Part.ALARM -> emptyList(); else -> null }
            override fun weather(locale: Locale) = if (phoneFails) error("no weather") else DayWeather(null, null)
            override fun changes(part: Part): Flow<Unit> = changed.getValue(part)
            override val weatherChanges = MutableSharedFlow<Unit>()
            override val clockChanges = MutableSharedFlow<Unit>()
            override fun pace(part: Part) = pace.takeIf { part == Part.LESSONS || part == Part.HOMEWORK }
        }
        private val capabilities = Capabilities(Lookup.entries.map { lookup ->
            ExampleCapability(lookup.action, limit = 5.seconds, endsWithTurn = true) { args: HostArgs ->
                asked += "${lookup.action} ${args.date("date")} ${args.int("days", 1)}"
                answers[lookup.action]?.invoke() ?: HostResult.Failed(Code.UNAVAILABLE)
            }
        }.toSet())
        val reader = TodayReader({ capabilities }, phone, clock, test.backgroundScope, { Locale.GERMAN })
        /** Capabilities run on their own threads; wait until they are through. */
        fun settle() = repeat(20) { test.runCurrent(); Thread.sleep(5) }
        fun look(): Job = test.backgroundScope.launch { reader.follow() }.also { repeat(3) { settle() } }
        operator fun get(part: Part) = reader.today.value[part]
    }

    private fun stage(test: suspend TestScope.(Stage) -> Unit) = runTest { test(Stage(this)) }
    private fun schoolAsked() = asked.count { it.startsWith("school.timetable") }
    private fun homeworkAsked() = asked.count { it.startsWith("school.homework") }
    private fun homework(vararg rows: String) = ok("""{"homework":[${rows.joinToString()}]}""")

    @Test fun nothingSetUpAsksNobodyTwiceAndSaysSo() = stage { day ->
        day.look()
        assertEquals(List(4) { Reading.NotSetUp }, Lookup.entries.map { day[it.part] })
        assertEquals("today and tomorrow, tasks from before, and the school a week ahead", setOf("school.timetable $wednesday 7", "school.homework null 6", "calendar.show $wednesday 2", "task.show ${wednesday.minusDays(90)} 92"), asked.toSet())
    }

    @Test fun whatTheLookupsSayBecomesEntries() = stage { day ->
        answers["school.timetable"] = { lessons(lesson("Mathe", "08:00", "09:30", "cancelled"), lesson("Deutsch", "09:45", "11:15", "exam")) }
        answers["calendar.show"] = { ok("""{"events":[
            {"date":"2027-01-12","all_day":true,"start":null,"end":null,"title":"Klassenfahrt","end_date":"2027-01-14"},
            {"date":"$wednesday","all_day":false,"start":"15:00","end":"15:00","title":"Paket"},
            {"date":"$wednesday","all_day":false,"start":"20:00","end":"01:00","title":"Lange Nacht","end_date":"2027-01-14"}]}""") }
        answers["task.show"] = { ok("""{"tasks":[{"title":"Buch abgeben","due":"$wednesday","done":false},{"title":"Irgendwann","due":null,"done":false}]}""") }
        day.look()
        assertEquals(listOf(DayEntry(Part.LESSONS, "Mathe", Time.At(at("08:00"), at("09:30")), Mark.CANCELLED, "B12"), DayEntry(Part.LESSONS, "Deutsch", Time.At(at("09:45"), at("11:15")), Mark.EXAM, "B12")), day[Part.LESSONS].entries)
        assertEquals(listOf(Time.On(wednesday.minusDays(1), wednesday.plusDays(1)), Time.At(at("15:00")), Time.At(at("20:00"), at("01:00", wednesday.plusDays(1)))), day[Part.EVENTS].entries.map { it.time })
        assertEquals("a task for some day is not one for today", listOf(DayEntry(Part.TASKS, "Buch abgeben", Time.On(wednesday))), day[Part.TASKS].entries)
    }

    @Test fun whatCannotBeReadIsNotCalledEmpty() = stage { day ->
        answers["school.timetable"] = { HostResult.Failed(Code.FAILED) }
        answers["calendar.show"] = { HostResult.Failed(Code.DENIED) }
        answers["task.show"] = { HostResult.Failed(Code.DENIED) }
        day.look()
        assertEquals(Reading.Unreadable(Why.NOT_REACHED), day[Part.LESSONS])
        assertEquals("nobody gave the permission, so nobody misses it", Reading.NotSetUp, day[Part.EVENTS])
        assertEquals(Reading.Unreadable(Why.NO_ACCESS), day[Part.TASKS])
    }

    @Test fun homeworkAndAnExamWithoutATimeBecomeEntries() = stage { day ->
        answers["school.timetable"] = { ok("""{"days":[{"date":"$wednesday","lessons":[],"exams":[{"subject":"Physik","kind":"Test","room":"B2"},{"subject":"","kind":"Sprachprüfung","room":""}]}]}""") }
        answers["school.homework"] = { homework(
            """{"due":"2027-01-14","subject":"Englisch","text":"Vokabeln Unit 4","done":false}""", """{"due":"2027-01-14","subject":"Mathe","text":"Seite 12","done":true}""",
            """{"due":null,"subject":"Kunst","text":"Farben","done":false}""", """{"due":"2027-01-15","subject":"","text":"Buch mitbringen","done":false}""",
        ) }
        day.look()
        assertEquals(listOf(DayEntry(Part.LESSONS, "Physik", Time.On(wednesday), Mark.EXAM, "B2"), DayEntry(Part.LESSONS, "Sprachprüfung", Time.On(wednesday), Mark.EXAM)), day[Part.LESSONS].entries)
        assertEquals("what is done or for no day does not count", listOf("Englisch: Vokabeln Unit 4" to Time.On(wednesday.plusDays(1)), "Buch mitbringen" to Time.On(wednesday.plusDays(2))), day[Part.HOMEWORK].entries.map { it.title to it.time })
    }

    @Test fun aSchoolThatDoesNotShareHomeworkIsNoLoginToCheck() = stage { day ->
        answers["school.timetable"] = { lessons() }
        answers["school.homework"] = { HostResult.Failed(Code.DENIED) }
        day.look()
        assertEquals(Reading.Unreadable(Why.NOT_SHARED), day[Part.HOMEWORK])
        advanceTimeBy(29.minutes); day.settle(); assertEquals("nor is it asked more often for that", 1, homeworkAsked())
    }

    @Test fun aRefusedLoginIsNotTriedAgainForTheHomework() = stage { day ->
        answers["school.timetable"] = { login.heard(refused = true, login.version); HostResult.Failed(Code.DENIED) }
        day.look()
        assertEquals(1 to 0, schoolAsked() to homeworkAsked())
        assertEquals(List(2) { Reading.Unreadable(Why.NO_ACCESS) }, listOf(day[Part.LESSONS], day[Part.HOMEWORK]))
    }

    @Test fun againIsNowAndNotInTwoMinutes() = stage { day ->
        answers["school.timetable"] = { HostResult.Failed(Code.FAILED) }
        val seen = mutableListOf<DayNow?>()
        backgroundScope.launch { day.reader.now.collect { seen += it } }
        day.look()
        fun asking() = seen.last()!!.asking
        answers["school.timetable"] = { delay(100); lessons(lesson("Mathe", "08:00", "09:30")) }
        backgroundScope.launch { day.reader.retry(Part.HOMEWORK) }; runCurrent()
        assertEquals("it says so", setOf(Part.HOMEWORK), asking())
        backgroundScope.launch { day.reader.retry(Part.LESSONS) }
        Thread.sleep(300); day.settle()
        assertEquals("a second tap meanwhile is the same question", 2 to 2, schoolAsked() to homeworkAsked())
        assertEquals(emptySet<Part>(), asking())
        assertEquals("Mathe", day[Part.LESSONS].entries.single().title)
        phoneFails = true; changed.getValue(Part.TIMERS).emit(Unit); day.settle()
        phoneFails = false; day.reader.retry(Part.TIMERS); day.settle()
        assertTrue("also what lies on the phone", day[Part.TIMERS] is Reading.Known)
        assertEquals(emptySet<Part>(), asking())
    }

    private fun DayNow.open(part: Part) = whole.sections.firstNotNullOfOrNull { it.open[part] }

    @Test fun aTapOnTheTimetableIsNotLostWhileTheHomeworkIsRead() = stage { day ->
        answers["school.timetable"] = { HostResult.Failed(Code.FAILED) }
        answers["school.homework"] = { delay(400); homework() }
        backgroundScope.launch { day.reader.follow() }
        while (homeworkAsked() == 0) { runCurrent(); Thread.sleep(5) }
        answers["school.timetable"] = { lessons(lesson("Mathe", "08:00", "09:30")) }
        day.reader.retry(Part.LESSONS); Thread.sleep(600); repeat(3) { day.settle() }
        assertEquals("Mathe", day[Part.LESSONS].entries.single().title)
        assertEquals("only what was wanted", 2 to 1, schoolAsked() to homeworkAsked())
    }

    @Test fun homeworkThatCannotBeReadDoesNotBringTheSchoolMoreQuestions() = stage { day ->
        answers["school.timetable"] = { lessons() }
        answers["school.homework"] = { HostResult.Failed(Code.FAILED) }
        day.look()
        repeat(29) { advanceTimeBy(1.minutes); day.settle() }
        assertEquals(1 to 1, schoolAsked() to homeworkAsked())
        day.reader.retry(Part.HOMEWORK); repeat(3) { day.settle() }
        assertEquals("the user may", 1 to 2, schoolAsked() to homeworkAsked())
        advanceTimeBy(1.minutes + 1.seconds); repeat(3) { day.settle() }
        assertEquals("and the next half hour stays where it was", 2 to 3, schoolAsked() to homeworkAsked())
    }

    @Test fun tappingWithoutANetworkDoesNotPutOffTheNextQuestion() = stage { day ->
        answers["school.timetable"] = { HostResult.Failed(Code.FAILED) }
        day.look()
        repeat(4) { day.reader.retry(Part.LESSONS); repeat(3) { day.settle() } }
        assertEquals(5, schoolAsked())
        advanceTimeBy(2.minutes + 1.seconds); repeat(3) { day.settle() }
        assertEquals("after two minutes as without the taps", 6, schoolAsked())
        advanceTimeBy(3.minutes); day.settle(); assertEquals(6, schoolAsked())
        advanceTimeBy(1.minutes + 1.seconds); repeat(3) { day.settle() }
        assertEquals("and then after four", 7, schoolAsked())
    }

    /** A school may refuse a week that reaches past the end of its year. */
    @Test fun aWeekThatIsRefusedBecomesTwoDays() = stage { day ->
        answers["school.timetable"] = { if (asked.last { it.startsWith("school.timetable") }.endsWith(" 7")) HostResult.Failed(Code.DENIED) else lessons(lesson("Mathe", "08:00", "09:30")) }
        day.look()
        assertEquals(listOf("school.timetable $wednesday 7", "school.timetable $wednesday 2"), asked.filter { it.startsWith("school.timetable") })
        assertEquals("Mathe", (day[Part.LESSONS] as Reading.Known).entries.single().title)
    }

    @Test fun theLastTimetableStaysWhenTheSchoolIsOutOfReach() = stage { day ->
        answers["school.timetable"] = { lessons(lesson("Mathe", "08:00", "09:30")) }
        day.look()
        val known = day[Part.LESSONS] as Reading.Known
        answers["school.timetable"] = { HostResult.Failed(Code.FAILED) }
        repeat(2) {
            advanceTimeBy(30.minutes + 1.seconds); day.settle()
            assertEquals("also after the second time", Reading.Unreadable(Why.NOT_REACHED, known), day[Part.LESSONS])
        }
        assertEquals(at("07:00"), known.asOf)
    }

    @Test fun theSchoolIsAskedEveryHalfHourAndOnlyWhileSomeoneLooks() = stage { day ->
        answers["school.timetable"] = { lessons() }
        val looking = day.look()
        assertEquals(1, schoolAsked())
        advanceTimeBy(29.minutes); day.settle(); assertEquals(1, schoolAsked())
        advanceTimeBy(1.minutes + 1.seconds); day.settle(); assertEquals(2, schoolAsked())
        looking.cancel(); advanceTimeBy(10.minutes); day.settle()
        day.look().cancel(); assertEquals("back after ten minutes", 2, schoolAsked())
        advanceTimeBy(5.hours); day.settle(); assertEquals("nobody looked", 2, schoolAsked())
        day.look(); assertEquals(3, schoolAsked())
    }

    @Test fun aSchoolOutOfReachIsAskedAgainAfterTwoMinutes() = stage { day ->
        answers["school.timetable"] = { HostResult.Failed(Code.FAILED) }
        val looking = day.look()
        advanceTimeBy(1.minutes); day.settle(); assertEquals(1, schoolAsked())
        looking.cancel(); advanceTimeBy(4.minutes); day.settle(); assertEquals("nobody looked", 1, schoolAsked())
        answers["school.timetable"] = { lessons(lesson("Mathe", "08:00", "09:30")) }
        day.look()
        assertEquals("Mathe", (day[Part.LESSONS] as Reading.Known).entries.single().title)
        advanceTimeBy(29.minutes); day.settle(); assertEquals("and then every half hour again", 2, schoolAsked())
    }

    /** Every question is a login. A school that lets nobody read must not get one every two minutes. */
    @Test fun aSchoolThatNeverAnswersIsAskedLessAndLess() = stage { day ->
        answers["school.timetable"] = { HostResult.Failed(Code.FAILED) }
        day.look()
        val times = mutableListOf(0)
        for (minute in 1..120) { advanceTimeBy(1.minutes); day.settle(); if (schoolAsked() > times.size) times += minute }
        assertEquals("after 2, 4, 8, 16 and then 30 minutes", listOf(0, 2, 6, 14, 30, 60, 90, 120), times)
        answers["school.timetable"] = { lessons() }
        advanceTimeBy(30.minutes); day.settle()
        answers["school.timetable"] = { HostResult.Failed(Code.FAILED) }
        advanceTimeBy(30.minutes); day.settle(); val before = schoolAsked()
        advanceTimeBy(2.minutes + 1.seconds); day.settle()
        assertEquals("an answer begins anew", before + 1, schoolAsked())
    }

    @Test fun whatFailsOnThePhoneIsNamedAndTheRestGoesOn() = stage { day ->
        timers = listOf(DayEntry(Part.TIMERS, "Nudeln", Time.At(at("07:10"))))
        val looking = day.look()
        val known = day[Part.TIMERS] as Reading.Known
        phoneFails = true
        // an answer in a shape that nobody expects
        answers["calendar.show"] = { ok("""{"events":[{"date":"kein Tag"}]}""") }
        changed.getValue(Part.TIMERS).emit(Unit); changed.getValue(Part.EVENTS).emit(Unit); day.settle()
        assertEquals(Reading.Unreadable(Why.NOT_REACHED, known), day[Part.TIMERS])
        assertEquals(Reading.Unreadable(Why.NOT_REACHED), day[Part.EVENTS])
        looking.cancel()
        val fresh = Stage(this); val seen = mutableListOf<DayNow?>()
        backgroundScope.launch { fresh.reader.now.collect { seen += it } }
        fresh.look()
        assertEquals("the day appears all the same", setOf(Part.TIMERS, Part.EVENTS), seen.last()!!.next.unreadable.keys)
        phoneFails = false
        changed.getValue(Part.TIMERS).emit(Unit); fresh.settle()
        assertEquals("Nudeln", fresh[Part.TIMERS].entries.single().title)
    }

    @Test fun anOldPlanIsNoFreeDayWhileTheSchoolAnswers() = stage { day ->
        answers["calendar.show"] = { ok("""{"events":[]}""") }
        answers["school.timetable"] = { lessons(lesson("Mathe", "08:00", "09:30")) }
        val seen = mutableListOf<DayNow?>()
        backgroundScope.launch { day.reader.now.collect { seen += it } }
        day.look().cancel()
        advanceTimeBy(48.hours); day.settle()
        answers["school.timetable"] = { delay(60_000); lessons() }
        day.look()
        assertEquals(wednesday.plusDays(2), seen.last()!!.date)
        assertEquals(false, seen.last()!!.next.free)
        assertEquals("the whole day says so", Reading.Loading, seen.last()!!.open(Part.LESSONS))
    }

    @Test fun aRefusedLoginIsNotTriedAgainUntilItIsAnotherOne() = stage { day ->
        // what the service does when the school's server refuses
        answers["school.timetable"] = { login.heard(refused = true, login.version); HostResult.Failed(Code.DENIED) }
        val looking = day.look()
        advanceTimeBy(5.hours); day.settle()
        assertEquals(1, schoolAsked())
        assertEquals(Reading.Unreadable(Why.NO_ACCESS), day[Part.LESSONS])
        looking.cancel()
        // the app started again: the memory is gone, what is stored is not
        val later = Stage(this); val lookingLater = later.look()
        assertEquals(1, schoolAsked())
        assertEquals(Reading.Unreadable(Why.NO_ACCESS), later[Part.LESSONS])
        lookingLater.cancel()

        prefs.edit().anotherLogin(prefs).commit()
        answers["school.timetable"] = { lessons() }
        day.look()
        assertEquals("another login may be tried at once", 2, schoolAsked())
        assertTrue(day[Part.LESSONS] is Reading.Known)
    }

    @Test fun aRefusalThatComesLateDoesNotStopTheNewLogin() {
        val old = login.version
        prefs.edit().anotherLogin(prefs).commit()
        login.heard(refused = true, old)
        assertEquals(false, login.refused)
    }

    @Test fun aQuestionToTheSchoolIsFinishedWhenTheUserLeaves() = stage { day ->
        var arrived = false
        answers["school.timetable"] = { arrived = true; delay(200); lessons(lesson("Mathe", "08:00", "09:30")) }
        val looking = backgroundScope.launch { day.reader.follow() }
        while (!arrived) { runCurrent(); Thread.sleep(5) }
        looking.cancel()
        Thread.sleep(400); day.settle()
        assertEquals("Mathe", day[Part.LESSONS].entries.single().title)
    }

    @Test fun aSlowSchoolHoldsUpNobody() = stage { day ->
        answers["school.timetable"] = { delay(60_000); lessons() }
        answers["calendar.show"] = { ok("""{"events":[]}""") }
        day.look()
        assertEquals(Reading.Loading, day[Part.LESSONS])
        assertEquals(emptyList<DayEntry>(), (day[Part.EVENTS] as Reading.Known).entries)
    }

    @Test fun aChangeOnThePhoneIsReadAtOnce() = stage { day ->
        day.look()
        timers = listOf(DayEntry(Part.TIMERS, "Nudeln", Time.At(at("07:10"))))
        changed.getValue(Part.TIMERS).emit(Unit); day.settle()
        assertEquals("Nudeln", day[Part.TIMERS].entries.single().title)
        changed.getValue(Part.EVENTS).emit(Unit); day.settle()
        assertEquals(2, asked.count { it.startsWith("calendar") })
        assertEquals(1, schoolAsked())
    }

    @Test fun theDayAppearsOnceAndMovesOnByItself() = stage { day ->
        val seen = mutableListOf<DayNow?>()
        backgroundScope.launch { day.reader.now.collect { seen += it } }
        day.settle()
        assertNull("nothing is read yet", seen.single())
        timers = listOf(DayEntry(Part.TIMERS, "Nudeln", Time.At(at("07:10"))))
        answers["school.timetable"] = { delay(60_000); lessons() }
        day.look()
        fun titles() = seen.last()!!.next.rows.map { it.entry.title }
        assertEquals(listOf("Nudeln"), titles())
        assertEquals("in one piece", 2, seen.size)
        advanceTimeBy(9.minutes); day.settle(); assertEquals(listOf("Nudeln"), titles())
        advanceTimeBy(1.minutes + 1.seconds); day.settle(); assertEquals(emptyList<String>(), titles())
        advanceTimeBy(17.hours); day.settle()
        assertEquals("midnight", wednesday.plusDays(1), seen.last()!!.date)
    }
}
