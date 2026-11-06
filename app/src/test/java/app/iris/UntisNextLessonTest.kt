package app.iris

import app.iris.skills.NextSchoolLesson
import app.iris.skills.SchoolSchedule
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import org.stypox.dicio.iris.untis.*

/** Phrases from feedback; all lesson data below is invented, never a copy of a user's timetable. */
class UntisNextLessonTest : StringSpec({
    val today = LocalDate.parse("2026-11-05")
    fun l(name: String, start: String, end: String, date: LocalDate = today, state: LessonState = LessonState.REGULAR, room: String = "R201") =
        UntisLesson(date, LocalTime.parse(start), LocalTime.parse(end), name, room, "Example teacher", "", state, "")
    "before the first lesson select just that lesson" {
        val a=l("Example A","09:00","09:45");val b=l("Example B","10:00","10:45")
        NextSchoolLesson.select(listOf(b,a),emptyList(),today.atTime(8,0),false)?.lesson shouldBe a
    }
    "next skips the running lesson while current keeps it" {
        val a=l("Example A","09:00","09:45");val b=l("Example B","10:00","10:45")
        NextSchoolLesson.select(listOf(a,b),emptyList(),today.atTime(9,30),false)?.lesson shouldBe b
        NextSchoolLesson.select(listOf(a,b),emptyList(),today.atTime(9,30),true)?.lesson shouldBe a
    }
    "after school select the next actual day without inventing weekend lessons" {
        val friday=l("Example Friday","09:00","09:45",today.plusDays(1))
        val monday=l("Example Monday","09:00","09:45",today.plusDays(4))
        NextSchoolLesson.select(listOf(friday,monday),emptyList(),today.atTime(18,0),false)?.lesson shouldBe friday
        NextSchoolLesson.select(listOf(friday,monday),emptyList(),today.plusDays(1).atTime(18,0),false)?.lesson shouldBe monday
    }
    "a cancelled next lesson is reported as cancelled and never replaced by a later one" {
        val cancelled=l("Example cancelled","09:00","09:45",state=LessonState.CANCELLED)
        val actual=l("Example actual","10:00","10:45")
        NextSchoolLesson.select(listOf(cancelled,actual),emptyList(),today.atTime(8,0),false)?.lesson shouldBe cancelled
    }
    "a lesson that is mostly over is no longer now" {
        val a=l("Example A","09:00","09:45");val b=l("Example B","09:50","10:35")
        NextSchoolLesson.select(listOf(a,b),emptyList(),today.atTime(9,40),true)?.lesson shouldBe b
        NextSchoolLesson.select(listOf(a,b),emptyList(),today.atTime(9,20),true)?.lesson shouldBe a
    }
    "a trip word in the info of an ordinary lesson does not hide the overlapping lesson" {
        val bio=l("Biologie","09:00","09:45").copy(info="Besuch im Labor")
        val chem=l("Chemie","09:00","09:45")
        SchoolSchedule.day(listOf(bio,chem),emptyList(),today).map { it.lesson.subject }.toSet() shouldBe setOf("Biologie","Chemie")
    }
    "a short overlap with an event leaves the ordinary lesson visible" {
        val trip=l("Ausflug","09:00","09:15",state=LessonState.IRREGULAR,room="")
        val math=l("Mathe","09:00","09:45")
        SchoolSchedule.day(listOf(trip,math),emptyList(),today).map { it.lesson.subject }.toSet() shouldBe setOf("Ausflug","Mathe")
    }
    "an exam is the next lesson and its room is said once" {
        val exam=UntisExam(today,LocalTime.parse("09:00"),LocalTime.parse("11:00"),"Example exam","Example","R301,R301,R301,R301,R301")
        val result=NextSchoolLesson.select(listOf(l("Replaced","09:00","09:45")),listOf(exam),today.atTime(8,0),false)!!
        result.lesson.state shouldBe LessonState.EXAM
        result.lesson.room shouldBe "R301"
    }
})
