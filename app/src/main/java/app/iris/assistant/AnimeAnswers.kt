package app.iris.assistant

import app.iris.skills.FuzzyTitle
import app.iris.skills.TrackerContract
import app.iris.skills.TrackerService
import app.iris.skills.WatchingItem
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.stypox.dicio.iris.dialog.Frame
import org.stypox.dicio.iris.dialog.ListTalk
import org.stypox.dicio.iris.nlu.NetCommands

/**
 * The anime tracker: what airs, what is next or behind, one show's state, and changes to the list. A change is only
 * proposed here; it is sent after the user's yes ([Pending.ConfirmAction]).
 */
internal class AnimeAnswers(private val tracker: TrackerService, private val conv: Conversation, private val log: TurnLog, private val own: OwnActions) {

    /** A question about the list (anime_airing, anime_next, anime_behind, anime_title, anime_changes). */
    suspend fun query(frame: Frame, text: String, de: Boolean, locale: Locale): Reply {
        log.skill = "tracker"
        val a = when (frame.label) {
            "anime_next" -> tracker.nextAnswer(locale)
            "anime_behind" -> tracker.behindAnswer(locale)
            "anime_changes" -> tracker.changesAnswer(locale)
            "anime_title" -> tracker.titleAnswer(frame.slots["title"] ?: NetCommands.clean(text), locale)
            else -> {
                val today = LocalDate.now()
                val from = frame.slots["from"]?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: today
                val to = frame.slots["to"]?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: from.plusDays(1)
                tracker.calendarAnswer(from, to, frame.slots["scope"] == "all", dayLabel(from, to, today, de), locale, upcomingOnly = frame.slots["fut"] == "upcoming")
            }
        }
        a.shown?.let { conv.dialog.show(it) }
        return Reply(a.text, a.ok, a.card, a.spoken)
    }

    /** "heute", "gestern", "am Freitag" or "vom 3. bis 9. November": the days of an anime calendar question as said. */
    private fun dayLabel(from: LocalDate, to: LocalDate, today: LocalDate, de: Boolean): String {
        if (to.isAfter(from.plusDays(1))) {
            val f = DateTimeFormatter.ofPattern("d. MMM", if (de) Locale.GERMAN else Locale.ENGLISH)
            return if (de) "vom ${from.format(f)} bis ${to.minusDays(1).format(f)}" else "from ${from.format(f)} to ${to.minusDays(1).format(f)}"
        }
        return when (from) {
            today -> if (de) "heute" else "today"
            today.plusDays(1) -> if (de) "morgen" else "tomorrow"
            today.plusDays(2) -> if (de) "übermorgen" else "the day after tomorrow"
            today.minusDays(1) -> if (de) "gestern" else "yesterday"
            today.minusDays(2) -> if (de) "vorgestern" else "the day before yesterday"
            else -> (if (de) "am " else "on ") + from.format(DateTimeFormatter.ofPattern(if (de) "EEEE, d. MMMM" else "EEEE, MMMM d", if (de) Locale.GERMAN else Locale.ENGLISH))
        }
    }

    /**
     * Changing the anime list: only with the switch on, Android's permission given, the tracker's version able, and a yes from the user for exactly
     * this change. The tracker receives the show's number and one value; titles and account data never leave Iris.
     */
    suspend fun write(frame: Frame, text: String, de: Boolean): Reply {
        log.skill = "tracker"
        (if (frame.label == "anime_refresh") tracker.refreshBlocker() else tracker.writeBlocker())?.let { return Reply(TrackerContract.refusal(it, de), ok = false) }
        if (frame.label == "anime_refresh") {
            conv.pending = Pending.ConfirmAction(TrackerContract.Action.Refresh, "")
            return Reply(TrackerContract.describe(TrackerContract.Action.Refresh, "", de))
        }
        val list = tracker.watchingList()
        var item: WatchingItem? = null
        // 1. A show pointed at in the list just shown ("the second one").
        conv.dialog.shownFresh()?.takeIf { it.type == "anime" }?.let { shown ->
            ListTalk.detect(text, shown.items)?.let { ask ->
                ListTalk.target(ask, shown)?.let { i -> item = list.firstOrNull { it.id.toString() == shown.items[i].attrs["id"] } }
            }
        }
        // 2. A spoken title, matched forgivingly against the user's own list.
        if (item == null) frame.slots["title"]?.let { q ->
            FuzzyTitle.best(q, list.flatMap { listOfNotNull(it.english, it.romaji) })?.let { best -> item = list.firstOrNull { it.english == best || it.romaji == best } }
        }
        // 3. The show talked about last.
        if (item == null) conv.dialog.recent("anime")?.let { e -> item = list.firstOrNull { it.id.toString() == e.attrs["id"] } }
        val target = item ?: run {
            conv.pending = Pending.Fill(frame, "title")
            return Reply(if (de) "Welchen Anime meinst du?" else "Which show do you mean?", ok = false)
        }
        val action = if (frame.label == "anime_progress") {
            val next = frame.slots["episode"]?.toIntOrNull() ?: (target.progress + (frame.slots["delta"]?.toIntOrNull() ?: 1))
            TrackerContract.Action.SetProgress(target.id, next)
        } else TrackerContract.Action.SetStatus(target.id, frame.slots["status"] ?: return Reply(TrackerContract.refusal("bad_status", de), ok = false))
        TrackerContract.check(action, target, target.total)?.let { return Reply(TrackerContract.refusal(it, de), ok = false) }
        conv.pending = Pending.ConfirmAction(action, target.title)
        return Reply(TrackerContract.describe(action, target.title, de))
    }

    /** The user's yes to a proposed change: sent to the tracker, which carries it out itself. */
    suspend fun confirmed(open: Pending.ConfirmAction, de: Boolean): Reply {
        val (action, args) = when (open.action) {
            is TrackerContract.Action.SetProgress -> "anime.progress" to arrayOf("title" to open.title)
            is TrackerContract.Action.SetStatus -> "anime.status" to arrayOf("title" to open.title)
            TrackerContract.Action.Refresh -> "anime.refresh" to emptyArray()
        }
        // every other error is a refusal; after "failed" nobody knows whether the tracker changed something
        val err = own.reported(action, *args, nothing = { it != null && it != "failed" }) { tracker.perform(open.action) }
        return Reply(
            if (err != null) TrackerContract.refusal(err, de) else when (val a = open.action) {
                is TrackerContract.Action.SetProgress -> if (de) "Gesendet: „${open.title}“ auf Folge ${a.progress}. Kiyori führt es selbst aus, schau bei Gelegenheit dort nach." else "Sent: “${open.title}” to episode ${a.progress}. The tracker carries it out itself; check there when convenient."
                is TrackerContract.Action.SetStatus -> if (de) "Gesendet: „${open.title}“ auf ${TrackerContract.statusWord(a.status, true)}. Kiyori führt es selbst aus, schau bei Gelegenheit dort nach." else "Sent: “${open.title}” to ${TrackerContract.statusWord(a.status, false)}. The tracker carries it out itself; check there when convenient."
                TrackerContract.Action.Refresh -> if (de) "Ich habe Kiyori gebeten zu aktualisieren. Das kann etwas dauern; frag danach noch einmal." else "I asked the tracker to refresh. That can take a moment; ask again afterwards."
            }, ok = err == null,
        )
    }
}
