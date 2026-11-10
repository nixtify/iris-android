package app.iris.local

import app.iris.assistant.Privacy
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.types.shouldBeInstanceOf
import java.time.ZoneId
import java.time.ZonedDateTime

class NativeSkillsTest : StringSpec({
    val now = ZonedDateTime.of(2026, 11, 10, 16, 0, 0, 0, ZoneId.of("Europe/Berlin"))
    fun at(text: String) = ReminderTime.parse(text, now)?.at?.let { java.time.Instant.ofEpochMilli(it).atZone(now.zone) }

    "a German reminder preserves the title and separates a preceding time" {
        LocalCommands.parse("Erinnere mich morgen um acht an die Blumen") shouldBe LocalCommand.Remind("die Blumen", "morgen um acht")
    }
    "a trailing time and casing survive reminder parsing" {
        LocalCommands.parse("Bitte erinnere mich an Dr. Müller morgen um 8 Uhr.") shouldBe LocalCommand.Remind("Dr. Müller", "morgen um 8 Uhr")
    }
    "a reminder time without a title is retained for the title question" {
        LocalCommands.parse("Erinnere mich morgen um acht") shouldBe LocalCommand.Remind("", "morgen um acht")
    }
    "spoken and UI list names use the same collection" {
        LocalCommands.collectionName("Einkaufsliste") shouldBe LocalCommands.collectionName("Einkauf")
        LocalCommands.collectionName("shopping list") shouldBe "shopping"
    }
    "reading my notifications is reachable without a neural label" {
        LocalCommands.parse("Lies meine Benachrichtigungen") shouldBe LocalCommand.Notifications("")
    }
    "an English relative reminder is a native reminder" {
        LocalCommands.parse("Remind me in ten minutes to Call Alice") shouldBe LocalCommand.Remind("Call Alice", "in ten minutes")
    }
    "a location preposition remains part of the reminder title" {
        LocalCommands.parse("Erinnere mich an das Treffen in Berlin morgen um 8 Uhr") shouldBe LocalCommand.Remind("das Treffen in Berlin", "morgen um 8 Uhr")
    }
    "existing forget-me-not phrases create a native reminder" {
        LocalCommands.parse("Vergiss nicht Milch kaufen") shouldBe LocalCommand.Remind("Milch kaufen", null)
    }
    "a missing reminder title stays missing rather than saving a placeholder" {
        LocalCommands.parse("Erinnere mich") shouldBe LocalCommand.Remind("", null)
    }
    "relative minutes use the current instant" { at("in fünf Minuten") shouldBe now.plusMinutes(5) }
    "mixed relative units are added" { at("in einer Stunde und zehn Minuten") shouldBe now.plusMinutes(70) }
    "relative days retain clock time" { at("in zwei Tagen") shouldBe now.plusDays(2) }
    "absolute date and time are parsed" { at("morgen um acht") shouldBe now.plusDays(1).withHour(8) }
    "evening and afternoon are not silently scheduled in the morning" {
        at("heute Abend um acht") shouldBe now.withHour(20)
        at("morgen Nachmittag um drei") shouldBe now.plusDays(1).withHour(15)
        at("morgen früh um 14 Uhr").shouldBeNull()
    }
    "a bare time rolled to tomorrow still validates DST" {
        ReminderTime.parse("um 2:30", now.withMonth(3).withDayOfMonth(28)).shouldBeNull()
    }
    "a bare clock time selects the next occurrence" { at("um 8 Uhr") shouldBe now.plusDays(1).withHour(8) }
    "an explicit past time is rejected" { at("heute um 8 Uhr").shouldBeNull() }
    "ambiguous times are rejected" { at("morgen um 8 oder 9 Uhr").shouldBeNull() }
    "unsupported trailing time words are not discarded" { at("in fünf Minuten oder morgen").shouldBeNull() }
    "an impossible date is rejected" { at("am 31. Februar um 8 Uhr").shouldBeNull() }
    "a date without a time is not guessed" { at("morgen").shouldBeNull() }
    "negated times do not schedule" { at("nicht morgen um 8 Uhr").shouldBeNull() }
    "zero relative delay does not schedule" { at("in null Minuten").shouldBeNull() }
    "daylight saving gaps and overlaps require clarification" {
        val beforeGap = now.withMonth(3).withDayOfMonth(28)
        ReminderTime.parse("morgen um 2:30", beforeGap).shouldBeNull()
        val beforeOverlap = now.withMonth(10).withDayOfMonth(24)
        ReminderTime.parse("morgen um 2:30", beforeOverlap).shouldBeNull()
    }
    "weekday reminders skip weekends" {
        val friday = now.withDayOfMonth(13).withHour(17)
        val p = ReminderTime.parse("werktags um 8", friday)!!
        p.repeat shouldBe "weekdays"
        java.time.Instant.ofEpochMilli(p.at).atZone(now.zone).dayOfWeek.value shouldBe 1
    }
    "recurring reminders restore their original local time after a DST gap" {
        val start = now.withMonth(3).withDayOfMonth(28).withHour(2).withMinute(30)
        val e = LocalEntry(kind = EntryKind.REMINDER, title = "water", dueAt = start.toInstant().toEpochMilli(), repeat = "daily", zone = now.zone.id)
        val next = e.nextAfter(start.toInstant().toEpochMilli())!!
        java.time.Instant.ofEpochMilli(next.dueAt!!).atZone(now.zone).hour shouldBe 3
        val following = next.nextAfter(next.dueAt)!!
        java.time.Instant.ofEpochMilli(following.dueAt!!).atZone(now.zone).hour shouldBe 2
    }
    "one-shot reminders have no next occurrence" { LocalEntry(kind = EntryKind.REMINDER, title = "one", dueAt = 1).nextAfter(2).shouldBeNull() }
    "list commands retain the item and list name" {
        LocalCommands.parse("Setze Milch auf die Einkaufsliste") shouldBe LocalCommand.AddItem("Einkauf", "Milch")
        LocalCommands.parse("Lies die Einkaufsliste") shouldBe LocalCommand.Read(EntryKind.LIST_ITEM, "Einkauf")
        LocalCommands.parse("Remove Milk from my shopping list") shouldBe LocalCommand.Delete(EntryKind.LIST_ITEM, "Milk", "shopping")
    }
    "destructive commands carry a selector and never imply deleting all entries" {
        LocalCommands.parse("Lösche die Erinnerung Blumen") shouldBe LocalCommand.Delete(EntryKind.REMINDER, "Blumen")
        LocalCommands.parse("Lösche alle Erinnerungen").shouldBeNull()
    }
    "explicit native timer commands are distinct from reading and cancelling" {
        LocalCommands.parse("Timer für 5 Minuten") shouldBe LocalCommand.Timer("5 Minuten")
        LocalCommands.parse("Wie lange läuft mein Timer noch") shouldBe LocalCommand.Timers(false)
        LocalCommands.parse("Stoppe den Timer") shouldBe LocalCommand.Timers(true)
    }
    "device levels reject invalid percentages" {
        LocalCommands.parse("Lautstärke auf 40 Prozent") shouldBe LocalCommand.Volume(false, 40, "set")
        LocalCommands.parse("Lautstärke auf 140 Prozent").shouldBeNull()
        LocalCommands.parse("Helligkeit automatisch") shouldBe LocalCommand.Brightness(null, "auto")
    }
    "unrelated or negated device sentences do not execute" {
        listOf("Bitte nicht lauter", "Do not turn volume to 40", "Warum ist die Lautstärke so hoch", "Ich habe eine Notiz gelesen").forEach { LocalCommands.parse(it).shouldBeNull() }
    }
    "notification replies carry the destination and verbatim message for confirmation" {
        LocalCommands.parse("Antworte bei Signal mit Ich komme später") shouldBe LocalCommand.NotificationReply("Signal", "Ich komme später")
    }
    "unit conversion preserves decimal values" {
        LocalCommands.parse("1,5 kilometer in meter") shouldBe LocalCommand.Convert(1.5, "kilometer", "meter")
        UnitConversion.convert(1.5, "kilometer", "meter") shouldBe 1500.0
        UnitConversion.convert(12.0, "meter", "kg").shouldBeNull()
        (UnitConversion.convert(0.0, "celsius", "fahrenheit")!! in 31.999..32.001) shouldBe true
    }
    "conversion supports spoken units, speed, US volume and negative temperatures" {
        LocalCommands.parse("Wie viel sind fünf Meilen in Kilometern") shouldBe LocalCommand.Convert(5.0, "meilen", "kilometern")
        LocalCommands.parse("-5 °C in °F") shouldBe LocalCommand.Convert(-5.0, "celsius", "fahrenheit")
        UnitConversion.convert(36.0, "kilometerprostunde", "meterprosekunde") shouldBe 10.0
        UnitConversion.convert(1.0, "gal", "liter") shouldBe 3.785411784
        UnitConversion.convert(1.0, "yd", "meter") shouldBe .9144
    }
    "native private data never enters logs or cloud recent turns" {
        Privacy.question("local", "Erinnere mich an meinen Arzt", false, emptyList()) shouldBe Privacy.HIDDEN
        Privacy.answer("local", "Medical reminder", false) shouldBe Privacy.HIDDEN
    }
    "plain help, stop and song questions stay with the Brain" {
        listOf("Hilfe", "Was kannst du", "Welches Lied läuft gerade", "What song is playing").forEach { LocalCommands.parse(it).shouldBeNull() }
        LocalCommands.parse("Befehle") shouldBe LocalCommand.Help
        LocalCommands.parse("Was läuft gerade?") shouldBe LocalCommand.Media("info")
    }
    "list entries can be ticked off and a whole list emptied only by its name" {
        LocalCommands.parse("Hake Milch auf der Einkaufsliste ab") shouldBe LocalCommand.Check("Milch", "Einkauf")
        LocalCommands.parse("Hake Milch ab") shouldBe LocalCommand.Check("Milch", "")
        LocalCommands.parse("Tick off milk on my shopping list") shouldBe LocalCommand.Check("milk", "shopping")
        LocalCommands.parse("Leere die Einkaufsliste") shouldBe LocalCommand.ClearList("Einkauf")
        LocalCommands.parse("Clear my shopping list") shouldBe LocalCommand.ClearList("shopping")
        LocalCommands.parse("Was steht auf der Einkaufsliste") shouldBe LocalCommand.Read(EntryKind.LIST_ITEM, "Einkauf")
        // Removing one entry never turns into emptying the list.
        LocalCommands.parse("Lösche Milch von der Einkaufsliste") shouldBe LocalCommand.Delete(EntryKind.LIST_ITEM, "Milch", "Einkauf")
    }
    "times are worded relative to today" {
        val de = java.util.Locale.GERMAN
        fun label(at: ZonedDateTime, locale: java.util.Locale = de) = LocalFormat.whenLabel(at.toInstant().toEpochMilli(), now.zone.id, locale, now)
        label(now.withHour(18)) shouldBe "heute, 18:00"
        label(now.plusDays(1).withHour(8)) shouldBe "morgen, 08:00"
        label(now.plusDays(3).withHour(8)) shouldBe "Freitag, 08:00"
        label(now.plusDays(20).withHour(8)) shouldBe "30. Nov., 08:00"
        label(now.plusDays(1).withHour(8), java.util.Locale.ENGLISH).startsWith("tomorrow, 8:00") shouldBe true
        LocalFormat.repeatLabel("weekdays", true) shouldBe "werktags"
        LocalFormat.repeatLabel("", true) shouldBe ""
    }
    "durations and clocks read naturally" {
        LocalFormat.duration(300, true) shouldBe "5 Minuten"
        LocalFormat.duration(4200, true) shouldBe "1 Stunde 10 Minuten"
        LocalFormat.duration(61, false) shouldBe "1 minute 1 second"
        LocalFormat.duration(0, true) shouldBe "0 Sekunden"
        LocalFormat.clock(252) shouldBe "04:12"
        LocalFormat.clock(3852) shouldBe "1:04:12"
        LocalFormat.clock(-5) shouldBe "00:00"
    }
    "an unclear sentence is offered as up to three readings from the network's own guesses" {
        fun p(label: String, v: Float) = org.stypox.dicio.iris.nlu.Prediction(label, v)
        val day = java.time.LocalDate.of(2026, 11, 10)
        // One day-bound guess without a day: offered for today and tomorrow, then the runner-up.
        app.iris.assistant.Clarifier.offers(listOf(p("school_room", .41f), p("school_timetable", .30f), p("none", .2f)), "Welcher Raum", true, today = day).map { it.display } shouldBe
            listOf("Raum für heute", "Raum für morgen", "Stundenplan")
        // The day was said: nothing is added to the sentence.
        app.iris.assistant.Clarifier.offers(listOf(p("school_room", .41f), p("calendar_query", .30f)), "Welcher Raum morgen", true, today = day).map { it.display to it.dayAdded } shouldBe
            listOf("Raum" to false, "Termine" to false)
        // Far-off guesses, small talk and context operations are never offered.
        app.iris.assistant.Clarifier.offers(listOf(p("none", .7f), p("smalltalk_help", .2f), p("op_repeat", .2f), p("weather", .03f)), "bla", true, today = day) shouldBe emptyList()
        // After a function has run, only the alternatives to it are offered.
        val others = app.iris.assistant.Clarifier.offers(listOf(p("timer_set", .7f), p("alarm_set", .2f)), "Stell fünf Minuten", false, skip = "timer_set", today = day)
        others.map { it.display } shouldBe listOf("Set an alarm")
        others.single().text shouldBe "Stell fünf Minuten"
        // A reading with an added day carries it in the sentence the values are read from.
        app.iris.assistant.Clarifier.offers(listOf(p("weather", .5f)), "Wie wird es", true, today = day).map { it.text } shouldBe listOf("Wie wird es heute", "Wie wird es morgen")
    }
    "a long dictation keeps its newest words in the bar" {
        com.anisync.android.presentation.home.newestWords("kurz") shouldBe "kurz"
        val long = (1..40).joinToString(" ") { "wort$it" }
        val shown = com.anisync.android.presentation.home.newestWords(long)
        shown.startsWith("… wort") shouldBe true
        shown.endsWith("wort40") shouldBe true
        (shown.length <= 98) shouldBe true
    }
    "a timer is steered by its own commands, not mistaken for a new one" {
        LocalCommands.parse("Pausiere den Timer") shouldBe LocalCommand.TimerControl("pause")
        LocalCommands.parse("Timer pausieren") shouldBe LocalCommand.TimerControl("pause")
        LocalCommands.parse("Timer fortsetzen") shouldBe LocalCommand.TimerControl("resume")
        LocalCommands.parse("Resume the timer") shouldBe LocalCommand.TimerControl("resume")
        LocalCommands.parse("Starte den Timer neu") shouldBe LocalCommand.TimerControl("restart")
        LocalCommands.parse("Verlängere den Timer um zwei Minuten") shouldBe LocalCommand.TimerControl("extend", "zwei Minuten")
        LocalCommands.parse("Add 30 seconds to the timer") shouldBe LocalCommand.TimerControl("extend", "30 seconds")
        LocalCommands.parse("Timer für 5 Minuten") shouldBe LocalCommand.Timer("5 Minuten")
        LocalCommands.parse("Stoppe den Timer") shouldBe LocalCommand.Timers(true)
    }
    "a paused timer keeps its rest; a running one counts towards its end" {
        val running = LocalEntry(kind = EntryKind.TIMER, title = "t", dueAt = 100_000, durationMs = 60_000)
        running.paused shouldBe false
        running.leftAt(70_000) shouldBe 30_000
        running.leftAt(200_000) shouldBe 0
        val paused = running.copy(remainingMs = 25_000)
        paused.paused shouldBe true
        paused.leftAt(999_999) shouldBe 25_000
        // Only timers pause: the field means nothing on other entries.
        LocalEntry(kind = EntryKind.NOTE, title = "n", remainingMs = 5).paused shouldBe false
    }
})
