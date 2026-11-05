package app.iris

import app.iris.skills.NextSchoolLesson
import app.iris.skills.SchoolSchedule
import app.iris.skills.TrackerCommands
import app.iris.skills.TrackerRequest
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
    "English next-lesson phrases request one lesson" {
        listOf("my next lesson", "My next lesson.", "What is my next lesson?", "Show me my next hour", "Show me my next timetable.").forEach {
            UntisCommands.parse(it,today)?.view shouldBe UntisView.NEXT_LESSON
        }
    }
    "room phrases from feedback request a room rather than anime or a timetable" {
        listOf("Wo ist mein nächster Raum?", "Next room.", "My Room", "Where do I have to go?", "Show me my next groom.", "Which classroom is next?").forEach {
            UntisCommands.parse(it,today)?.view shouldBe UntisView.ROOM
        }
    }
    "room directions preserve next while explicit now and my room allow running lessons" {
        UntisCommands.parse("Which room do I have to go to?",today)?.current shouldBe false
        UntisCommands.parse("Where do I have to go?",today)?.current shouldBe false
        UntisCommands.parse("In welchen Raum muss ich aktuell?",today)?.current shouldBe true
        UntisCommands.parse("My room",today)?.current shouldBe true
        UntisCommands.parse("My next room",today)?.current shouldBe false
    }
    "German single-lesson questions are supported independently of phone language" {
        listOf("Was ist meine nächste Stunde?", "Zeige meine nächste Unterrichtsstunde", "Meine nächste Stunde", "Nächste Stunde").forEach {
            UntisCommands.parse(it,today)?.view shouldBe UntisView.NEXT_LESSON
        }
    }
    "a class test is an exam with one upcoming result" {
        val request = UntisCommands.parse("Show my next Class Test.",today)
        request?.view shouldBe UntisView.EXAMS
        request?.single shouldBe true
        UntisCommands.parse("Klausur",today)?.single shouldBe false
    }
    "time table with a space retains its day" {
        val request = UntisCommands.parse("Time table for tomorrow.",today)
        request?.view shouldBe UntisView.TIMETABLE
        request?.from shouldBe today.plusDays(1)
    }
    "an ambiguous STT follow-up is accepted only in school context" {
        UntisCommands.parse("We have to go.",today) shouldBe null
        UntisCommands.parse("We have to go.",today,schoolContext=true)?.view shouldBe UntisView.ROOM
        UntisCommands.parse("groom",today) shouldBe null
    }
    "show as a verb cannot turn rooms classes or hours into anime" {
        listOf("Show my next Class Test", "Show me my next groom", "Show me my next hour", "Show me my next room", "Show my next lesson").forEach {
            TrackerCommands.parse(it,"en",today) shouldBe null
        }
        TrackerCommands.parse("Show my next anime", "en", today) shouldBe TrackerRequest.Next
    }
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
    "natural German and English room and lesson phrasings are understood" {
        listOf("Was ist der nächste Raum, wo ich hin muss?", "Wie finde ich den nächsten Raum", "Wo muss ich als nächstes hin", "Wo muss ich jetzt hin",
            "Welcher Raum ist der nächste", "Nächster Raum", "Which room is next").forEach {
            UntisCommands.parse(it,today)?.view shouldBe UntisView.ROOM
        }
        listOf("Nächste Lesson", "Nächste Stunde", "Was ist die nächste Stunde", "Was habe ich als nächstes", "Welche Stunde habe ich als nächstes", "Next lesson").forEach {
            UntisCommands.parse(it,today)?.view shouldBe UntisView.NEXT_LESSON
        }
    }
    "a dated room question does not silently query today" {
        val r=UntisCommands.parse("My next room tomorrow",today)
        r?.view shouldBe UntisView.ROOM
        r?.from shouldBe today.plusDays(1)
        r?.to shouldBe today.plusDays(1)
    }
    "weather for the next hour is not a school question" {
        UntisCommands.parse("Weather for the next hour",today) shouldBe null
    }
})
