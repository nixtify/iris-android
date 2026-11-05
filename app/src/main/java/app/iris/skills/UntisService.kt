package app.iris.skills

import android.content.Context
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import org.stypox.dicio.iris.untis.LessonState
import org.stypox.dicio.iris.untis.UntisClient
import org.stypox.dicio.iris.untis.UntisException
import org.stypox.dicio.iris.untis.UntisExam
import org.stypox.dicio.iris.untis.UntisFailure
import org.stypox.dicio.iris.untis.UntisHomework
import org.stypox.dicio.iris.untis.UntisLesson
import org.stypox.dicio.iris.untis.UntisPrefs
import org.stypox.dicio.iris.untis.UntisRequest
import org.stypox.dicio.iris.untis.UntisSchool
import org.stypox.dicio.iris.untis.UntisView
import app.iris.assistant.ChatCard
import app.iris.assistant.LessonMark

/**
 * School timetable, homework and exams from the user's own WebUntis account. One question is one short login, one
 * data call and a logout; nothing is cached or kept in the background. WebUntis publishes no official student API and a
 * school may switch access off, so every failure is named, never turned into "no lessons".
 */
/** What a school question comes back with: the full [text], a short [spoken] form (subject names only) and a [card]. */
data class UntisAnswer(val text: String, val spoken: String?, val card: ChatCard?)

class UntisService(private val context: Context) {
    private val client = UntisClient()

    val configured: Boolean get() = UntisPrefs.configured(context)
    val server: String get() = UntisPrefs.server(context)
    val school: String get() = UntisPrefs.school(context)
    val user: String get() = UntisPrefs.user(context)

    /** @throws IllegalArgumentException when a field is unusable; nothing is stored then. */
    fun save(server: String, school: String, user: String, password: String) = UntisPrefs.save(context, server, school, user, password)
    fun clear() = UntisPrefs.clear(context)

    suspend fun searchSchools(query: String): List<UntisSchool> = try { client.searchSchools(query) } catch (_: UntisException) { emptyList() }

    /** A real login, nothing else. Null means it worked. */
    suspend fun check(): UntisFailure? {
        if (!configured) return UntisFailure.SETUP
        return try {
            val s = client.login(server, school, user, requireNotNull(UntisPrefs.password(context)))
            client.logout(s)
            null
        } catch (e: UntisException) { e.failure }
    }

    suspend fun answer(request: UntisRequest, locale: Locale): String = answerStructured(request, locale).text

    suspend fun answerStructured(request: UntisRequest, locale: Locale): UntisAnswer {
        val en = locale.language != "de"
        if (!configured) return UntisAnswer(failureText(UntisFailure.SETUP, en), null, null)
        var session: UntisClient.Session? = null
        return try {
            val s = client.login(server, school, user, requireNotNull(UntisPrefs.password(context)))
            session = s
            when (request.view) {
                UntisView.TIMETABLE, UntisView.CANCELLED -> {
                    val to = minOf(request.to, request.from.plusDays(13))
                    val lessons = client.timetable(s, request.from, to)
                    // Exams and trips can run at the same time as lessons; they are fetched fresh with them.
                    val exams = try { client.exams(s, request.from, to) } catch (_: UntisException) { emptyList() }
                    UntisAnswer(timetableText(lessons, request.view, en, locale), timetableSpoken(lessons, request, locale), timetableCard(lessons, request.view, locale, exams, request.alternatives))
                }
                UntisView.HOMEWORK -> {
                    val items = client.homework(s, request.from, request.to).filter { h -> !request.explicit || h.dueDate == null || h.dueDate in request.from..request.to }
                    UntisAnswer(homeworkText(items, en, locale), homeworkSpoken(items, locale), homeworkCard(items, locale))
                }
                UntisView.EXAMS -> {
                    val items = client.exams(s, request.from, request.to).filter { it.date in request.from..request.to }
                    UntisAnswer(examsText(items, en, locale), examsSpoken(items, locale), examsCard(items, locale))
                }
                UntisView.ROOM -> roomAnswer(
                    client.timetable(s, LocalDate.now(), LocalDate.now()),
                    try { client.exams(s, LocalDate.now(), LocalDate.now()) } catch (_: UntisException) { emptyList() },
                    request.current, en,
                )
                UntisView.MESSAGES -> {
                    val items = client.messages(s)
                    UntisAnswer(messagesText(items, en), messagesSpoken(items, en), messagesCard(items, locale))
                }
            }
        } catch (e: UntisException) {
            UntisAnswer(failureText(e.failure, en), null, null)
        } finally {
            session?.let { runCatching { client.logout(it) } }
        }
    }

    fun failureText(f: UntisFailure, en: Boolean): String = when (f) {
        UntisFailure.SETUP -> if (en) "Untis is not set up yet. Enter server, school, user and password in Settings, Services." else "Untis ist noch nicht eingerichtet. Trage Server, Schule, Benutzer und Passwort unter Einstellungen, Dienste ein."
        UntisFailure.LOGIN -> if (en) "Untis rejected the login. Check school, user and password in Settings, Services." else "Untis hat die Anmeldung abgelehnt. Prüfe Schule, Benutzer und Passwort unter Einstellungen, Dienste."
        UntisFailure.NETWORK -> if (en) "I could not reach the Untis server. Check your connection." else "Ich habe den Untis-Server nicht erreicht. Prüfe deine Verbindung."
        UntisFailure.BLOCKED -> if (en) "This school does not allow this kind of access." else "Diese Schule erlaubt diesen Zugriff nicht."
        UntisFailure.NO_RIGHT -> if (en) "Untis does not give this account access to that data." else "Untis gibt diesem Konto für diese Daten keinen Zugriff."
        UntisFailure.FAILED -> if (en) "Untis answered in a way I could not read." else "Untis hat in einer Form geantwortet, die ich nicht lesen kann."
    }

    // --- text ------------------------------------------------------------------------------------

    private fun day(d: LocalDate, locale: Locale) = d.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale))
    private fun hm(t: java.time.LocalTime) = ClockFormat.format(context, t, Locale.getDefault())

    private fun timetableText(lessons: List<UntisLesson>, view: UntisView, en: Boolean, locale: Locale): String {
        val shown = if (view == UntisView.CANCELLED) lessons.filter { it.state != LessonState.REGULAR } else lessons
        if (view == UntisView.CANCELLED && shown.isEmpty()) return if (en) "Untis reports no cancelled or changed lessons in this period." else "Untis meldet in diesem Zeitraum keine Ausfälle oder Änderungen."
        if (lessons.isEmpty()) return if (en) "Untis reports no lessons in this period." else "Untis meldet in diesem Zeitraum keine Stunden."
        return shown.groupBy { it.date }.toSortedMap().entries.joinToString("\n\n") { (d, list) ->
            day(d, locale) + "\n" + list.sortedBy { it.start }.joinToString("\n") { l ->
                val state = when (l.state) {
                    LessonState.CANCELLED -> if (en) " – cancelled" else " – Ausfall"
                    LessonState.CHANGED -> if (en) " – changed" else " – geändert"
                    LessonState.IRREGULAR -> if (en) " – special" else " – Sonderstunde"
                    LessonState.EXAM -> if (en) " – exam" else " – Klausur"
                    LessonState.REGULAR -> ""
                }
                val detail = listOf(l.room, l.teacher).filter { it.isNotBlank() }.joinToString(", ")
                "${hm(l.start)}–${hm(l.end)} ${l.subject}${if (detail.isNotEmpty()) " ($detail)" else ""}$state" + if (l.info.isNotBlank()) " · ${l.info}" else ""
            }
        }
    }

    private fun homeworkText(items: List<UntisHomework>, en: Boolean, locale: Locale): String {
        if (items.isEmpty()) return if (en) "Untis shows no homework for this period." else "Untis zeigt für diesen Zeitraum keine Hausaufgaben."
        return items.joinToString("\n") { h ->
            val due = h.dueDate?.let { (if (en) " (due " else " (fällig ") + day(it, locale) + ")" }.orEmpty()
            "• ${h.subject}: ${h.text}$due" + if (h.completed) (if (en) " – done" else " – erledigt") else ""
        }
    }

    private fun examsText(items: List<UntisExam>, en: Boolean, locale: Locale): String {
        if (items.isEmpty()) return if (en) "Untis shows no exams for this period." else "Untis zeigt für diesen Zeitraum keine Klausuren."
        return items.sortedBy { it.date }.joinToString("\n") { x ->
            val time = x.start?.let { " ${hm(it)}" + (x.end?.let { e -> "–${hm(e)}" } ?: "") }.orEmpty()
            "• ${day(x.date, locale)}$time: ${x.subject}${if (x.name.isNotBlank()) " – ${x.name}" else ""}${if (x.rooms.isNotBlank()) " (${x.rooms})" else ""}"
        }
    }

    /**
     * Which room to go to: the next lesson, or (when asked "now") the running one unless it is mostly over. Exams beat the
     * lessons they overlap; a trip or an exam without a room says so and never falls back to another lesson; a cancelled
     * lesson says that. Always fresh data.
     */
    private fun roomAnswer(all: List<UntisLesson>, exams: List<UntisExam>, current: Boolean, en: Boolean): UntisAnswer {
        val now = java.time.LocalTime.now()
        val slots = slotsOf(all, exams)
        val allDayExams = exams.filter { it.date == LocalDate.now() && (it.start == null || it.end == null) }
        val examNote = allDayExams.takeIf { it.isNotEmpty() }?.let { list ->
            (if (en) "Today there is also an exam in " else "Heute steht außerdem eine Klausur an in ") + joinNames(list.map { spokenSubject(it.subject) }.distinct(), en) + "."
        }
        if (slots.isEmpty() || now.isAfter(slots.last().end)) {
            val say = (if (en) "You have no more lessons today." else "Du hast heute keinen Unterricht mehr.") + (examNote?.let { " $it" } ?: "")
            return UntisAnswer(say, say, null)
        }
        val running = slots.firstOrNull { !now.isBefore(it.start) && now.isBefore(it.end) }
        val firstOfDay = now.isBefore(slots.first().start)
        val pick: Slot?
        val label: String
        val nextWord = if (en) "Next lesson" else "Nächste Stunde"
        if (current) {
            if (running == null && firstOfDay) { pick = slots.first(); label = if (en) "First lesson" else "Erste Stunde" }
            else if (running != null) {
                val total = java.time.Duration.between(running.start, running.end).seconds.coerceAtLeast(1)
                val done = java.time.Duration.between(running.start, now).seconds
                if (done * 2 > total) { pick = slots.firstOrNull { it.start.isAfter(now) }; label = nextWord } else { pick = running; label = if (en) "Now" else "Jetzt" }
            } else { pick = slots.firstOrNull { it.start.isAfter(now) }; label = nextWord }
        } else {
            pick = if (firstOfDay) slots.first() else slots.firstOrNull { it.start.isAfter(now) }
            label = if (firstOfDay) (if (en) "First lesson" else "Erste Stunde") else nextWord
        }
        if (pick == null) {
            val say = (if (en) "You have no further lesson today." else "Du hast heute keine weitere Stunde.") + (examNote?.let { " $it" } ?: "")
            return UntisAnswer(say, say, null)
        }
        val name = spokenSubject(pick.subject)
        val time = hm(pick.start) + "–" + hm(pick.end)
        val tail = examNote?.let { " $it" }.orEmpty()
        val say = when (pick.mark) {
            LessonMark.CANCELLED -> if (en) "$name is cancelled. There is no room." else "$name fällt aus. Es gibt keinen Raum."
            LessonMark.TRIP -> if (en) "$name takes place away from school, there is no room." else "$name findet außerhalb der Schule statt, es gibt keinen Raum."
            LessonMark.EXAM -> if (pick.room != null) (if (en) "Exam in $name, room ${pick.room}." else "Klausur in $name, Raum ${pick.room}.")
                else (if (en) "Exam in $name, but no room is entered yet." else "Klausur in $name, aber es ist noch kein Raum eingetragen.")
            else -> if (pick.room == null) (if (en) "I find no room for $name." else "Für $name finde ich keinen Raum.")
                else if (en) "Room ${pick.room}, $name." else "Raum ${pick.room}, $name."
        } + tail
        val cardLabel = when (pick.mark) { LessonMark.EXAM -> if (en) "Exam" else "Klausur"; LessonMark.TRIP -> if (en) "Trip" else "Ausflug"; else -> label }
        return UntisAnswer(say, say, ChatCard.Room(cardLabel, displaySubject(pick.subject), pick.room.takeIf { pick.mark != LessonMark.CANCELLED && pick.mark != LessonMark.TRIP }, pick.teacher, time, pick.mark, pick.info))
    }

    // --- short spoken forms and cards ---------------------------------------------------------------

    /** "Mathematik LK1" -> "Mathematik": course markers and numbers are not said. */
    private fun spokenSubject(raw: String): String {
        // Untis often writes "D  G2 (Deutsch GK 2)": the long name in brackets is the one to say.
        val long = Regex("\\(([^)]+)\\)").find(raw)?.groupValues?.get(1) ?: raw
        return long.replace(Regex("(?iu)\\s*\\b(?:LK|GK|Leistungskurs|Grundkurs|Kurs)\\s*\\d*\\b"), "").replace(Regex("\\s+\\d+$"), "").replace(Regex("\\s*[-/]\\s*\\d+$"), "").replace(Regex("\\s+"), " ").trim().ifBlank { raw.trim() }
    }

    /** For cards: the long name from the brackets, with its course marker ("Deutsch GK 2"). */
    private fun displaySubject(raw: String): String = (Regex("\\(([^)]+)\\)").find(raw)?.groupValues?.get(1) ?: raw).replace(Regex("\\s+"), " ").trim()

    private fun joinNames(names: List<String>, en: Boolean = false) = when (names.size) {
        0 -> ""; 1 -> names[0]; else -> names.dropLast(1).joinToString(", ") + (if (en) " and " else " und ") + names.last()
    }

    private fun dayWord(d: LocalDate, en: Boolean): String {
        val today = LocalDate.now()
        return when (d) {
            today -> if (en) "Today" else "Heute"
            today.plusDays(1) -> if (en) "Tomorrow" else "Morgen"
            today.plusDays(2) -> if (en) "The day after tomorrow" else "Übermorgen"
            else -> d.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, if (en) Locale.ENGLISH else Locale.GERMAN)
        }
    }

    /** Spoken in German (the school's language) with subject names only: no times, rooms or teachers. */
    private fun timetableSpoken(lessons: List<UntisLesson>, r: UntisRequest, locale: Locale): String? {
        val en = locale.language != "de"
        if (r.alternatives) {
            val blocks = lessons.filter { it.state == LessonState.EXAM || it.state == LessonState.IRREGULAR || isTrip(it) }
            val hidden = lessons.filter { l -> l.state == LessonState.CANCELLED && blocks.any { b -> l.start < b.end && b.start < l.end } }.sortedBy { it.start }.map { spokenSubject(it.subject) }.fold(mutableListOf<String>()) { acc, n -> if (acc.lastOrNull() != n) acc += n; acc }
            return if (hidden.isEmpty()) (if (en) "Nothing was replaced today." else "Heute wurde nichts ersetzt.") else (if (en) "Otherwise you would have: " else "Sonst hättest du: ") + joinNames(hidden, en) + "."
        }
        val byDay = lessons.filter { it.state != LessonState.CANCELLED || r.view == UntisView.CANCELLED }.groupBy { it.date }.toSortedMap()
        if (byDay.isEmpty()) return if (en) "I find no lessons for that." else "Ich finde dafür keine Stunden."
        if (r.view == UntisView.CANCELLED) {
            val out = lessons.filter { it.state == LessonState.CANCELLED }.map { spokenSubject(it.subject) }.distinct()
            return if (out.isEmpty()) (if (en) "Nothing is cancelled." else "Es fällt nichts aus.") else (if (en) "Cancelled: " else "Es fällt aus: ") + joinNames(out, en) + "."
        }
        if (byDay.size > 3) return if (en) "That is ${byDay.size} school days, see the card." else "Das sind ${byDay.size} Schultage, du siehst sie in der Karte."
        return byDay.entries.joinToString(" ") { (d, list) ->
            (if (en) "${dayWord(d, true)} you have " else "${dayWord(d, false)} hast du ") +
                joinNames(list.sortedBy { it.start }.map { spokenSubject(it.subject) }.fold(mutableListOf<String>()) { acc, n -> if (acc.lastOrNull() != n) acc += n; acc }, en) + "."
        }
    }

    private fun homeworkSpoken(items: List<UntisHomework>, locale: Locale): String {
        val en = locale.language != "de"
        val open = items.filter { !it.completed }
        if (open.isEmpty()) return if (en) "You have no homework." else "Du hast keine Hausaufgaben."
        val subjects = open.map { spokenSubject(it.subject) }.filter { it.isNotBlank() }.distinct()
        return if (subjects.isEmpty()) (if (en) "You have ${open.size} homework tasks." else "Du hast ${open.size} Hausaufgaben.") else (if (en) "You have homework in " else "Du hast Hausaufgaben in ") + joinNames(subjects, en) + "."
    }

    private fun examsSpoken(items: List<UntisExam>, locale: Locale): String {
        val en = locale.language != "de"
        if (items.isEmpty()) return if (en) "No exams are coming up." else "Es stehen keine Klausuren an."
        val first = items.minByOrNull { it.date }!!
        return if (items.size == 1) (if (en) "One exam in ${spokenSubject(first.subject)} ${dayWord(first.date, true).lowercase()}." else "Eine Klausur in ${spokenSubject(first.subject)} am ${dayWord(first.date, false)}.")
        else "${items.size} " + (if (en) "exams: " else "Klausuren: ") + joinNames(items.sortedBy { it.date }.map { spokenSubject(it.subject) }.distinct(), en) + "."
    }

    private fun messagesText(items: List<org.stypox.dicio.iris.untis.UntisMessage>, en: Boolean): String {
        if (items.isEmpty()) return if (en) "Untis shows no messages." else "Untis zeigt keine Nachrichten."
        return items.take(10).joinToString("\n") { "• ${it.subject}" + (if (it.sender.isNotBlank()) " – ${it.sender}" else "") }
    }

    private fun messagesSpoken(items: List<org.stypox.dicio.iris.untis.UntisMessage>, en: Boolean): String {
        val unread = items.count { it.unread }
        return when {
            items.isEmpty() -> if (en) "You have no messages from school." else "Du hast keine Nachrichten von der Schule."
            unread == 0 -> if (en) "No new messages. The last one is: ${items.first().subject}." else "Keine neuen Nachrichten. Die letzte heißt: ${items.first().subject}."
            unread == 1 -> if (en) "You have one new message: ${items.first { it.unread }.subject}." else "Du hast eine neue Nachricht: ${items.first { it.unread }.subject}."
            else -> if (en) "You have $unread new messages." else "Du hast $unread neue Nachrichten."
        }
    }

    private fun timetableCard(lessons: List<UntisLesson>, view: UntisView, locale: Locale, exams: List<UntisExam>, alternatives: Boolean = false): ChatCard? {
        val shown = if (view == UntisView.CANCELLED) lessons.filter { it.state != LessonState.REGULAR } else lessons
        val examsShown = if (view == UntisView.CANCELLED) emptyList() else exams
        if (shown.isEmpty() && examsShown.isEmpty()) return null
        val dates = (shown.map { it.date } + examsShown.map { it.date }).distinct().sorted()
        val en = locale.language != "de"
        val days = dates.map { d ->
            // Lessons of the same subject and room with a break of up to ten minutes are one block (double lessons).
            val sorted = mutableListOf<UntisLesson>().also { merged ->
                mergeExamLessons(shown.filter { it.date == d }).sortedBy { it.start }.forEach { l ->
                    val last = merged.lastOrNull()
                    if (last != null && last.subject == l.subject && last.room == l.room && last.state == l.state &&
                        java.time.Duration.between(last.end, l.start).toMinutes() in 0..10) merged[merged.lastIndex] = last.copy(end = l.end)
                    else merged += l
                }
            }
            val dayExams = if (shown.any { it.date == d && it.state == LessonState.EXAM }) emptyList() else examsShown.filter { it.date == d }
            val timed = dayExams.filter { it.start != null && it.end != null }
            // Rows in time order: a lesson that runs at the same time as an exam stays, dimmed, below the exam (it is not the place to be).
            val entries = mutableListOf<Pair<java.time.LocalTime, ChatCard.Timetable.Row>>()
            fun rowOf(l: UntisLesson, overlapped: Boolean = false): ChatCard.Timetable.Row.Lesson {
                val mark = when { l.state == LessonState.CANCELLED -> LessonMark.CANCELLED; l.state == LessonState.EXAM -> LessonMark.EXAM; isTrip(l) -> LessonMark.TRIP; l.state == LessonState.CHANGED -> LessonMark.CHANGED; l.state == LessonState.IRREGULAR -> LessonMark.SPECIAL; else -> LessonMark.REGULAR }
                return ChatCard.Timetable.Row.Lesson(
                    hm(l.start), hm(l.end), (if (mark == LessonMark.EXAM) (if (en) "Exam · " else "Klausur · ") else "") + displaySubject(l.subject), l.room.takeIf { it.isNotBlank() }, mark,
                    listOf(l.teacher.takeIf { mark == LessonMark.EXAM || mark == LessonMark.TRIP }, l.info.takeIf { it.isNotBlank() }).filterNotNull().filter { it.isNotBlank() }.joinToString(" · ").takeIf { it.isNotBlank() },
                    dim = overlapped,
                )
            }
            // Lessons that fall away because of an event or an exam are left out (the official app shows them beside it);
            // asked "what would I have had otherwise", they are shown beside the event instead.
            val blocks = sorted.filter { it.state == LessonState.EXAM || it.state == LessonState.IRREGULAR || isTrip(it) }
            val hidden = sorted.filter { l -> l.state == LessonState.CANCELLED && blocks.any { b -> l.start < b.end && b.start < l.end } }
            sorted.filter { it !in hidden }.forEach { l ->
                val overlapped = timed.any { x -> l.start < x.end && x.start!! < l.end }
                val mine = if (alternatives) hidden.filter { h -> l in blocks && h.start < l.end && l.start < h.end } else emptyList()
                entries += l.start to (if (mine.isNotEmpty()) ChatCard.Timetable.Row.Parallel(rowOf(l, overlapped), mine.map { rowOf(it) }) else rowOf(l, overlapped))
            }
            timed.forEach { x ->
                entries += x.start!!.minusSeconds(1) to ChatCard.Timetable.Row.Lesson(
                    hm(x.start), hm(x.end!!), (if (en) "Exam · " else "Klausur · ") + displaySubject(x.subject), x.rooms.takeIf { it.isNotBlank() }, LessonMark.EXAM, x.name.takeIf { it.isNotBlank() },
                )
            }
            val rows = mutableListOf<ChatCard.Timetable.Row>()
            // Exams without a time are shown first, as a note for the day.
            dayExams.filter { it.start == null || it.end == null }.forEach { x ->
                rows += ChatCard.Timetable.Row.Lesson("", "", (if (en) "Exam · " else "Klausur · ") + displaySubject(x.subject), x.rooms.takeIf { it.isNotBlank() }, LessonMark.EXAM, x.name.takeIf { it.isNotBlank() })
            }
            var lastEnd: java.time.LocalTime? = null
            entries.sortedBy { it.first }.forEach { (_, row) ->
                val lesson = (row as? ChatCard.Timetable.Row.Parallel)?.main ?: row as ChatCard.Timetable.Row.Lesson
                val startTime = java.time.LocalTime.parse(lesson.start)
                if (lastEnd != null && !lesson.dim && lesson.state != LessonMark.EXAM) {
                    val gap = java.time.Duration.between(lastEnd, startTime).toMinutes().toInt()
                    if (gap >= 20) rows += ChatCard.Timetable.Row.Pause(gap)
                }
                rows += row
                if (!lesson.dim) lastEnd = java.time.LocalTime.parse(lesson.end)
            }
            ChatCard.Timetable.Day(day(d, locale), rows)
        }
        return ChatCard.Timetable(days)
    }

    private fun homeworkCard(items: List<UntisHomework>, locale: Locale): ChatCard? =
        items.takeIf { it.isNotEmpty() }?.let { list -> ChatCard.Homework(list.map { ChatCard.Homework.Item(displaySubject(it.subject), it.text, it.dueDate?.let { d -> day(d, locale) }, it.completed) }) }

    private fun examsCard(items: List<UntisExam>, locale: Locale): ChatCard? =
        items.takeIf { it.isNotEmpty() }?.let { list ->
            ChatCard.Exams(list.sortedBy { it.date }.map { x ->
                ChatCard.Exams.Item(day(x.date, locale), x.start?.let { hm(it) + (x.end?.let { e -> "–" + hm(e) } ?: "") }, displaySubject(x.subject), x.name.takeIf { it.isNotBlank() }, x.rooms.takeIf { it.isNotBlank() })
            })
        }

    private fun messagesCard(items: List<org.stypox.dicio.iris.untis.UntisMessage>, locale: Locale): ChatCard? =
        items.takeIf { it.isNotEmpty() }?.let { list ->
            ChatCard.Messages(list.take(6).map { m ->
                ChatCard.Messages.Item(m.subject, m.sender.takeIf { it.isNotBlank() }, m.sent?.toLocalDate()?.let { d -> d.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)) }, m.preview.takeIf { it.isNotBlank() }, m.unread)
            })
        }
}

/* Special cases of a school day: exams beat the lessons they overlap, trips have no room. */
private val tripWords = Regex("(?iu)\\b(?:ausflug|exkursion|klassenfahrt|studienfahrt|wandertag|fahrt|praktikum|projekt|besuch|museum|unterrichtsgang)\\b")

/** A lesson with no room that is a trip, project or other event away from the classroom. */
internal fun isTrip(l: UntisLesson) = l.room.isBlank() && l.state != LessonState.CANCELLED &&
    (l.state == LessonState.IRREGULAR || tripWords.containsMatchIn(l.subject + " " + l.info))

/** One thing that happens at a time: a lesson, an exam or a trip, with the room it takes place in (if any). */
internal data class Slot(val start: java.time.LocalTime, val end: java.time.LocalTime, val subject: String, val room: String?, val teacher: String?, val mark: LessonMark, val info: String?)

internal fun slotsOf(all: List<UntisLesson>, exams: List<UntisExam>): List<Slot> {
    val today = LocalDate.now()
    // Double lessons are one lesson.
    val lessons = mutableListOf<UntisLesson>().also { merged ->
        mergeExamLessons(all.filter { it.date == today }).sortedBy { it.start }.forEach { l ->
            val last = merged.lastOrNull()
            if (last != null && last.subject == l.subject && last.room == l.room && last.state == l.state &&
                java.time.Duration.between(last.end, l.start).toMinutes() in 0..10) merged[merged.lastIndex] = last.copy(end = l.end) else merged += l
        }
    }
    val timedExams = if (all.any { it.date == today && it.state == LessonState.EXAM }) emptyList() else exams.filter { it.date == today && it.start != null && it.end != null }
    // An exam has priority over the lessons it overlaps: its room counts, not the lesson's.
    val keptLessons = lessons.filter { l -> timedExams.none { x -> l.start < x.end && x.start!! < l.end } }
    val out = keptLessons.map { l ->
        Slot(l.start, l.end, l.subject, l.room.takeIf { it.isNotBlank() }, l.teacher.takeIf { it.isNotBlank() },
            when { l.state == LessonState.CANCELLED -> LessonMark.CANCELLED; l.state == LessonState.EXAM -> LessonMark.EXAM; isTrip(l) -> LessonMark.TRIP; l.state == LessonState.CHANGED -> LessonMark.CHANGED; else -> LessonMark.REGULAR },
            l.info.takeIf { it.isNotBlank() })
    } + timedExams.map { x -> Slot(x.start!!, x.end!!, x.subject, x.rooms.takeIf { it.isNotBlank() }, null, LessonMark.EXAM, x.name.takeIf { it.isNotBlank() }) }
    return out.sortedBy { it.start }
}

/**
 * Exams are written straight through, so all exam lessons of a subject on one day are one block (first start to last end),
 * with the teachers who supervise them. The official app shows nothing else at that time, so lessons overlapping the block go.
 */
internal fun mergeExamLessons(day: List<UntisLesson>): List<UntisLesson> {
    val exams = day.filter { it.state == LessonState.EXAM }
    if (exams.isEmpty()) return day
    val blocks = exams.groupBy { it.subject }.map { (_, list) ->
        val sorted = list.sortedBy { it.start }
        sorted.first().copy(
            end = sorted.maxOf { it.end },
            room = sorted.map { it.room }.firstOrNull { it.isNotBlank() }.orEmpty(),
            teacher = sorted.map { it.teacher }.filter { it.isNotBlank() }.distinct().joinToString(", "),
            info = sorted.map { it.info }.firstOrNull { it.isNotBlank() }.orEmpty(),
        )
    }
    val others = day.filter { l -> l.state != LessonState.EXAM && blocks.none { b -> l.start < b.end && b.start < l.end } }
    return (others + blocks).sortedBy { it.start }
}
