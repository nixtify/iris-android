package app.iris.local

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import java.time.ZonedDateTime

class CustomRecurrenceTest : StringSpec({
    fun at(s: String) = ZonedDateTime.parse(s).toInstant().toEpochMilli()
    "custom Monday and Wednesday reminders advance to the next selected day" {
        val entry = LocalEntry(kind = EntryKind.REMINDER, title = "Sports", dueAt = at("2026-11-09T08:15:00+01:00[Europe/Berlin]"), zone = "Europe/Berlin", repeat = "days:1,3")
        entry.nextAfter(at("2026-11-09T09:00:00+01:00[Europe/Berlin]"))!!.dueAt shouldBe at("2026-11-11T08:15:00+01:00[Europe/Berlin]")
        entry.nextAfter(at("2026-11-11T09:00:00+01:00[Europe/Berlin]"))!!.dueAt shouldBe at("2026-11-16T08:15:00+01:00[Europe/Berlin]")
    }
    "a selected day ahead of now does not skip its first occurrence" {
        val entry = LocalEntry(kind = EntryKind.REMINDER, title = "Sports", dueAt = at("2026-11-11T08:15:00Z"), zone = "UTC", repeat = "days:3")
        entry.nextAfter(at("2026-11-11T07:00:00Z"))!!.dueAt shouldBe entry.dueAt
    }
    "invalid custom weekday sets do not loop indefinitely" {
        LocalEntry(kind = EntryKind.REMINDER, title = "x", dueAt = 1, repeat = "days:0,8").nextAfter(2) shouldBe null
    }
    "entry labels honor an explicit 24 hour formatter even in English" {
        val value = LocalFormat.whenLabel(at("2026-11-09T14:05:00Z"), "UTC", java.util.Locale.ENGLISH,
            timeFormatter = java.time.format.DateTimeFormatter.ofPattern("HH:mm"))
        value.endsWith("14:05") shouldBe true
    }
    "entry labels honor an explicit AM PM formatter even in German" {
        val value = LocalFormat.whenLabel(at("2026-11-09T14:05:00Z"), "UTC", java.util.Locale.GERMAN,
            timeFormatter = java.time.format.DateTimeFormatter.ofPattern("h:mm a", java.util.Locale.ENGLISH))
        value.endsWith("2:05 PM") shouldBe true
    }
    "daily and weekly legacy rules retain their behavior" {
        val entry = LocalEntry(kind = EntryKind.REMINDER, title = "x", dueAt = at("2026-11-09T08:00:00Z"), zone = "UTC", repeat = "weekly")
        entry.nextAfter(at("2026-11-09T08:00:00Z"))!!.dueAt shouldBe at("2026-11-16T08:00:00Z")
    }
})
