package app.iris.capabilities.anime

import android.content.Context
import app.iris.capabilities.Capability
import app.iris.capabilities.HostArgs
import app.iris.capabilities.HostResult
import app.iris.capabilities.json
import app.iris.capabilities.known
import app.iris.capabilities.moment
import app.iris.skills.AiringItem
import app.iris.skills.FuzzyTitle
import app.iris.skills.TrackerCards
import app.iris.skills.TrackerData
import app.iris.skills.TrackerService
import app.iris.skills.WatchingItem
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import java.util.Locale
import javax.inject.Inject
import org.json.JSONObject

/** A question to the user's anime tracker, read through its provider. */
internal abstract class AnimeLookup(private val context: Context, protected val tracker: TrackerService, protected val clock: Clock) : Capability {
    final override val endsWithTurn = true

    protected fun cards(args: HostArgs) = TrackerCards(context, args.locale, clock)

    /** [answer] from what the tracker reported, or why it reported nothing. */
    protected inline fun <T> TrackerData<T>.answer(args: HostArgs, answer: (T) -> HostResult): HostResult =
        if (this is TrackerData.Ok) answer(value) else unreadable(this, args)

    protected fun unreadable(why: TrackerData<*>, args: HostArgs): HostResult =
        HostResult.Failed(if (why == TrackerData.NoPermission) HostResult.Code.DENIED else HostResult.Code.UNAVAILABLE, message = tracker.failureText(why, args.locale))

    /** What airs from now on for [days], of the user's list or [mine] = false of everything. */
    protected suspend fun soon(days: Long, mine: Boolean) = clock.instant().let { tracker.airing(it, it + Duration.ofDays(days), mine) }

    protected fun episode(e: AiringItem): JSONObject = JSONObject().put("title", e.title).put("episode", e.episode).put("at", moment(e.airingAt))
}

/** The episodes of one or several days, of the user's list or of everything. The past is allowed when the tracker knows it. */
internal class AnimeAiring @Inject constructor(@ApplicationContext context: Context, tracker: TrackerService, clock: Clock) : AnimeLookup(context, tracker, clock) {
    override val action = "anime.airing"

    override suspend fun run(args: HostArgs): HostResult {
        val from = args.date("date") ?: LocalDate.now(clock)
        val to = from.plusDays(args.int("days", 1).toLong())
        val read = tracker.airingRows(from, to, args.flag("all")) ?: return HostResult.Failed(HostResult.Code.UNAVAILABLE, message = tracker.noCalendarText(args.locale))
        return read.answer(args) { rows ->
            val last = to.minusDays(1)
            val card = cards(args).run { airing(rows, span(from, last), withDay = last > from) }
            HostResult.Ok(JSONObject().put("episodes", rows.take(MAX_EPISODES).json(::episode)), listOf(card).filter { rows.isNotEmpty() })
        }
    }

    private companion object { const val MAX_EPISODES = 40 }
}

/** The next episode of the user's list. */
internal class AnimeNext @Inject constructor(@ApplicationContext context: Context, tracker: TrackerService, clock: Clock) : AnimeLookup(context, tracker, clock) {
    override val action = "anime.next"

    override suspend fun run(args: HostArgs): HostResult = soon(DAYS_AHEAD, mine = true).answer(args) { rows ->
        val next = listOfNotNull(rows.firstOrNull(tracker::watched))
        HostResult.Ok(JSONObject().put("episodes", next.json(::episode)), next.map(cards(args)::next))
    }

    private companion object { const val DAYS_AHEAD = 14L }
}

/** Shows with aired episodes the user has not watched. */
internal class AnimeBehind @Inject constructor(@ApplicationContext context: Context, tracker: TrackerService, clock: Clock) : AnimeLookup(context, tracker, clock) {
    override val action = "anime.behind"

    override suspend fun run(args: HostArgs): HostResult = tracker.watching().answer(args) { list ->
        val behind = list.filter { it.behindBy > 0 }.sortedByDescending { it.behindBy }
        // without the latest episode nobody knows whether the user is behind: that is not "nothing to catch up on"
        if (behind.isEmpty() && list.any { it.latestEpisode == null }) return@answer unreadable(TrackerData.CacheMissing, args)
        HostResult.Ok(JSONObject().put("shows", behind.json { JSONObject().put("title", it.title).put("watched", it.progress).known("aired", it.latestEpisode) }),
            listOf(cards(args).behind(behind)).filter { behind.isNotEmpty() })
    }
}

/** Shows whose next episode was moved. */
internal class AnimeChanges @Inject constructor(@ApplicationContext context: Context, tracker: TrackerService, clock: Clock) : AnimeLookup(context, tracker, clock) {
    override val action = "anime.changes"

    override suspend fun run(args: HostArgs): HostResult = tracker.watching().answer(args) { list ->
        val moved = list.filter { it.previousAiringAt != null && it.nextAiringAt != null && it.previousAiringAt != it.nextAiringAt }
        HostResult.Ok(JSONObject().put("changes", moved.json(::change)), listOf(cards(args).moved(moved)).filter { moved.isNotEmpty() })
    }

    private fun change(show: WatchingItem) = JSONObject().put("title", show.title).put("episode", show.nextEpisode ?: (show.progress + 1))
        .put("was", moment(show.previousAiringAt!!)).put("now", moment(show.nextAiringAt!!))
}

/** Where the user stands with one show and when it goes on. The title may be garbled; one that resembles none is not guessed. */
internal class AnimeInfo @Inject constructor(@ApplicationContext context: Context, tracker: TrackerService, clock: Clock) : AnimeLookup(context, tracker, clock) {
    override val action = "anime.info"

    override suspend fun run(args: HostArgs): HostResult {
        val airing = (soon(DAYS_AHEAD, mine = false) as? TrackerData.Ok)?.value.orEmpty()
        return tracker.watching().answer(args) { list ->
            val best = FuzzyTitle.best(args.required("title"), (list.flatMap { listOfNotNull(it.english, it.romaji) } + airing.flatMap { listOfNotNull(it.english, it.romaji) }).distinct())
                ?: return@answer HostResult.Failed(HostResult.Code.NOT_FOUND)
            val mine = list.firstOrNull { it.english == best || it.romaji == best }
            val next = airing.firstOrNull { it.english == best || it.romaji == best }
            HostResult.Ok(JSONObject().put("show", JSONObject().put("title", mine?.title ?: next?.title ?: best)
                .known("progress", mine?.progress).known("total", mine?.total).known("status", status(mine, next))
                .known("next_episode", next?.episode ?: mine?.nextEpisode).known("next_at", (next?.airingAt ?: mine?.nextAiringAt)?.let(::moment))),
                listOfNotNull(cards(args).run { (next?.let(::upcoming) ?: mine?.takeIf { it.nextAiringAt != null }?.let(::upcoming))?.let(::release) }))
        }
    }

    private fun status(mine: WatchingItem?, next: AiringItem?): String? = when {
        mine != null -> "watching"
        next?.inMyList == true -> next.listStatus?.lowercase(Locale.ROOT)
        else -> "not_in_list"
    }

    private companion object { const val DAYS_AHEAD = 21L }
}
