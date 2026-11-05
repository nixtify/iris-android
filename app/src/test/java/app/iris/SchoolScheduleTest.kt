package app.iris

import app.iris.skills.SchoolSchedule
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import java.time.LocalDate
import java.time.LocalTime
import org.stypox.dicio.iris.untis.LessonState
import org.stypox.dicio.iris.untis.UntisCommands
import org.stypox.dicio.iris.untis.UntisExam
import org.stypox.dicio.iris.untis.UntisLesson

class SchoolScheduleTest : StringSpec({
    val date = LocalDate.parse("2026-11-05")
    fun lesson(name: String, start: String, end: String, state: LessonState = LessonState.REGULAR, room: String = "101") =
        UntisLesson(date, LocalTime.parse(start), LocalTime.parse(end), name, room, "Example teacher", "", state, "")
    "exams hide overlapping regular and cancelled lessons but retain alternatives" {
        val exam = lesson("Math", "08:00", "11:00", LessonState.EXAM)
        val normal = lesson("English", "08:00", "08:45")
        val cancelled = lesson("History", "09:00", "09:45", LessonState.CANCELLED)
        val after = lesson("Art", "11:00", "11:45")
        val result = SchoolSchedule.day(listOf(normal, exam, after, cancelled), emptyList(), date)
        result.map { it.lesson.subject } shouldBe listOf("Math", "Art")
        result.first().replaced.map { it.subject } shouldBe listOf("English", "History")
    }
    "adjacent exam parts merge despite interleaved replaced lessons" {
        val result = SchoolSchedule.day(listOf(lesson("Math", "08:00", "09:30", LessonState.EXAM),
            lesson("English", "08:00", "08:45"), lesson("Math", "09:40", "11:00", LessonState.EXAM)), emptyList(), date)
        result.size shouldBe 1
        SchoolSchedule.durationMinutes(result.single().lesson) shouldBe 180
    }
    "separate exams of the same subject are not stretched across a whole day" {
        SchoolSchedule.day(listOf(lesson("Math", "08:00", "09:00", LessonState.EXAM), lesson("Math", "14:00", "15:00", LessonState.EXAM)), emptyList(), date).size shouldBe 2
    }
    "a thirty minute school recess does not split one exam" {
        val result = SchoolSchedule.day(listOf(lesson("Math", "08:00", "10:15", LessonState.EXAM),
            lesson("Math", "10:45", "12:15", LessonState.EXAM)), emptyList(), date)
        result.size shouldBe 1
        result.single().lesson.end shouldBe LocalTime.parse("12:15")
    }
    "REST exams override regular lessons and retain their actual room" {
        val exam = UntisExam(date, LocalTime.parse("08:00"), LocalTime.parse("10:00"), "Math", "Exam", "Raum 202, 202, 202")
        val result = SchoolSchedule.day(listOf(lesson("English", "08:00", "08:45")), listOf(exam), date)
        result.single().lesson.room shouldBe "202"
        result.single().replaced.size shouldBe 1
    }
    "a known timetable exam does not hide an unrelated REST exam later that day" {
        val result = SchoolSchedule.day(listOf(lesson("Math", "08:00", "09:00", LessonState.EXAM)),
            listOf(UntisExam(date, LocalTime.parse("11:00"), LocalTime.parse("12:00"), "Art", "Exam", "303")), date)
        result.size shouldBe 2
    }
    "a trip replaces lessons only on its own date and preserves its full duration" {
        val trip = lesson("Ausflug", "08:00", "15:00", LessonState.IRREGULAR, "")
        val result = SchoolSchedule.day(listOf(trip, lesson("Math", "09:00", "09:45"), lesson("Other day", "09:00", "09:45").copy(date = date.plusDays(1))), emptyList(), date)
        result.single().replaced.map { it.subject } shouldBe listOf("Math")
        SchoolSchedule.durationMinutes(result.single().lesson) shouldBe 420
    }
    "a cancelled trip does not displace an actual lesson" {
        val result = SchoolSchedule.day(listOf(lesson("Ausflug", "08:00", "12:00", LessonState.CANCELLED, ""), lesson("Math", "09:00", "09:45")), emptyList(), date)
        result.size shouldBe 2
    }
    "room lists preserve distinct rooms and say repeated rooms once" {
        SchoolSchedule.rooms("Raum 203, 203;203 | 203\n203") shouldBe "203"
        SchoolSchedule.rooms("A 101, A 101, B 202") shouldBe "A 101, B 202"
        SchoolSchedule.rooms("Room 101, 101") shouldBe "101"
    }
    "a request for replaced lessons retains tomorrow in German and English" {
        listOf("Welche Stunden hätte ich morgen sonst?", "What lessons would I have tomorrow otherwise?").forEach {
            UntisCommands.parse(it, date)?.from shouldBe date.plusDays(1)
            UntisCommands.parse(it, date)?.alternatives shouldBe true
        }
    }
})
