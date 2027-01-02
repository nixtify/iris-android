package app.iris.today

import app.iris.today.WholeDay.Kind
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

private val Zone = ZoneId.of("Europe/Berlin")

/** The whole day and its homework, on an invented Wednesday, 13 January 2027, with the clock standing still. */
class WholeDayTest : StringSpec({
    val wednesday = LocalDate.of(2027, 1, 13)
    val thursday = wednesday.plusDays(1); val friday = wednesday.plusDays(2); val monday = wednesday.plusDays(5)
    fun at(time: String, day: LocalDate = wednesday): Instant = LocalDateTime.parse("${day}T$time").atZone(Zone).toInstant()
    fun entry(part: Part, title: String, from: String, to: String? = null, mark: Mark? = null, day: LocalDate = wednesday) = DayEntry(part, title, Time.At(at(from, day), to?.let { at(it, day) }), mark)
    fun lesson(title: String, from: String, to: String, mark: Mark? = null, day: LocalDate = wednesday) = entry(Part.LESSONS, title, from, to, mark, day)
    fun on(part: Part, title: String, day: LocalDate = wednesday, mark: Mark? = null) = DayEntry(part, title, Time.On(day), mark)
    fun day(vararg entries: DayEntry) = Today(Part.entries.associateWith { part -> Reading.Known(entries.filter { it.part == part }, at("06:00")) })
    fun Today.at(time: String, day: LocalDate = wednesday) = WholeDay.of(this, at(time, day), Zone)
    fun List<UpNext.Row>.titles() = map { if (it.tomorrow) "Morgen ${it.entry.title}" else it.entry.title }
    fun WholeDay.titles() = sections.associate { it.kind to it.rows.titles() }
    fun homework(today: Today, time: String, day: LocalDate = wednesday) = today.homework(at(time, day), Zone).map { it.title }
    val full = day(
        lesson("Mathe", "08:00", "09:30", Mark.CANCELLED), lesson("Bio", "09:45", "11:15"), lesson("Sport", "11:30", "13:00"), on(Part.LESSONS, "Physik", mark = Mark.EXAM),
        entry(Part.EVENTS, "Zahnarzt", "15:30", "16:00"), entry(Part.EVENTS, "Kino", "20:00", "22:00"), on(Part.EVENTS, "Projekttag"), entry(Part.EVENTS, "Erst morgen", "10:00", "11:00", day = thursday),
        on(Part.TASKS, "Buch"), on(Part.TASKS, "Rechnung", wednesday.minusDays(23)), on(Part.TASKS, "Später", thursday),
        on(Part.HOMEWORK, "Englisch: Vokabeln", thursday), on(Part.HOMEWORK, "Kunst: Farben", friday),
        entry(Part.TIMERS, "Nudeln", "07:10"), entry(Part.ALARM, "", "06:30", day = thursday), entry(Part.REMINDERS, "Brot", "18:00"), entry(Part.REMINDERS, "Müll", "07:30", day = thursday),
        entry(Part.REMINDERS, "Nächste Woche", "07:30", day = monday), lesson("Deutsch", "08:00", "09:30", day = thursday),
    )

    "a full day, in the order of its sections" {
        full.at("07:00").run {
            sections.map { it.kind } shouldBe Kind.entries
            titles() shouldBe mapOf(
                Kind.LESSONS to listOf("Physik", "Mathe", "Bio", "Sport"), Kind.EVENTS to listOf("Projekttag", "Zahnarzt", "Kino"),
                Kind.DUE to listOf("Rechnung", "Buch", "Morgen Englisch: Vokabeln"), Kind.RUNNING to listOf("Nudeln", "Morgen ", "Brot", "Morgen Müll"),
            )
            next.titles() shouldBe listOf("Mathe", "Bio", "Zahnarzt", "Brot")
        }
    }

    "lessons and appointments stay when they are over, what has rung does not" {
        full.at("19:00").run {
            titles().getValue(Kind.LESSONS).size shouldBe 4
            titles().getValue(Kind.EVENTS) shouldBe listOf("Projekttag", "Zahnarzt", "Kino")
            titles().getValue(Kind.RUNNING) shouldBe listOf("Morgen ", "Morgen Müll")
            next.titles() shouldBe listOf("Kino")
        }
    }

    "when nothing of today is left, next is how tomorrow begins, and the alarm stays where it is" {
        full.at("22:30").next.titles() shouldBe listOf("Morgen Müll", "Morgen Deutsch", "Morgen Erst morgen")
        day(on(Part.EVENTS, "Ferien", thursday)).at("22:30").next.titles() shouldBe listOf("Morgen Ferien")
    }

    "a section with nothing is not there" {
        day().at("12:00") shouldBe WholeDay()
        day(lesson("Mathe", "08:00", "09:30")).at("12:00").sections.map { it.kind } shouldBe listOf(Kind.LESSONS)
        Today(Part.entries.associateWith { Reading.NotSetUp }).at("12:00") shouldBe WholeDay()
    }

    "what is being read or could not be read keeps its section, with what was known" {
        val old = Reading.Unreadable(Reading.Why.NOT_REACHED, Reading.Known(listOf(lesson("Mathe", "08:00", "09:30")), at("07:40")))
        val today = day().with(Part.LESSONS, old).with(Part.HOMEWORK, Reading.Unreadable(Reading.Why.NOT_SHARED)).with(Part.EVENTS, Reading.Loading)
        today.at("12:00").sections shouldBe listOf(
            WholeDay.Section(Kind.LESSONS, listOf(UpNext.Row(lesson("Mathe", "08:00", "09:30"))), mapOf(Part.LESSONS to old)),
            WholeDay.Section(Kind.EVENTS, emptyList(), mapOf(Part.EVENTS to Reading.Loading)),
            WholeDay.Section(Kind.DUE, emptyList(), mapOf(Part.HOMEWORK to Reading.Unreadable(Reading.Why.NOT_SHARED))),
        )
    }

    "what the school does not share is no trouble for the header and no reason against a free day" {
        UpNext.of(day().with(Part.HOMEWORK, Reading.Unreadable(Reading.Why.NOT_SHARED)), at("12:00"), Zone) shouldBe UpNext(emptyList(), free = true, unreadable = emptyMap())
    }

    "a timer that goes on past midnight runs now, and an alarm after the weekend is there" {
        val today = day(DayEntry(Part.TIMERS, "Brot backen", Time.At(at("00:30", friday.plusDays(1)))), entry(Part.ALARM, "", "06:30", day = monday))
        today.at("23:30", friday).run { titles() shouldBe mapOf(Kind.RUNNING to listOf("Brot backen", "")) }
        today.at("12:00", monday.minusDays(7)).titles().getValue(Kind.RUNNING) shouldBe listOf("Brot backen")
    }

    "homework is for the next day of school, on a Friday that is Monday" {
        val work = arrayOf(on(Part.HOMEWORK, "Mo", monday), on(Part.HOMEWORK, "Di", monday.plusDays(1)))
        homework(day(*work, lesson("Mathe", "08:00", "09:30", day = monday)), "14:00", friday) shouldBe listOf("Mo")
        homework(day(*work), "14:00", friday) shouldBe listOf("Mo")
        // Monday is off
        homework(day(*work, lesson("Mathe", "08:00", "09:30", Mark.CANCELLED, monday), lesson("Mathe", "08:00", "09:30", day = monday.plusDays(1))), "14:00", friday) shouldBe listOf("Mo", "Di")
        // school on a Saturday
        homework(day(*work, on(Part.HOMEWORK, "Sa", friday.plusDays(1)), lesson("Mathe", "08:00", "09:30", day = friday.plusDays(1))), "14:00", friday) shouldBe listOf("Sa")
    }

    "today's homework counts until school is out" {
        val today = day(on(Part.HOMEWORK, "Heute"), on(Part.HOMEWORK, "Morgen", thursday), lesson("Mathe", "08:00", "09:30"), lesson("Sport", "10:00", "11:00", Mark.CANCELLED))
        homework(today, "07:00") shouldBe listOf("Heute", "Morgen")
        homework(today, "10:47") shouldBe listOf("Heute", "Morgen")
        homework(today, "10:48") shouldBe listOf("Morgen")
        homework(day(on(Part.HOMEWORK, "Heute")), "20:00") shouldBe listOf("Heute")
    }

    "the header tells homework last, and in the evening after how tomorrow begins" {
        val today = day(on(Part.HOMEWORK, "Englisch", thursday), on(Part.TASKS, "Buch"), entry(Part.ALARM, "Wecker", "06:30", day = thursday))
        UpNext.of(today, at("12:00"), Zone).rows.titles() shouldBe listOf("Buch", "Morgen Englisch")
        UpNext.of(today.with(Part.TASKS, Reading.NotSetUp), at("20:00"), Zone).rows.titles() shouldBe listOf("Morgen Wecker", "Morgen Englisch")
        UpNext.of(day(on(Part.HOMEWORK, "Englisch", thursday)), at("20:00"), Zone).free shouldBe true
    }

    "between two changes the whole day stays the same, also when the clocks change" {
        for (date in listOf(wednesday, LocalDate.of(2027, 3, 28), LocalDate.of(2027, 10, 31))) {
            val next = date.plusDays(1)
            val today = day(
                lesson("Mathe", "08:00", "09:30", day = date), lesson("Bio", "09:45", "11:15", Mark.EXAM, date), on(Part.HOMEWORK, "Heute", date), on(Part.HOMEWORK, "Morgen", next),
                entry(Part.EVENTS, "Kino", "20:00", "23:30", day = date), entry(Part.TIMERS, "Nudeln", "13:07", day = date), entry(Part.REMINDERS, "Brot", "18:00", day = date),
                entry(Part.ALARM, "", "06:30", day = date), lesson("Sport", "08:00", "09:30", day = next),
            )
            var now = date.atStartOfDay(Zone).toInstant(); val end = next.atStartOfDay(Zone).toInstant()
            var changes = UpNext.changesAt(today, now, Zone); var shown = WholeDay.of(today, now, Zone)
            while (now < end) {
                now += Duration.ofMinutes(1)
                if (now >= changes) { shown = WholeDay.of(today, now, Zone); changes = UpNext.changesAt(today, now, Zone) }
                WholeDay.of(today, now, Zone) shouldBe shown
            }
        }
    }

    "a day nobody has read yet says nothing but that" {
        WholeDay.of(Today(), at("12:00"), Zone).run { next.shouldBeEmpty(); sections.all { it.rows.isEmpty() && it.open.values.all { r -> r == Reading.Loading } } shouldBe true }
    }

    "a plan from before yesterday is read again and not shown as today's" {
        fun plan(vararg lessons: DayEntry) = Reading.Known(lessons.toList(), at("07:00", wednesday.minusDays(2)), wednesday.minusDays(1))
        val others = day(entry(Part.EVENTS, "Zahnarzt", "15:30", "16:00"))
        val old = plan(lesson("Mathe", "08:00", "09:30"))
        for (plan in listOf(old, plan())) {
            val lessons = others.with(Part.LESSONS, plan).at("07:00").sections.first()
            lessons shouldBe WholeDay.Section(Kind.LESSONS, emptyList(), mapOf(Part.LESSONS to Reading.Loading))
            UpNext.of(others.with(Part.LESSONS, plan), at("07:00"), Zone).rows.titles() shouldBe listOf("Zahnarzt")
        }
        // one that could not be read says itself that it is old
        val unreadable = Reading.Unreadable(Reading.Why.NOT_REACHED, old)
        others.with(Part.LESSONS, unreadable).at("07:00").sections.first().let { it.rows.titles() to it.open } shouldBe (listOf("Mathe") to mapOf(Part.LESSONS to unreadable))
    }

    "an alarm behind a timer is named in the whole day only" {
        val hidden = Reading.Unreadable(Reading.Why.BEHIND_TIMER)
        val today = day(entry(Part.TIMERS, "Nudeln", "07:10")).with(Part.ALARM, hidden)
        today.at("07:00").sections.single().open shouldBe mapOf(Part.ALARM to hidden)
        UpNext.of(today, at("07:00"), Zone).unreadable shouldBe emptyMap()
    }
})
