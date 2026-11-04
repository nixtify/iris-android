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

/**
 * School timetable, homework and exams from the user's own WebUntis account. One question is one short login, one
 * data call and a logout; nothing is cached or kept in the background. WebUntis publishes no official student API and a
 * school may switch access off, so every failure is named, never turned into "no lessons".
 */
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

    suspend fun answer(request: UntisRequest, locale: Locale): String {
        val en = locale.language != "de"
        if (!configured) return failureText(UntisFailure.SETUP, en)
        var session: UntisClient.Session? = null
        return try {
            val s = client.login(server, school, user, requireNotNull(UntisPrefs.password(context)))
            session = s
            when (request.view) {
                UntisView.TIMETABLE, UntisView.CANCELLED -> timetableText(
                    client.timetable(s, request.from, minOf(request.to, request.from.plusDays(13))), request.view, en, locale,
                )
                UntisView.HOMEWORK -> homeworkText(
                    client.homework(s, request.from, request.to).filter { h -> !request.explicit || h.dueDate == null || h.dueDate in request.from..request.to },
                    en, locale,
                )
                UntisView.EXAMS -> examsText(client.exams(s, request.from, request.to).filter { it.date in request.from..request.to }, en, locale)
            }
        } catch (e: UntisException) {
            failureText(e.failure, en)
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
    private fun hm(t: java.time.LocalTime) = "%02d:%02d".format(t.hour, t.minute)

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
}
