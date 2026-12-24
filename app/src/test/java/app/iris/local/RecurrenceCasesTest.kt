package app.iris.local

import io.kotest.assertions.withClue
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.ints.shouldBeGreaterThanOrEqual
import org.json.JSONObject
import java.io.File
import java.time.OffsetDateTime
import java.util.TimeZone

/**
 * The app and the core agree on when a repeating reminder rings next: both read the same cases, the core in
 * `core/crates/iris-core/tests/recurrence.rs`. Until reminders move into the core (package 2.6) a change to one side needs the other.
 */
class RecurrenceCasesTest : StringSpec({
    fun ms(time: String) = OffsetDateTime.parse(time).toInstant().toEpochMilli()

    val phone = TimeZone.getDefault()
    afterSpec { TimeZone.setDefault(phone) }

    "a repeating reminder rings next when the core says so too" {
        val cases = File("../core/crates/iris-core/tests/golden/recurrence.jsonl").readLines().map(::JSONObject)
        cases.size shouldBeGreaterThanOrEqual 200
        val wrong = cases.mapNotNull { case ->
            TimeZone.setDefault(TimeZone.getTimeZone(case.getString("phone")))
            val entry = LocalEntry(
                kind = EntryKind.REMINDER, title = "x", dueAt = ms(case.getString("due")), zone = case.getString("zone"),
                repeat = case.getString("repeat"), atTime = case.getString("at_time"),
            )
            val expected = if (case.isNull("next")) null else ms(case.getString("next"))
            val next = entry.nextAfter(ms(case.getString("now")))?.dueAt
            if (next == expected) null else "${case.getString("case")}: $next, expected $expected"
        }
        withClue("of ${cases.size} cases") { wrong.shouldBeEmpty() }
    }
})
