package app.iris.agent.host

import android.content.Context
import app.iris.capabilities.json
import app.iris.capabilities.known
import app.iris.capabilities.moment
import app.iris.skills.AiringItem
import app.iris.skills.FuzzyTitle
import app.iris.skills.TrackerContract
import app.iris.skills.TrackerData
import app.iris.skills.TrackerService
import app.iris.skills.WatchingItem
import com.anisync.android.R
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import org.json.JSONObject

/** The user's anime tracker, read through its provider and changed only after a yes, with its own switch, permission and rate limit. */
internal class AnimeActions(context: Context) {
    private val tracker = TrackerService(context)

    val actions: Map<String, HostAction> = mapOf(
        "anime.airing" to { airing(it.date("date") ?: LocalDate.now(), it.int("days", 1), it.flag("all")) },
        "anime.next" to { next() },
        "anime.behind" to { behind() },
        "anime.changes" to { changes() },
        "anime.info" to { info(it.required("title")) },
        "anime.progress" to { a -> a.int("episode", 0).let { episode -> write(a.required("title"), "progress", episode) { TrackerContract.Action.SetProgress(it.id, episode) } } },
        "anime.status" to { a -> a.required("status").let { status -> write(a.required("title"), "status", status) { TrackerContract.Action.SetStatus(it.id, TrackerContract.status(status)) } } },
        "anime.refresh" to { tracker.perform(TrackerContract.Action.Refresh)?.let { refused(it) } ?: success() },
    )

    private fun HostTurn.unreadable(r: TrackerData<*>): JSONObject =
        failure(if (r == TrackerData.NoPermission) "denied" else "unavailable", tracker.failureText(r, locale))

    /** The tracker's own code for a change it did not take, with the sentence the user knows for it. */
    private fun HostTurn.refused(code: String): JSONObject = failure(code, TrackerContract.refusal(code, german))

    private suspend fun HostTurn.airing(from: LocalDate, days: Int, all: Boolean): JSONObject {
        status(R.string.agent_status_tracker)
        val to = from.plusDays(days.toLong())
        val rows = when (val r = tracker.airingRows(from, to, all)) { null -> return failure("unavailable", tracker.noCalendarText(locale)); is TrackerData.Ok -> r.value; else -> return unreadable(r) }
        if (rows.isNotEmpty()) show(tracker.calendarAnswer(from, to, all, span(from, to.minusDays(1)), locale).card)
        return success().put("episodes", rows.take(MAX_EPISODES).json(::episode))
    }

    private fun HostTurn.span(first: LocalDate, last: LocalDate): String {
        val format = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
        return if (first == last) first.format(format) else first.format(format) + " – " + last.format(format)
    }

    private fun episode(e: AiringItem) = JSONObject().put("title", e.title).put("episode", e.episode).put("at", moment(e.airingAt))

    private suspend fun HostTurn.next(): JSONObject {
        status(R.string.agent_status_tracker)
        val now = Instant.now()
        val rows = when (val r = tracker.airing(now, now.plusSeconds(NEXT_DAYS * DAY), true)) { is TrackerData.Ok -> r.value; else -> return unreadable(r) }
        val next = rows.firstOrNull(tracker::watched)
        if (next != null) show(tracker.nextAnswer(locale).card)
        return success().put("episodes", listOfNotNull(next).json(::episode))
    }

    private suspend fun HostTurn.behind(): JSONObject {
        status(R.string.agent_status_tracker)
        val list = when (val r = tracker.watching()) { is TrackerData.Ok -> r.value; else -> return unreadable(r) }
        val behind = list.filter { it.behindBy > 0 }.sortedByDescending { it.behindBy }
        // without the latest episode nobody knows whether the user is behind: that is not "nothing to catch up on"
        if (behind.isEmpty() && list.any { it.latestEpisode == null }) return unreadable(TrackerData.CacheMissing)
        if (behind.isNotEmpty()) show(tracker.behindAnswer(locale).card)
        return success().put("shows", behind.json { JSONObject().put("title", it.title).put("watched", it.progress).known("aired", it.latestEpisode) })
    }

    private suspend fun HostTurn.changes(): JSONObject {
        status(R.string.agent_status_tracker)
        val list = when (val r = tracker.watching()) { is TrackerData.Ok -> r.value; else -> return unreadable(r) }
        val moved = list.mapNotNull { show ->
            val was = show.previousAiringAt; val now = show.nextAiringAt
            if (was == null || now == null || was == now) null
            else JSONObject().put("title", show.title).put("episode", show.nextEpisode ?: (show.progress + 1)).put("was", moment(was)).put("now", moment(now))
        }
        if (moved.isNotEmpty()) show(tracker.changesAnswer(locale).card)
        return success().put("changes", moved.json { it })
    }

    private suspend fun HostTurn.info(title: String): JSONObject {
        status(R.string.agent_status_tracker)
        val list = when (val r = tracker.watching()) { is TrackerData.Ok -> r.value; else -> return unreadable(r) }
        val now = Instant.now()
        val airing = (tracker.airing(now, now.plusSeconds(INFO_DAYS * DAY), false) as? TrackerData.Ok)?.value.orEmpty()
        val best = FuzzyTitle.best(title, (list.flatMap { listOfNotNull(it.english, it.romaji) } + airing.flatMap { listOfNotNull(it.english, it.romaji) }).distinct())
            ?: return failure("not_found")
        val mine = list.firstOrNull { it.english == best || it.romaji == best }
        val next = airing.firstOrNull { it.english == best || it.romaji == best }
        show(tracker.titleAnswer(title, locale).card)
        val state = when { mine != null -> "watching"; next?.inMyList == true -> next.listStatus?.lowercase(Locale.ROOT); else -> "not_in_list" }
        return success().put("show", JSONObject().put("title", mine?.title ?: next?.title ?: best)
            .known("progress", mine?.progress).known("total", mine?.total).known("status", state)
            .known("next_episode", next?.episode ?: mine?.nextEpisode).known("next_at", (next?.airingAt ?: mine?.nextAiringAt)?.let(::moment)))
    }

    /**
     * A change the user confirmed, to the show on their list with exactly this title. The tracker gets the show's number and one
     * value; the model learns which show it was and its new state, [value] as [field].
     */
    private suspend fun HostTurn.write(title: String, field: String, value: Any, change: (WatchingItem) -> TrackerContract.Action): JSONObject {
        tracker.writeBlocker()?.let { return refused(it) }
        status(R.string.agent_status_tracker)
        val list = tracker.watchingList()
        val (show, name) = when (val aim = showTargets(list).aim(title) { all -> similar(title, all) }) {
            is Aim.Unknown -> return refused("not_in_list")
            is Aim.Offer -> return ambiguous(aim.choices)
            is Aim.Hit -> aim
        }
        val action = change(show)
        TrackerContract.check(action, show, show.total)?.let { return refused(it) }
        return tracker.perform(action)?.let { refused(it) } ?: success().put("title", name).put(field, value)
    }

    private fun similar(title: String, shows: List<Target<WatchingItem>>): List<Target<WatchingItem>> {
        fun titles(show: WatchingItem) = listOfNotNull(show.english, show.romaji)
        return FuzzyTitle.rank(title, shows.flatMap { titles(it.value) }.distinct(), limit = 2 * MAX_CHOICES)
            .flatMap { name -> shows.filter { name in titles(it.value) } }.distinct().take(MAX_CHOICES)
    }

    private companion object {
        const val DAY = 86_400L
        const val NEXT_DAYS = 14
        const val INFO_DAYS = 21
        const val MAX_EPISODES = 40
        const val MAX_CHOICES = 5
    }
}
