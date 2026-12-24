package app.iris.skills

import android.content.Context
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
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
data class UntisAnswer(val text: String, val spoken: String?, val card: ChatCard?, val shown: org.stypox.dicio.iris.dialog.ShownList? = null)

class UntisService(private val context: Context, internal val client: UntisClient = UntisClient()) {
    private companion object {
        /** Outlives the question that logged in. */
        val logouts = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val LOGOUT_LIMIT = 5.seconds
    }

    val configured: Boolean get() = UntisPrefs.configured(context)
    val server: String get() = UntisPrefs.server(context)
    val school: String get() = UntisPrefs.school(context)
    val user: String get() = UntisPrefs.user(context)

    /** @throws IllegalArgumentException when a field is unusable; nothing is stored then. */
    fun save(server: String, school: String, user: String, password: String) = UntisPrefs.save(context, server, school, user, password)
    fun clear() = UntisPrefs.clear(context)

    suspend fun searchSchools(query: String): List<UntisSchool> = try { client.searchSchools(query) } catch (_: UntisException) { emptyList() }

    /** A real login, nothing else. Null means it worked. */
    suspend fun check(): UntisFailure? = try { connected { }; null } catch (e: UntisException) { e.failure }

    /**
     * One login, [ask] with it, and the logout. Nobody waits for the logout, neither the answer nor whoever is cancelled in the middle, but
     * the school's server always hears it. @throws UntisException when Untis is not set up, refuses or cannot be reached.
     */
    internal suspend fun <T> connected(ask: suspend (UntisClient.Session) -> T): T {
        if (!configured) throw UntisException(UntisFailure.SETUP)
        val login = UntisPrefs.login(context); val version = login.version
        val session = try {
            client.login(server, school, user, requireNotNull(UntisPrefs.password(context)))
        } catch (e: UntisException) {
            if (e.failure == UntisFailure.LOGIN) login.heard(refused = true, version)
            throw e
        }
        login.heard(refused = false, version)
        return try { ask(session) } finally { logouts.launch { withTimeoutOrNull(LOGOUT_LIMIT) { client.logout(session) } } }
    }

    suspend fun answer(request: UntisRequest, locale: Locale): String = answerStructured(request, locale).text

    suspend fun answerStructured(request: UntisRequest, locale: Locale): UntisAnswer {
        val en = locale.language != "de"
        return try { connected { s ->
            when (request.view) {
                UntisView.TIMETABLE, UntisView.CANCELLED -> {
                    val to = minOf(request.to, request.from.plusDays(13))
                    val lessons = client.timetable(s, request.from, to).filter { l -> request.subjectHint == null || org.stypox.dicio.iris.dialog.SubjectMatch.matches(displaySubject(l.subject), request.subjectHint) }
                    // Exams and trips can run at the same time as lessons; they are fetched fresh with them.
                    val exams = try { client.exams(s, request.from, to) } catch (_: UntisException) { emptyList() }
                    val projected = (lessons.map { it.date } + exams.map { it.date }).distinct().sorted().flatMap { SchoolSchedule.day(lessons, exams, it) }
                    val actual = projected.flatMap { if (request.alternatives) it.replaced else listOf(it.lesson) }
                    val untimed = exams.filter { it.start == null || it.end == null }
                    val text = listOf(timetableText(actual, request.view, en, locale), if (untimed.isNotEmpty() && !request.alternatives) examsText(untimed, en, locale) else "").filter { it.isNotBlank() }.joinToString("\n")
                    val short = timetableSpoken(lessons, request, locale, exams)
                    val spoken = if (untimed.isNotEmpty() && !request.alternatives) listOfNotNull(short.takeIf { actual.isNotEmpty() }, examsSpoken(untimed, locale)).joinToString(" ") else short
                    UntisAnswer(text, spoken, timetableCard(lessons, request.view, locale, exams, request.alternatives),
                        org.stypox.dicio.iris.dialog.ShownList("lesson", actual.sortedWith(compareBy({ it.date }, { it.start })).map { lessonEntity(it, locale) }, -1))
                }
                UntisView.HOMEWORK -> {
                    val items = client.homework(s, request.from, request.to).filter { h -> !request.explicit || h.dueDate == null || h.dueDate in request.from..request.to }
                        .filter { h -> request.subjectHint == null || org.stypox.dicio.iris.dialog.SubjectMatch.matches(displaySubject(h.subject), request.subjectHint) }
                    val none = request.subjectHint?.takeIf { items.isEmpty() && it.length in 2..30 }?.let { sj -> if (en) "There is no homework for $sj." else "Für $sj gibt es keine Hausaufgaben." }
                    UntisAnswer(none ?: homeworkText(items, en, locale), none ?: homeworkSpoken(items, locale), homeworkCard(items, locale),
                        org.stypox.dicio.iris.dialog.ShownList("homework", items.map { h -> org.stypox.dicio.iris.dialog.Entity("homework", displaySubject(h.subject), mapOf(
                            "text" to h.text.replace(Regex("\\s+"), " ").take(300), "due" to (h.dueDate?.let { d -> dayLabelOf(d, locale) }.orEmpty()))) }, -1))
                }
                UntisView.EXAMS -> {
                    val all = client.exams(s, request.from, request.to).filter { it.date in request.from..request.to }
                        .filter { x -> request.subjectHint == null || org.stypox.dicio.iris.dialog.SubjectMatch.matches(displaySubject(x.subject.ifBlank { x.name }), request.subjectHint) }
                        .sortedWith(compareBy<UntisExam> { it.date }.thenBy { it.start ?: java.time.LocalTime.MIN })
                    val items = if (request.single) all.filter { it.date != LocalDate.now() || it.end == null || it.end.isAfter(java.time.LocalTime.now()) }.take(1) else all
                    UntisAnswer(examsText(items, en, locale), examsSpoken(items, locale), examsCard(items, locale),
                        org.stypox.dicio.iris.dialog.ShownList("exam", items.map { x -> org.stypox.dicio.iris.dialog.Entity("exam", displaySubject(x.subject.ifBlank { x.name }), buildMap {
                            put("day", dayLabelOf(x.date, locale)); x.start?.let { put("start", hm(it)) }; x.end?.let { put("end", hm(it)) }; if (x.rooms.isNotBlank()) put("rooms", SchoolSchedule.rooms(x.rooms)) }) }, if (items.size == 1) 0 else -1))
                }
                UntisView.ROOM, UntisView.NEXT_LESSON -> singleLessonAnswer(
                    client.timetable(s, request.from, minOf(request.to, request.from.plusDays(13))),
                    try { client.exams(s, request.from, minOf(request.to, request.from.plusDays(13))) } catch (_: UntisException) { emptyList() },
                    request, locale,
                )
                UntisView.MESSAGES -> {
                    val items = client.messages(s)
                    UntisAnswer(messagesText(items, en), messagesSpoken(items, en), messagesCard(items, locale))
                }
            }
        } } catch (e: UntisException) {
            UntisAnswer(failureText(e.failure, en), null, null)
        }
    }

    fun failureText(f: UntisFailure, en: Boolean): String = when (f) {
        UntisFailure.SETUP -> if (en) "Untis is not set up yet. Enter server, school, user and password in Settings, Skills." else "Untis ist noch nicht eingerichtet. Trage Server, Schule, Benutzer und Passwort unter Einstellungen, Fähigkeiten ein."
        UntisFailure.LOGIN -> if (en) "Untis rejected the login. Check school, user and password in Settings, Skills." else "Untis hat die Anmeldung abgelehnt. Prüfe Schule, Benutzer und Passwort unter Einstellungen, Fähigkeiten."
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
            "• ${day(x.date, locale)}$time: ${x.subject}${if (x.name.isNotBlank()) " – ${x.name}" else ""}${if (x.rooms.isNotBlank()) " (${SchoolSchedule.rooms(x.rooms)})" else ""}"
        }
    }

    /** One actual upcoming/running lesson, with its own room. Never substitute a whole timetable. */
    internal fun singleLessonAnswer(allLessons: List<UntisLesson>, exams: List<UntisExam>, request: UntisRequest, locale: Locale): UntisAnswer {
        val lessons = if (request.subjectHint == null) allLessons else allLessons.filter { org.stypox.dicio.iris.dialog.SubjectMatch.matches(displaySubject(it.subject), request.subjectHint) }
        val strings = context.createConfigurationContext(android.content.res.Configuration(context.resources.configuration).apply { setLocale(locale) })
        val real = java.time.LocalDateTime.now()
        // A follow-up ("and after that?", "and after biology?") is asked as if it were the moment the earlier lesson ends.
        val now = request.afterSubject?.let { NextSchoolLesson.endOfNext(lessons, exams, request.asOf ?: real, it) } ?: request.asOf ?: real
        val block = NextSchoolLesson.select(lessons, exams, now, request.current)
            ?: return strings.getString(com.anisync.android.R.string.school_no_next).let { UntisAnswer(it, it, null) }
        val l = block.lesson
        val mark = lessonMark(l)
        val current = l.date == now.toLocalDate() && !now.toLocalTime().isBefore(l.start) && now.toLocalTime().isBefore(l.end)
        val label = strings.getString(if (current) com.anisync.android.R.string.school_current else com.anisync.android.R.string.school_next)
        val date = when (l.date) {
            now.toLocalDate() -> strings.getString(com.anisync.android.R.string.school_today)
            now.toLocalDate().plusDays(1) -> strings.getString(com.anisync.android.R.string.school_tomorrow)
            else -> day(l.date, locale)
        }
        val room = SchoolSchedule.rooms(l.room).takeIf { it.isNotBlank() && mark != LessonMark.CANCELLED }
        val where = when {
            mark == LessonMark.CANCELLED -> strings.getString(com.anisync.android.R.string.school_cancelled)
            room != null -> strings.getString(com.anisync.android.R.string.school_room_number, room)
            mark == LessonMark.TRIP -> strings.getString(com.anisync.android.R.string.school_trip_no_room)
            else -> strings.getString(com.anisync.android.R.string.school_room_unknown)
        }
        val name = spokenSubject(l.subject).let { if (mark == LessonMark.EXAM) strings.getString(com.anisync.android.R.string.school_exam_subject, it) else it }
        val say = if (mark == LessonMark.CANCELLED) strings.getString(com.anisync.android.R.string.school_cancelled_summary, name)
            else strings.getString(if (current) com.anisync.android.R.string.school_current_summary else com.anisync.android.R.string.school_next_summary,
                name, date, ClockFormat.format(context, l.start, locale), where)
        val unknownExam = exams.any { it.date == l.date && (it.start == null || it.end == null) }
        val note = listOfNotNull(l.info.takeIf { it.isNotBlank() }, if (unknownExam) strings.getString(com.anisync.android.R.string.school_exam_time_unknown) else null).joinToString(" · ").takeIf { it.isNotBlank() }
        val spoken = say + if (unknownExam) " " + strings.getString(com.anisync.android.R.string.school_exam_time_unknown) else ""
        val time = ClockFormat.format(context, l.start, locale) + "–" + ClockFormat.format(context, l.end, locale)
        val card = if (request.view == UntisView.ROOM) ChatCard.Room(label, displaySubject(l.subject), room,
            l.teacher.takeIf { it.isNotBlank() }, "$date · $time", mark, note)
        else ChatCard.Lesson(label, date, displaySubject(l.subject), ClockFormat.format(context, l.start, locale),
            ClockFormat.format(context, l.end, locale), room, l.teacher.takeIf { it.isNotBlank() }, mark, note)
        val allBlocks = (lessons.map { it.date } + exams.map { it.date }).distinct().sorted().flatMap { SchoolSchedule.day(lessons, exams, it) }.map { it.lesson }
        val shown = org.stypox.dicio.iris.dialog.ShownList("lesson", allBlocks.map { lessonEntity(it, locale) }, allBlocks.indexOf(l))
        return UntisAnswer(spoken, spoken, card, shown)
    }

    /** What a later question ("which room?", "who teaches that?") is answered from, without asking the school server again. */
    /** The lessons of a period as plain slots for the timetable query engine; null with a short reason text if Untis cannot be read. */
    suspend fun slotsBetween(from: LocalDate, to: LocalDate, locale: Locale): Pair<List<org.stypox.dicio.iris.dialog.Slot>?, String?> {
        val en = locale.language != "de"
        return try { connected { s ->
            val lessons = client.timetable(s, from, minOf(to, from.plusDays(20)))
            val exams = try { client.exams(s, from, minOf(to, from.plusDays(20))) } catch (_: UntisException) { emptyList() }
            val days = (lessons.map { it.date } + exams.map { it.date }).distinct().sorted()
            days.flatMap { d -> SchoolSchedule.day(lessons, exams, d) }.map { b ->
                val l = b.lesson
                org.stypox.dicio.iris.dialog.Slot(l.date, l.start, l.end, displaySubject(l.subject), SchoolSchedule.rooms(l.room), l.teacher, lessonMark(l) == LessonMark.CANCELLED)
            }.sortedWith(compareBy({ it.date }, { it.start })) to null
        } } catch (e: UntisException) { null to failureText(e.failure, en) }
    }

    private fun dayLabelOf(d: LocalDate, locale: Locale): String {
        val de = locale.language == "de"; val today = LocalDate.now()
        return when (d) { today -> if (de) "heute" else "today"; today.plusDays(1) -> if (de) "morgen" else "tomorrow"; else -> d.format(DateTimeFormatter.ofPattern("EEEE, d. MMMM", locale)) }
    }

    private fun lessonEntity(l: UntisLesson, locale: Locale): org.stypox.dicio.iris.dialog.Entity {
        val de = locale.language == "de"
        val today = LocalDate.now()
        val dayWord = when (l.date) {
            today -> if (de) "heute" else "today"
            today.plusDays(1) -> if (de) "morgen" else "tomorrow"
            else -> l.date.format(DateTimeFormatter.ofPattern("EEEE, d. MMMM", locale))
        }
        return org.stypox.dicio.iris.dialog.Entity("lesson", displaySubject(l.subject), mapOf(
            "spoken" to spokenSubject(l.subject), "start" to ClockFormat.format(context, l.start, locale), "end" to ClockFormat.format(context, l.end, locale),
            "room" to SchoolSchedule.rooms(l.room), "teacher" to l.teacher, "mark" to lessonMark(l).name, "day" to dayWord,
            "minutes" to SchoolSchedule.durationMinutes(l).toString(), "info" to l.info, "date" to l.date.toString()))
    }

    // --- short spoken forms and cards ---------------------------------------------------------------

    /** "Mathematik LK1" -> "Mathematik": course markers and numbers are not said. */
    private fun spokenSubject(raw: String): String {
        // Untis often writes "D  G2 (Deutsch GK 2)": the long name in brackets is the one to say.
        val long = Regex("\\(([^)]+)\\)").find(raw)?.groupValues?.get(1) ?: raw
        return long.replace(Regex("(?iu)\\s*\\b(?:LK|GK|Leistungskurs|Grundkurs|Kurs)\\s*\\d*\\b"), "").replace(Regex("\\s+\\d+$"), "").replace(Regex("\\s*[-/]\\s*\\d+$"), "").replace(Regex("\\s+"), " ").trim().ifBlank { raw.trim() }
    }

    /** For cards: the long name from the brackets, with its course marker ("Deutsch GK 2"). */
    internal fun displaySubject(raw: String): String = (Regex("\\(([^)]+)\\)").find(raw)?.groupValues?.get(1) ?: raw).replace(Regex("\\s+"), " ").trim()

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
    private fun timetableSpoken(raw: List<UntisLesson>, r: UntisRequest, locale: Locale, exams: List<UntisExam>): String? {
        val en = locale.language != "de"
        val projected = (raw.map { it.date } + exams.map { it.date }).distinct().sorted().flatMap { SchoolSchedule.day(raw, exams, it) }
        val lessons = projected.map { it.lesson }
        if (r.alternatives) {
            val hidden = projected.flatMap { it.replaced }.distinct().sortedWith(compareBy<UntisLesson> { it.date }.thenBy { it.start }).map { spokenSubject(it.subject) }.distinct()
            return if (hidden.isEmpty()) context.createConfigurationContext(android.content.res.Configuration(context.resources.configuration).apply { setLocale(locale) }).getString(com.anisync.android.R.string.untis_no_replaced)
                else (if (en) "Otherwise you would have: " else "Sonst hättest du: ") + joinNames(hidden, en) + "."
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

    internal fun timetableCard(lessons: List<UntisLesson>, view: UntisView, locale: Locale, exams: List<UntisExam>, alternatives: Boolean = false): ChatCard? {
        val dates = (lessons.map { it.date } + exams.map { it.date }).distinct().sorted()
        if (dates.isEmpty()) return null
        val en = locale.language != "de"
        fun rowOf(l: UntisLesson, replaced: Boolean = false): ChatCard.Timetable.Row.Lesson {
            val mark = lessonMark(l)
            return ChatCard.Timetable.Row.Lesson(
                hm(l.start), hm(l.end), (if (mark == LessonMark.EXAM) (if (en) "Exam · " else "Klausur · ") else "") + displaySubject(l.subject),
                SchoolSchedule.rooms(l.room).takeIf { it.isNotBlank() }, mark,
                listOf(l.teacher.takeIf { mark == LessonMark.EXAM || mark == LessonMark.TRIP }, l.info.takeIf { it.isNotBlank() })
                    .filterNotNull().filter { it.isNotBlank() }.distinct().joinToString(" · ").takeIf { it.isNotBlank() },
                dim = replaced, durationMinutes = SchoolSchedule.durationMinutes(l),
            )
        }
        val days = dates.mapNotNull { d ->
            val blocks = SchoolSchedule.day(lessons, exams, d).filter { view != UntisView.CANCELLED || it.lesson.state != LessonState.REGULAR }
            val rows = mutableListOf<ChatCard.Timetable.Row>()
            if (view != UntisView.CANCELLED) exams.filter { it.date == d && (it.start == null || it.end == null) }.forEach { x ->
                rows += ChatCard.Timetable.Row.Lesson("", "", (if (en) "Exam · " else "Klausur · ") + displaySubject(x.subject),
                    SchoolSchedule.rooms(x.rooms).takeIf { it.isNotBlank() }, LessonMark.EXAM, x.name.takeIf { it.isNotBlank() })
            }
            var lastEnd: java.time.LocalTime? = null
            blocks.forEach { block ->
                val l = block.lesson
                lastEnd?.let { previous ->
                    val gap = java.time.Duration.between(previous, l.start).toMinutes().toInt()
                    if (gap >= 20) rows += ChatCard.Timetable.Row.Pause(gap)
                }
                val main = rowOf(l)
                rows += if (alternatives && block.replaced.isNotEmpty()) ChatCard.Timetable.Row.Parallel(main, block.replaced.map { rowOf(it, true) }) else main
                lastEnd = lastEnd?.let { maxOf(it, l.end) } ?: l.end
            }
            if (rows.isEmpty()) null else ChatCard.Timetable.Day(day(d, locale), rows)
        }
        return days.takeIf { it.isNotEmpty() }?.let { ChatCard.Timetable(it) }
    }

    internal fun homeworkCard(items: List<UntisHomework>, locale: Locale): ChatCard? =
        items.takeIf { it.isNotEmpty() }?.let { list -> ChatCard.Homework(list.map { ChatCard.Homework.Item(displaySubject(it.subject), it.text, it.dueDate?.let { d -> day(d, locale) }, it.completed) }) }

    internal fun examsCard(items: List<UntisExam>, locale: Locale): ChatCard? =
        items.takeIf { it.isNotEmpty() }?.let { list ->
            ChatCard.Exams(list.sortedBy { it.date }.map { x ->
                ChatCard.Exams.Item(day(x.date, locale), x.start?.let { hm(it) + (x.end?.let { e -> "–" + hm(e) } ?: "") }, displaySubject(x.subject), x.name.takeIf { it.isNotBlank() }, SchoolSchedule.rooms(x.rooms).takeIf { it.isNotBlank() })
            })
        }

    internal fun messagesCard(items: List<org.stypox.dicio.iris.untis.UntisMessage>, locale: Locale): ChatCard? =
        items.takeIf { it.isNotEmpty() }?.let { list ->
            ChatCard.Messages(list.take(6).map { m ->
                ChatCard.Messages.Item(m.subject, m.sender.takeIf { it.isNotBlank() }, m.sent?.toLocalDate()?.let { d -> d.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)) }, m.preview.takeIf { it.isNotBlank() }, m.unread)
            })
        }
}

/** Shared school projection: one block per actual exam/event and unique room names. */
private fun isTrip(l: UntisLesson): Boolean = SchoolSchedule.isTrip(l)
internal fun lessonMark(l: UntisLesson): LessonMark = when {
    l.state == LessonState.CANCELLED -> LessonMark.CANCELLED
    l.state == LessonState.EXAM -> LessonMark.EXAM
    isTrip(l) -> LessonMark.TRIP
    l.state == LessonState.CHANGED -> LessonMark.CHANGED
    l.state == LessonState.IRREGULAR -> LessonMark.SPECIAL
    else -> LessonMark.REGULAR
}

internal data class Slot(val start: java.time.LocalTime, val end: java.time.LocalTime, val subject: String, val room: String?, val teacher: String?, val mark: LessonMark, val info: String?)

internal fun slotsOf(all: List<UntisLesson>, exams: List<UntisExam>): List<Slot> =
    SchoolSchedule.day(all, exams, LocalDate.now()).map { block ->
        val l = block.lesson
        Slot(l.start, l.end, l.subject, SchoolSchedule.rooms(l.room).takeIf { it.isNotBlank() }, l.teacher.takeIf { it.isNotBlank() }, lessonMark(l), l.info.takeIf { it.isNotBlank() })
    }

internal fun mergeExamLessons(day: List<UntisLesson>): List<UntisLesson> =
    day.map { it.date }.distinct().sorted().flatMap { SchoolSchedule.day(day, emptyList(), it).map { block -> block.lesson } }
