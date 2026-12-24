package app.iris.agent.host

import android.content.Context
import app.iris.capabilities.Aim
import app.iris.capabilities.HostArgs
import app.iris.capabilities.Prepared
import app.iris.capabilities.Target
import app.iris.capabilities.json
import app.iris.capabilities.known
import app.iris.capabilities.moment
import app.iris.capabilities.showTargets
import app.iris.skills.AiringItem
import app.iris.skills.FuzzyTitle
import app.iris.skills.TrackerContract
import app.iris.skills.TrackerData
import app.iris.skills.TrackerService
import app.iris.skills.WatchingItem
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import org.json.JSONObject

/** What a call changes about a show. */
private typealias Change = (HostArgs, WatchingItem) -> TrackerContract.Action

private fun progressChange(a: HostArgs, show: WatchingItem) = TrackerContract.Action.SetProgress(show.id, a.int("episode", 0))
private fun statusChange(a: HostArgs, show: WatchingItem) = TrackerContract.Action.SetStatus(show.id, TrackerContract.status(a.required("status")))

/** The user's anime tracker, read through its provider and changed only after a yes, with its own switch, permission and rate limit. */
internal class AnimeActions(context: Context) {
    private val tracker = TrackerService(context)

    val actions: Map<String, HostAction> = mapOf(
        "anime.airing" to { airing(it.date("date") ?: LocalDate.now(), it.int("days", 1), it.flag("all")) },
        "anime.next" to { next() },
        "anime.behind" to { behind() },
        "anime.changes" to { changes() },
        "anime.info" to { info(it.required("title")) },
        "anime.progress" to { a -> write(a, ::progressChange) { put("progress", a.int("episode", 0)) } },
        "anime.status" to { a -> write(a, ::statusChange) { put("status", a.required("status")) } },
        "anime.refresh" to { tracker.perform(TrackerContract.Action.Refresh)?.let { refused(it) } ?: success() },
    )
    val preparations: Map<String, HostPreparation> = mapOf("anime.progress" to { prepare(it, ::progressChange) }, "anime.status" to { prepare(it, ::statusChange) })

    private fun HostTurn.unreadable(r: TrackerData<*>): JSONObject =
        failure(if (r == TrackerData.NoPermission) "denied" else "unavailable", tracker.failureText(r, locale))

    /** The tracker's own code for a change it did not take, with the sentence the user knows for it. */
    private fun HostTurn.refused(code: String): JSONObject = failure(code, TrackerContract.refusal(code, german))

    private suspend fun HostTurn.airing(from: LocalDate, days: Int, all: Boolean): JSONObject {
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
        val now = Instant.now()
        val rows = when (val r = tracker.airing(now, now.plusSeconds(NEXT_DAYS * DAY), true)) { is TrackerData.Ok -> r.value; else -> return unreadable(r) }
        val next = rows.firstOrNull(tracker::watched)
        if (next != null) show(tracker.nextAnswer(locale).card)
        return success().put("episodes", listOfNotNull(next).json(::episode))
    }

    private suspend fun HostTurn.behind(): JSONObject {
        val list = when (val r = tracker.watching()) { is TrackerData.Ok -> r.value; else -> return unreadable(r) }
        val behind = list.filter { it.behindBy > 0 }.sortedByDescending { it.behindBy }
        // without the latest episode nobody knows whether the user is behind: that is not "nothing to catch up on"
        if (behind.isEmpty() && list.any { it.latestEpisode == null }) return unreadable(TrackerData.CacheMissing)
        if (behind.isNotEmpty()) show(tracker.behindAnswer(locale).card)
        return success().put("shows", behind.json { JSONObject().put("title", it.title).put("watched", it.progress).known("aired", it.latestEpisode) })
    }

    private suspend fun HostTurn.changes(): JSONObject {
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

    /** The change of [a] to the one show on the user's list that its title stands for, and the real title, for the question ([asking]) or for the change; [refuse] gets the reason when there is none. */
    private suspend inline fun HostTurn.changeOf(a: HostArgs, change: Change, asking: Boolean, refuse: (JSONObject) -> Nothing): Pair<TrackerContract.Action, String> {
        val title = a.required("title")
        tracker.writeBlocker()?.let { refuse(refused(it)) }
        val list = tracker.watchingList()
        val (show, name) = when (val one = showTargets(list).aim(title) { all -> similar(title, all) }.onlyOne(asking)) {
            is Aim.Unknown -> refuse(refused("not_in_list"))
            is Aim.Offer -> refuse(ambiguous(one.choices))
            is Aim.Hit -> one
        }
        val action = change(a, show)
        TrackerContract.check(action, show, show.total)?.let { refuse(refused(it)) }
        return action to name
    }

    private suspend fun HostTurn.prepare(a: HostArgs, change: Change): Prepared =
        Prepared.Ready(args = mapOf("title" to changeOf(a, change, asking = true) { return Prepared.Refused(it) }.second))

    /** A change the user confirmed. The tracker gets the show's number and one value; the model learns which show it was and its [state] now. */
    private suspend fun HostTurn.write(a: HostArgs, change: Change, state: JSONObject.() -> Unit): JSONObject {
        val (action, name) = changeOf(a, change, asking = false) { return it }
        return tracker.perform(action)?.let { refused(it) } ?: success().put("title", name).apply(state)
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
