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

    "recurring reminders restore their original local time after a DST gap" {
        val start = now.withMonth(3).withDayOfMonth(28).withHour(2).withMinute(30)
        val e = LocalEntry(kind = EntryKind.REMINDER, title = "water", dueAt = start.toInstant().toEpochMilli(), repeat = "daily", zone = now.zone.id)
        val next = e.nextAfter(start.toInstant().toEpochMilli())!!
        java.time.Instant.ofEpochMilli(next.dueAt!!).atZone(now.zone).hour shouldBe 3
        val following = next.nextAfter(next.dueAt)!!
        java.time.Instant.ofEpochMilli(following.dueAt!!).atZone(now.zone).hour shouldBe 2
    }
    "one-shot reminders have no next occurrence" { LocalEntry(kind = EntryKind.REMINDER, title = "one", dueAt = 1).nextAfter(2).shouldBeNull() }
    "native private data never enters logs or cloud recent turns" {
        Privacy.question("local", "Erinnere mich an meinen Arzt", false, emptyList()) shouldBe Privacy.HIDDEN
        Privacy.answer("local", "Medical reminder", false) shouldBe Privacy.HIDDEN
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
    "a long dictation keeps its newest words in the bar" {
        com.anisync.android.presentation.home.newestWords("kurz") shouldBe "kurz"
        val long = (1..40).joinToString(" ") { "wort$it" }
        val shown = com.anisync.android.presentation.home.newestWords(long)
        shown.startsWith("… wort") shouldBe true
        shown.endsWith("wort40") shouldBe true
        (shown.length <= 98) shouldBe true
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









    "the own features are German on a German phone, English stays English" {
        app.iris.skills.SpokenLanguage.detect("Timer", "de") shouldBe "de"
        app.iris.skills.SpokenLanguage.detect("Erstelle einen Timer", "de") shouldBe "de"
        app.iris.skills.SpokenLanguage.detect("Stell nen Timer auf zehn Minuten", "de") shouldBe "de"
        app.iris.skills.SpokenLanguage.detect("Neue Notiz", "de") shouldBe "de"
        app.iris.skills.SpokenLanguage.detect("Erinnerung", "de") shouldBe "de"
        app.iris.skills.SpokenLanguage.detect("Set a timer for ten minutes", "de") shouldBe "en"
        app.iris.skills.SpokenLanguage.detect("Remind me to call mom", "de") shouldBe "en"
    }
})
