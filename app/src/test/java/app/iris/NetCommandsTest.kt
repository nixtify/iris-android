package app.iris

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import java.time.LocalDate
import org.stypox.dicio.iris.nlu.IntentKind
import org.stypox.dicio.iris.nlu.IntentRouter
import org.stypox.dicio.iris.nlu.NetCommands
import org.stypox.dicio.iris.untis.UntisCommands
import org.stypox.dicio.iris.untis.UntisView

class NetCommandsTest : StringSpec({
    val today = LocalDate.of(2026, 11, 5)
    fun c(label: String, text: String) = NetCommands.canonical(label, text)!!

    "school intents produce sentences the school parser reads as that view" {
        UntisCommands.parse(c("school_next_lesson", "was kommt als nächstes"), today)?.view shouldBe UntisView.NEXT_LESSON
        UntisCommands.parse(c("school_room", "wo muss ich hin"), today)?.view shouldBe UntisView.ROOM
        UntisCommands.parse(c("school_exams", "sind bald klassenarbeiten geplant"), today)?.view shouldBe UntisView.EXAMS
        UntisCommands.parse(c("school_cancelled", "fällt was aus"), today)?.view shouldBe UntisView.CANCELLED
        UntisCommands.parse(c("school_homework", "was ist bis morgen aufzugeben"), today)?.view shouldBe UntisView.HOMEWORK
        UntisCommands.parse(c("school_messages", "was gibt es neues von der schule"), today)?.view shouldBe UntisView.MESSAGES
        UntisCommands.parse(c("school_timetable", "was habe ich übermorgen"), today)?.view shouldBe UntisView.TIMETABLE
    }
    "general intents produce sentences the router reads" {
        IntentRouter.route(c("weather", "wird es heute abend noch nass"), "de", today)?.kind shouldBe IntentKind.WEATHER
        IntentRouter.route(c("time", "got the time"), "en", today)?.kind shouldBe IntentKind.TIME
        IntentRouter.route(c("date", "welcher tag ist heute"), "de", today)?.kind shouldBe IntentKind.DATE
        IntentRouter.route(c("alarm_next", "wann geht mein wecker"), "de", today)?.kind shouldBe IntentKind.ALARM_NEXT
        IntentRouter.route(c("alarm_list", "was für wecker habe ich"), "de", today)?.kind shouldBe IntentKind.ALARM_LIST
        IntentRouter.route(c("timer_set", "drei minuten"), "de", today)?.kind shouldBe IntentKind.TIMER_SET
        IntentRouter.route(c("timer_cancel", "hör auf damit"), "de", today)?.kind shouldBe IntentKind.TIMER_CANCEL
        IntentRouter.route(c("calendar_query", "habe ich morgen etwas vor"), "de", today)?.kind shouldBe IntentKind.CALENDAR_QUERY
        IntentRouter.route(c("calendar_create", "neuer termin morgen um 15 uhr"), "de", today)?.kind shouldBe IntentKind.CALENDAR_CREATE
    }
    "keywords already in the sentence are not doubled, and the details stay" {
        c("weather", "wie wird das wetter in berlin") shouldBe "wie wird das wetter in berlin"
        c("timer_set", "timer for 10 minutes") shouldBe "timer for 10 minutes"
        c("calendar_query", "habe ich morgen etwas vor") shouldBe "calendar habe ich morgen etwas vor"
    }
    "a task keeps only its title" {
        c("tasks_create", "Create a task. Döner kaufen.") shouldBe "add a task Döner kaufen"
        NetCommands.canonical("tasks_create", "task") shouldBe null
    }
    "none and unknown labels run nothing" {
        NetCommands.canonical("none", "wer erfand das radio") shouldBe null
        NetCommands.canonical("unknown_label", "x") shouldNotBe "x"
    }
    "the fixed commands are fixed" {
        c("flashlight_off", "schlig off") shouldBe "flashlight off"
        c("music_next", "überspring das") shouldBe "next song"
    }
})
