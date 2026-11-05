package app.iris

import app.iris.memory.MemoryItem
import app.iris.memory.Reference
import app.iris.memory.ReferenceParser
import app.iris.memory.ReferenceResolver
import app.iris.memory.Resolution
import app.iris.memory.WorkingMemory
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import java.time.DayOfWeek
import java.time.LocalDate

class WorkingMemoryTest : StringSpec({
    val today = LocalDate.of(2026, 11, 5) // Thursday
    val tuesday = LocalDate.of(2026, 11, 3)
    val wednesday = LocalDate.of(2026, 11, 4)
    fun anime(n: String) = MemoryItem("anime", "id-$n", "Beispielanime $n", tuesday)

    fun memory(now: () -> Long = { 1_000L }) = WorkingMemory(now).apply {
        remember("anime", listOf(anime("A"), anime("B"), anime("C")), about = tuesday)
        remember("anime", listOf(MemoryItem("anime", "id-D", "Beispielanime D", wednesday)), about = wednesday)
    }

    "the second anime of Tuesday is found without asking again" {
        val ref = ReferenceParser.parse("der zweite Anime von Dienstag", today)
        ref.ordinal shouldBe 2; ref.weekday shouldBe DayOfWeek.TUESDAY
        (ReferenceResolver.resolve(ref, memory(), "anime") as Resolution.Items).items.map { it.id } shouldBe listOf("id-B")
    }
    "all of Tuesday" {
        val ref = ReferenceParser.parse("markier alle von Dienstag als gesehen", today)
        (ReferenceResolver.resolve(ref, memory(), "anime") as Resolution.Items).items.size shouldBe 3
    }
    "english wording" {
        val ref = ReferenceParser.parse("mark the third one from Tuesday", today)
        (ReferenceResolver.resolve(ref, memory(), "anime") as Resolution.Items).items.map { it.id } shouldBe listOf("id-C")
    }
    "without a day the newest list is meant, and one item needs no ordinal" {
        val ref = ReferenceParser.parse("den von eben", today)
        ref.recent shouldBe true
        (ReferenceResolver.resolve(ref, memory(), "anime") as Resolution.Items).items.map { it.id } shouldBe listOf("id-D")
    }
    "several fit and nothing narrows it: ask" {
        val ref = ReferenceParser.parse("markier den Anime von Dienstag", today)
        (ReferenceResolver.resolve(ref, memory(), "anime") is Resolution.Ambiguous) shouldBe true
    }
    "an ordinal beyond the list or an unknown day is not found" {
        ReferenceResolver.resolve(ReferenceParser.parse("der fünfte von Dienstag", today), memory(), "anime") shouldBe Resolution.NotFound
        ReferenceResolver.resolve(ReferenceParser.parse("der erste von Freitag", today), memory(), "anime") shouldBe Resolution.NotFound
    }
    "yesterday means the list about yesterday" {
        val ref = ReferenceParser.parse("der erste von gestern", today)
        (ReferenceResolver.resolve(ref, memory(), "anime") as Resolution.Items).items.map { it.id } shouldBe listOf("id-D")
    }
    "memory expires and carries single values" {
        var t = 0L
        val m = WorkingMemory({ t }, ttlMs = 1000)
        m.remember("anime", listOf(anime("A")), tuesday); m.put("place", "Beispielstadt")
        m.get("place") shouldBe "Beispielstadt"
        t = 2000
        m.lists().isEmpty() shouldBe true
        m.get("place") shouldBe null
    }
    "a plain sentence has no reference" {
        ReferenceParser.parse("wie wird das Wetter", today).isEmpty shouldBe true
    }
})
