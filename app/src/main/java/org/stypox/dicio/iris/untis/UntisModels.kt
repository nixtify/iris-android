package org.stypox.dicio.iris.untis

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime

enum class LessonState { REGULAR, CANCELLED, CHANGED, IRREGULAR, EXAM }
data class UntisLesson(val date: LocalDate, val start: LocalTime, val end: LocalTime, val subject: String, val room: String, val teacher: String, val klasse: String, val state: LessonState, val info: String)
data class UntisHomework(val subject: String, val dueDate: LocalDate?, val text: String, val completed: Boolean)
data class UntisExam(val date: LocalDate, val start: LocalTime?, val end: LocalTime?, val subject: String, val name: String, val rooms: String)

/**
 * Tolerant parsers for WebUntis answers (field names from community documentation of the JSON-RPC and REST interfaces;
 * Untis publishes no official student specification). Anything unreadable is skipped, never invented.
 */
object UntisParse {
    fun date(v: Any?): LocalDate? {
        val n = when (v) { is Number -> v.toInt(); is String -> v.replace("-", "").toIntOrNull(); else -> null } ?: return null
        return try { LocalDate.of(n / 10000, n / 100 % 100, n % 100) } catch (_: Exception) { null }
    }
    /** Untis writes times as integers: 830 = 08:30, 1345 = 13:45. */
    fun time(v: Any?): LocalTime? {
        val n = when (v) { is Number -> v.toInt(); is String -> v.toIntOrNull(); else -> null } ?: return null
        return try { LocalTime.of(n / 100, n % 100) } catch (_: Exception) { null }
    }
    private fun names(arr: JSONArray?, longNames: Boolean = false): String = buildString {
        if (arr == null) return@buildString
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val name = (if (longNames) o.optString("longname").ifBlank { o.optString("name") } else o.optString("name")).trim()
            if (name.isNotEmpty()) { if (isNotEmpty()) append(", "); append(name) }
        }
    }
    private fun changed(arr: JSONArray?): Boolean = (0 until (arr?.length() ?: 0)).any { i -> arr?.optJSONObject(i)?.let { it.has("orgid") || it.has("orgname") } == true }

    fun timetable(result: JSONArray): List<UntisLesson> {
        val out = ArrayList<UntisLesson>()
        for (i in 0 until result.length()) {
            val o = result.optJSONObject(i) ?: continue
            val date = date(o.opt("date")) ?: continue; val start = time(o.opt("startTime")) ?: continue; val end = time(o.opt("endTime")) ?: continue
            val code = o.optString("code")
            // WebUntis marks an exam lesson with lstype "ex", or only by its text ("SII Klausur M-LK").
            val examText = Regex("(?iu)\\b(?:klausur|klassenarbeit|schulaufgabe|abitur|abi-?prüfung)\\b").containsMatchIn(o.optString("lstext") + " " + o.optString("substText") + " " + o.optString("info"))
            val state = when {
                code == "cancelled" -> LessonState.CANCELLED
                o.optString("lstype").equals("ex", ignoreCase = true) || examText -> LessonState.EXAM
                code == "irregular" -> LessonState.IRREGULAR
                changed(o.optJSONArray("te")) || changed(o.optJSONArray("ro")) || changed(o.optJSONArray("su")) || o.optString("substText").isNotBlank() -> LessonState.CHANGED
                else -> LessonState.REGULAR
            }
            val info = listOf(o.optString("substText"), o.optString("lstext"), o.optString("info")).map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString(" · ").take(160)
            out += UntisLesson(date, start, end, names(o.optJSONArray("su"), true).ifBlank { names(o.optJSONArray("su")) }, names(o.optJSONArray("ro")), names(o.optJSONArray("te")), names(o.optJSONArray("kl")), state, info)
        }
        return out.sortedWith(compareBy({ it.date }, { it.start }))
    }

    fun homework(root: JSONObject): List<UntisHomework> {
        val data = root.optJSONObject("data") ?: root
        val subjects = HashMap<Long, String>()
        data.optJSONArray("lessons")?.let { l -> for (i in 0 until l.length()) l.optJSONObject(i)?.let { o -> subjects[o.optLong("id")] = o.optString("subject").ifBlank { o.optString("name") } } }
        val arr = data.optJSONArray("homeworks") ?: return emptyList()
        val out = ArrayList<UntisHomework>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val text = (o.optString("text").ifBlank { o.optString("remark") }).trim()
            if (text.isEmpty()) continue
            out += UntisHomework(subjects[o.optLong("lessonId")].orEmpty(), date(o.opt("dueDate")), text.take(400), o.optBoolean("completed"))
        }
        return out.sortedWith(compareBy({ it.dueDate ?: LocalDate.MAX }))
    }

    private fun label(v: Any?): String = when (v) { is JSONObject -> v.optString("longName").ifBlank { v.optString("name") }; is String -> v; else -> "" }.trim()
    private fun nameList(v: Any?): String = when (v) { is JSONArray -> (0 until v.length()).map { label(v.opt(it)) }.filter { it.isNotEmpty() }.joinToString(", "); else -> label(v) }

    fun exams(root: JSONObject): List<UntisExam> {
        val data = root.optJSONObject("data") ?: root
        val arr = data.optJSONArray("exams") ?: return emptyList()
        val out = ArrayList<UntisExam>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val date = date(o.opt("examDate")) ?: date(o.opt("date")) ?: continue
            out += UntisExam(date, time(o.opt("startTime")), time(o.opt("endTime")), label(o.opt("subject")), o.optString("name").ifBlank { o.optString("text") }.trim().take(120), nameList(o.opt("rooms")))
        }
        return out.sortedWith(compareBy({ it.date }, { it.start ?: LocalTime.MIN }))
    }

    /**
     * Message text as a person reads it. Untis sends subjects and previews with markup and entities ("<p>Elternbrief&nbsp;&amp;
     * Termine</p>", "&#228;"); shown raw, they are unreadable. Tags go (line breaks become spaces), entities are decoded,
     * control characters and runs of blanks collapse into single spaces.
     */
    fun plain(text: String): String {
        val noTags = text.replace(Regex("(?i)<\\s*br\\s*/?>|</\\s*(p|div|li|tr|h[1-6])\\s*>"), " ").replace(Regex("<[^>]*>"), "")
        val named = mapOf("amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ", "auml" to "ä", "ouml" to "ö", "uuml" to "ü", "Auml" to "Ä", "Ouml" to "Ö", "Uuml" to "Ü", "szlig" to "ß", "euro" to "€", "ndash" to "–", "mdash" to "—", "bdquo" to "„", "ldquo" to "“", "rdquo" to "”", "hellip" to "…")
        val decoded = Regex("&(#x[0-9a-fA-F]+|#[0-9]+|[a-zA-Z]+);").replace(noTags) { m ->
            val k = m.groupValues[1]
            when {
                k.startsWith("#x") || k.startsWith("#X") -> k.substring(2).toIntOrNull(16)?.let { cp -> if (Character.isValidCodePoint(cp)) String(Character.toChars(cp)) else null }
                k.startsWith("#") -> k.substring(1).toIntOrNull()?.let { cp -> if (Character.isValidCodePoint(cp)) String(Character.toChars(cp)) else null }
                else -> named[k]
            } ?: m.value
        }
        return decoded.filter { !it.isISOControl() || it == '\n' || it == '\t' }.replace(Regex("\\s+"), " ").trim()
    }

    /** Inbox answer: {"incomingMessages":[{"subject","sender":{"displayName"},"sentDateTime","contentPreview","isRead"}]}; unknown shapes give an empty list. */
    fun messages(raw: String): List<UntisMessage> {
        val root = try { JSONObject(raw) } catch (_: Exception) { return emptyList() }
        val arr = root.optJSONArray("incomingMessages") ?: root.optJSONArray("messages") ?: root.optJSONObject("data")?.optJSONArray("messages") ?: return emptyList()
        val out = ArrayList<UntisMessage>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val subject = plain(o.optString("subject")).take(160).ifBlank { continue }
            val sender = plain(o.optJSONObject("sender")?.optString("displayName") ?: o.optString("sender")).take(80)
            val sent = o.optString("sentDateTime").takeIf { it.length >= 16 }?.let { try { java.time.LocalDateTime.parse(it.take(19)) } catch (_: Exception) { null } }
            out += UntisMessage(subject, sender, sent, plain(o.optString("contentPreview")).take(200), !o.optBoolean("isRead", true))
        }
        return out.sortedByDescending { it.sent }
    }

/** A lesson group per day for display. */
    fun byDay(lessons: List<UntisLesson>): Map<LocalDate, List<UntisLesson>> = lessons.groupBy { it.date }.toSortedMap()
}

    data class UntisSchool(val displayName: String, val address: String, val server: String, val loginName: String)

object UntisSchoolParse {
    /** Answer of the public Untis school search (JSON-RPC `searchSchool`). Entries without server or login name are unusable and skipped. */
    fun schools(json: String): List<UntisSchool> {
        val arr = try { JSONObject(json).optJSONObject("result")?.optJSONArray("schools") } catch (_: Exception) { null } ?: return emptyList()
        val out = ArrayList<UntisSchool>()
        for (i in 0 until minOf(arr.length(), 50)) {
            val o = arr.optJSONObject(i) ?: continue
            val server = UntisClient.normalizeServer(o.optString("server")) ?: continue
            val login = o.optString("loginName").trim().takeIf { it.isNotEmpty() && it.length <= 80 && it.none { c -> c.isISOControl() } } ?: continue
            out += UntisSchool(o.optString("displayName").trim().ifEmpty { login }.take(120), o.optString("address").trim().take(160), server, login)
        }
        return out
    }
}


/** One message from the school's inbox. */
data class UntisMessage(val subject: String, val sender: String, val sent: java.time.LocalDateTime?, val preview: String, val unread: Boolean)
