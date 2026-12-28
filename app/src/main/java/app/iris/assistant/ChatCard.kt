package app.iris.assistant

import java.time.LocalDateTime

/**
 * What an answer can show besides its sentence. Cards carry only data (never UI), so the assistant stays free of screens
 * and the chat decides how to draw each one. What is shown need not be what is said: [Reply.spoken] may be shorter.
 */
sealed interface ChatCard {
    /** Iris-owned entries; opening this card never hands private data to an external task app. */
    data class LocalItems(val title: String, val items: List<Item>, val more: Int = 0, val kind: String = "REMINDER") : ChatCard {
        /** [dueAt] is set for timers only: the card then counts down, measured from [startedAt]. [steps]: a sequence, whose end is only guessed there. */
        data class Item(val id: String, val title: String, val detail: String, val dueAt: Long? = null, val startedAt: Long = 0, val done: Boolean = false, val steps: Boolean = false)
    }

    /** Timers and reminders that will not ring as asked: what became of them, and the way to the setting that is in the way. */
    data class Ring(val findings: Set<app.iris.local.RingFinding>) : ChatCard

    /**
     * The user stopped the work, and Iris did not get to say how far she was: the app shows what was [done] and what may have been
     * ([maybe]), in words of its own. It is a notice, not a bubble, because nobody says it. [more]: the line for what has no room.
     */
    data class Stopped(val title: String, val done: List<String> = emptyList(), val maybe: List<String> = emptyList(), val more: String? = null) : ChatCard {
        /** All of it in one sentence, for the conversation the model and the log keep. */
        val told: String get() = "($title" + (done + maybe + listOfNotNull(more)).joinToString(", ").let { if (it.isEmpty()) "" else " $it" } + ")"
    }

    /** Iris may not read the notifications of other apps, which the last request needed. */
    data object NotificationAccess : ChatCard

    data class Tasks(val title: String, val items: List<Item>, val more: Int = 0) : ChatCard {
        data class Item(val id: Long, val title: String, val list: String?, val due: String?)
    }

    /** A short list of shows (airing today, still to watch ...). Opening an item goes to [Item.url]. */
    data class MediaList(val title: String, val items: List<Item>, val more: Int = 0) : ChatCard {
        data class Item(val title: String, val subtitle: String, val cover: String?, val url: String?)
    }

    /** One place's weather as the chat draws it: a moving backdrop for [kind] with the numbers on top. */
    data class Weather(
        val city: String,
        val period: String,
        val kind: WeatherKind,
        val condition: String,
        val temperature: String,
        val range: String?,
        val rainChance: Int?,
        /** [temperature] is the day's lowest and highest because the one there is now is not known; it needs more room. */
        val temperatureIsRange: Boolean = false,
    ) : ChatCard

    /**
     * The next hours of one place as a line chart. Only hours the weather source really sent are in [points]; [missingHours]
     * counts the hours inside the covered span that it did not send (the chart shows a break there, never a guess).
     */
    data class WeatherHourly(val city: String, val points: List<Point>, val missingHours: Int, val unit: String = "°C") : ChatCard {
        data class Point(val hourOffset: Int, val hour: String, val temperature: Int, val temperatureText: String, val kind: WeatherKind, val rain: Int?, /** With its day: the hours can go past midnight. */ val at: LocalDateTime)
        /** The same values in words, for screen readers. */
        val dominantKind: WeatherKind get() = WeatherKind.dominant(points.map { it.kind }) ?: WeatherKind.CLOUD
        fun description(): String = points.joinToString("; ") { "${it.hour}: ${it.temperatureText}" + (it.rain?.let { r -> ", $r %" } ?: "") }
    }

    /** The "my day" panel (weather, appointments, next alarm) as an answer to "overview of the day": the same card the start screen shows. */
    data class Overview(val glance: app.iris.skills.Glance) : ChatCard

    /** The coming days of one place: temperature range and rain chance as a small chart. [highlight] marks the day(s) the question was about. */
    data class WeatherWeek(val city: String, val title: String, val days: List<Day>) : ChatCard {
        /** The backdrop: the weather that holds on most of the shown days. */
        val dominantKind: WeatherKind get() = WeatherKind.dominant(days.map { it.kind }) ?: WeatherKind.CLOUD
        data class Day(val label: String, val kind: WeatherKind, val high: String?, val low: String?, val rain: Int?, val highlight: Boolean)
    }

    /** People (with one number each) to choose from for "call X". Tapping one opens the dialer with that number. */
    data class Contacts(val entries: List<Entry>) : ChatCard {
        data class Entry(val name: String, val number: String, val label: String?, val photo: String?)
    }

    /** Appointments of a day (or days) as a calendar card. [entries] empty means a free day. */
    data class Agenda(val title: String, val entries: List<Entry>, val more: Int = 0) : ChatCard {
        data class Entry(val title: String, val time: String?, val allDay: Boolean)
    }

    /** The user's favorite apps and websites; tapping one opens it. */
    data class Apps(val items: List<Item>) : ChatCard {
        data class Item(val name: String, val phrase: String?, val packageName: String?, val url: String?)
    }

    /** Lyrics over the blurred cover of the song. */
    data class Lyrics(val title: String, val artist: String, val cover: String?, val text: String) : ChatCard

    /** A small status: flashlight, battery, time, alarm, timer, calculation. [value] 0..1 draws a ring (battery). */
    data class Status(val kind: StatusKind, val title: String, val detail: String? = null, val value: Float? = null) : ChatCard

    /** School timetable as a table: time on the left, a block per lesson, gaps shown as breaks. */
    data class Timetable(val days: List<Day>) : ChatCard {
        data class Day(val label: String, val rows: List<Row>)
        sealed interface Row {
            data class Lesson(val start: String, val end: String, val subject: String, val room: String?, val state: LessonMark, val info: String?, val dim: Boolean = false, val durationMinutes: Int = 0) : Row
            data class Pause(val minutes: Int) : Row
            /** An event or exam with the lessons it replaced shown beside it (asked for: "what would I have had otherwise"). */
            data class Parallel(val main: Lesson, val others: List<Lesson>) : Row
        }
    }

    /** Where to go: the room big in the middle, the subject on top, teacher and time below; a cancelled lesson shows that instead. */
    data class Room(val label: String, val subject: String, val room: String?, val teacher: String?, val time: String, val mark: LessonMark, val note: String?) : ChatCard
    data class Lesson(val label: String, val date: String, val subject: String, val start: String, val end: String,
        val room: String?, val teacher: String?, val mark: LessonMark, val note: String?) : ChatCard

    /** Homework per subject. */
    data class Homework(val items: List<Item>) : ChatCard {
        data class Item(val subject: String, val text: String, val due: String?, val done: Boolean)
    }

    /** Exams with date, time and room. */
    data class Exams(val items: List<Item>) : ChatCard {
        data class Item(val date: String, val time: String?, val subject: String, val name: String?, val room: String?)
    }

    /** The school's own messages (WebUntis inbox). */
    data class Messages(val items: List<Item>) : ChatCard {
        data class Item(val subject: String, val sender: String?, val date: String?, val preview: String?, val unread: Boolean)
    }

    /** An app that was opened (or asked to open), with its own icon. */
    data class OpenedApp(val label: String, val packageName: String?, val detail: String?) : ChatCard
}

enum class WeatherKind { SUN, CLOUD, RAIN, STORM, SNOW, FOG;
    companion object {
        /**
         * The weather that is most common in [kinds] (5 rainy days of 7 give RAIN), for the backdrop of a card that covers several
         * days or hours. A tie goes to the more eventful weather; no values give null.
         */
        fun dominant(kinds: List<WeatherKind>): WeatherKind? {
            val order = listOf(STORM, SNOW, RAIN, FOG, CLOUD, SUN)
            return kinds.groupingBy { it }.eachCount().entries.maxWithOrNull(compareBy({ it.value }, { -order.indexOf(it.key) }))?.key
        }
    }
}

enum class StatusKind { FLASHLIGHT_ON, FLASHLIGHT_OFF, BATTERY, TIME, ALARM, TIMER, CALCULATION }

enum class LessonMark { REGULAR, CANCELLED, CHANGED, SPECIAL, EXAM, TRIP }
