package app.iris.today

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

private val Berlin = ZoneId.of("Europe/Berlin")

/** What comes next on an invented Wednesday, 13 January 2027, with the clock standing still. */
class UpNextTest : StringSpec({
    val wednesday = LocalDate.of(2027, 1, 13)
    fun at(time: String, day: LocalDate = wednesday): Instant = LocalDateTime.parse("${day}T$time").atZone(Berlin).toInstant()
    fun entry(part: Part, title: String, from: String, to: String? = null, mark: Mark? = null, day: LocalDate = wednesday) =
        DayEntry(part, title, Time.At(at(from, day), to?.let { at(it, day) }), mark)
    fun lesson(title: String, from: String, to: String, mark: Mark? = null, day: LocalDate = wednesday) = entry(Part.LESSONS, title, from, to, mark, day)
    fun event(title: String, from: String, to: String, day: LocalDate = wednesday) = entry(Part.EVENTS, title, from, to, null, day)
    fun wholeDay(title: String, day: LocalDate = wednesday) = DayEntry(Part.EVENTS, title, Time.On(day))
    fun task(title: String, due: LocalDate = wednesday) = DayEntry(Part.TASKS, title, Time.On(due))
    /** Every part was read; what is not named has nothing. */
    fun day(vararg entries: DayEntry) =
        Today(Part.entries.associateWith { part -> Reading.Known(entries.filter { it.part == part }, at("06:00")) })
    fun Today.at(time: String, day: LocalDate = wednesday) = UpNext.of(this, at(time, day), Berlin)
    fun UpNext.titles() = rows.map { if (it.tomorrow) "Morgen ${it.entry.title}" else it.entry.title }
    val thursday = wednesday.plusDays(1)
    val school = arrayOf(lesson("Mathe", "08:00", "09:30"), lesson("Deutsch", "09:45", "11:15"), lesson("Sport", "11:30", "13:00"))

    "in the morning the day lies ahead, in the order things begin, whatever they are" {
        day(*school, event("Zahnarzt", "15:30", "16:00"), entry(Part.REMINDERS, "Brot kaufen", "07:30")).at("07:00").titles() shouldBe listOf("Brot kaufen", "Mathe", "Deutsch")
    }

    "a lesson that is going on stays until 80 % of it are over" {
        val day = day(*school)
        day.at("08:30").titles() shouldBe listOf("Mathe", "Deutsch", "Sport")
        day.at("09:11:59").titles() shouldBe listOf("Mathe", "Deutsch", "Sport")
        day.at("09:12").titles() shouldBe listOf("Deutsch", "Sport")
    }

    "an exam counts until its last minute" {
        val day = day(lesson("Mathe", "08:00", "09:30", Mark.EXAM), lesson("Deutsch", "09:45", "11:15"))
        day.at("09:29").titles() shouldBe listOf("Mathe", "Deutsch")
        day.at("09:30").titles() shouldBe listOf("Deutsch")
    }

    "a cancelled lesson is among them and says so" {
        val next = day(lesson("Mathe", "08:00", "09:30", Mark.CANCELLED), lesson("Deutsch", "09:45", "11:15")).at("07:00")
        next.rows.map { it.entry.title to it.entry.mark } shouldBe listOf("Mathe" to Mark.CANCELLED, "Deutsch" to null)
    }

    "a moment is gone once it is there" {
        val day = day(entry(Part.TIMERS, "Nudeln", "18:10"), event("Kino", "20:00", "22:00"))
        day.at("18:09").titles() shouldBe listOf("Nudeln", "Kino")
        day.at("18:10").titles() shouldBe listOf("Kino")
    }

    "what has the whole day comes after everything with a time, and tasks after that, the longest due first" {
        val day = day(task("Buch abgeben"), task("Rechnung", wednesday.minusDays(2)), task("Später", thursday), wholeDay("Projekttag"), event("Zahnarzt", "15:30", "16:00"))
        day.at("12:00").titles() shouldBe listOf("Zahnarzt", "Projekttag", "Rechnung")
        day.at("16:00").titles() shouldBe listOf("Projekttag", "Rechnung", "Buch abgeben")
    }

    "with only tasks, the tasks stand there" {
        day(task("Buch abgeben")).at("12:00").run { titles() shouldBe listOf("Buch abgeben"); free shouldBe false }
    }

    "after the last thing of today come the alarm and the first thing of tomorrow" {
        val day = day(event("Kino", "20:00", "22:00"), entry(Part.ALARM, "", "06:30", day = thursday), lesson("Mathe", "08:00", "09:30", day = thursday), lesson("Deutsch", "09:45", "11:15", day = thursday))
        day.at("21:00").titles() shouldBe listOf("Kino")
        day.at("21:36").titles() shouldBe listOf("Morgen ", "Morgen Mathe")
        day.at("21:36").free shouldBe false
    }

    "a cancelled first lesson of tomorrow does not hide when tomorrow begins" {
        day(lesson("Mathe", "08:00", "09:30", Mark.CANCELLED, thursday), lesson("Deutsch", "09:45", "11:15", day = thursday), lesson("Sport", "11:30", "13:00", day = thursday))
            .at("20:00").titles() shouldBe listOf("Morgen Mathe", "Morgen Deutsch")
    }

    "a whole day does not keep the evening from telling about tomorrow" {
        day(wholeDay("Ferien"), wholeDay("Ferien", thursday), entry(Part.ALARM, "Wecker", "09:00", day = thursday)).at("20:00").titles() shouldBe listOf("Ferien", "Morgen Wecker", "Morgen Ferien")
    }

    "tomorrow waits until everything about today is known" {
        val day = day(lesson("Mathe", "08:00", "09:30", day = thursday))
        day.with(Part.EVENTS, Reading.Loading).at("20:00").run { rows.shouldBeEmpty(); free shouldBe false }
        day.with(Part.EVENTS, Reading.NotSetUp).at("20:00").run { titles() shouldBe listOf("Morgen Mathe"); free shouldBe false }
    }

    "after midnight the same entries are today's" {
        val day = day(entry(Part.ALARM, "Wecker", "06:30", day = thursday), lesson("Mathe", "08:00", "09:30", day = thursday))
        day.at("23:59").titles() shouldBe listOf("Morgen Wecker", "Morgen Mathe")
        day.at("00:00", thursday).titles() shouldBe listOf("Wecker", "Mathe")
    }

    "what goes on past midnight is still going on" {
        val night = DayEntry(Part.EVENTS, "Lange Nacht", Time.At(at("20:00"), at("04:00", thursday)))
        day(night).at("01:00", thursday).titles() shouldBe listOf("Lange Nacht")
        day(night).at("02:24", thursday).titles().shouldBeEmpty()
    }

    "in another zone the day is another one" {
        val day = day(event("Anruf", "23:30", "23:45"))
        UpNext.of(day, at("12:00"), Berlin).rows.map { it.tomorrow } shouldBe listOf(false)
        UpNext.of(day, at("12:00"), ZoneId.of("Asia/Tokyo")).rows.map { it.tomorrow } shouldBe listOf(true)
    }

    "nothing at all is a free day, and what could not be read is named instead" {
        day().at("12:00") shouldBe UpNext(emptyList(), free = true, unreadable = emptyMap())
        val unreachable = day().with(Part.LESSONS, Reading.Unreadable(Reading.Why.NOT_REACHED, Reading.Known(listOf(school[2]), at("07:40"))))
        unreachable.at("11:00").run { titles() shouldBe listOf("Sport"); unreadable.keys.toList() shouldBe listOf(Part.LESSONS); free shouldBe false }
        Today().at("12:00") shouldBe UpNext(emptyList(), free = false, unreadable = emptyMap())
        day(event("Frühsport", "06:00", "07:00")).at("12:00").free shouldBe false
        day().with(Part.EVENTS, Reading.Unreadable(Reading.Why.NO_ACCESS)).at("12:00").run { free shouldBe false; unreadable.keys.toList() shouldBe listOf(Part.EVENTS) }
    }

    "a day is not free while something of it could not be read" {
        day().with(Part.LESSONS, Reading.Unreadable(Reading.Why.NOT_REACHED)).at("12:00").free shouldBe false
        day().with(Part.TASKS, Reading.Unreadable(Reading.Why.NO_ACCESS)).at("12:00").free shouldBe false
    }

    "what began days ago and is almost over still keeps a day from being free" {
        val trip = DayEntry(Part.EVENTS, "Wochenendfahrt", Time.At(at("14:00", wednesday.minusDays(2)), at("18:00")))
        for (time in listOf("07:40", "12:00", "17:59", "20:00")) day(trip).at(time).run { titles().shouldBeEmpty(); free shouldBe false }
        day(trip).at("12:00", thursday).free shouldBe true
        day(DayEntry(Part.EVENTS, "Bis Mitternacht", Time.At(at("22:00", wednesday.minusDays(1)), at("00:00")))).at("12:00").free shouldBe true
    }

    "what was read before the weekend says nothing about today" {
        val old = Reading.Known(listOf(*school), at("07:00"), last = thursday)
        val friday = thursday.plusDays(1)
        val today = day().with(Part.LESSONS, old)
        today.at("12:00", thursday).free shouldBe true
        today.at("12:00", friday) shouldBe UpNext(emptyList(), free = false, unreadable = emptyMap())
        // it knows today and not tomorrow, so what tomorrow begins with is not known either
        day(event("Kino", "20:00", "22:00", friday)).with(Part.LESSONS, old).at("20:00", thursday).titles().shouldBeEmpty()
    }

    "between two changes nothing changes, also on the days the clocks do" {
        for (day in listOf(wednesday, LocalDate.of(2027, 3, 28), LocalDate.of(2027, 10, 31))) {
            val next = day.plusDays(1)
            val today = day(
                event("Nachtzug", "01:30", "04:30", day), lesson("Mathe", "08:00", "09:30", day = day), lesson("Deutsch", "09:45", "11:15", Mark.EXAM, day),
                entry(Part.TIMERS, "Nudeln", "13:07", day = day), wholeDay("Projekttag", day), event("Kino", "20:00", "23:30", day),
                entry(Part.ALARM, "Wecker", "06:30", day = next), lesson("Sport", "08:00", "09:30", day = next),
            )
            var now = day.atStartOfDay(Berlin).toInstant(); val end = next.atStartOfDay(Berlin).toInstant()
            var changes = UpNext.changesAt(today, now, Berlin); var shown = UpNext.of(today, now, Berlin)
            while (now < end) {
                now += Duration.ofMinutes(1)
                if (now >= changes) { shown = UpNext.of(today, now, Berlin); changes = UpNext.changesAt(today, now, Berlin) }
                UpNext.of(today, now, Berlin) shouldBe shown
                (changes > now) shouldBe true
            }
        }
    }

    "a day with a changed clock ends when it ends" {
        val spring = LocalDate.of(2027, 3, 28)
        val one = spring.atTime(1, 0).atZone(Berlin).toInstant()
        Duration.between(one, UpNext.changesAt(day(), one, Berlin)) shouldBe Duration.ofHours(22)
    }
})
