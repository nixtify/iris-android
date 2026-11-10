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
    "suggestions are limited and respond to the draft without networking" {
        CommandIdeas.suggest("Erinnerung", true).first().id shouldBe "reminder"
        CommandIdeas.suggest("Lautstärke", true).first().id shouldBe "volume"
        CommandIdeas.suggest("", false).size shouldBe 4
        CommandIdeas.suggest("", true, 100).size shouldBe 8
    }
    "native private data never enters logs or cloud recent turns" {
        Privacy.question("local", "Erinnere mich an meinen Arzt", false, emptyList()) shouldBe Privacy.HIDDEN
        Privacy.answer("local", "Medical reminder", false) shouldBe Privacy.HIDDEN
    }
})
