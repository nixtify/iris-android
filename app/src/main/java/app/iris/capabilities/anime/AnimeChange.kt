package app.iris.capabilities.anime

import app.iris.capabilities.Capability
import app.iris.capabilities.HostArgs
import app.iris.capabilities.HostResult
import app.iris.capabilities.Prepared
import app.iris.capabilities.Target
import app.iris.capabilities.hit
import app.iris.capabilities.showTargets
import app.iris.skills.FuzzyTitle
import app.iris.skills.TrackerContract
import app.iris.skills.TrackerContract.Action
import app.iris.skills.TrackerService
import app.iris.skills.WatchingItem
import javax.inject.Inject
import org.json.JSONObject

/** Something the tracker carries out itself after the user's yes, with its own switch, permission and limit per hour. */
internal abstract class AnimeChange(protected val tracker: TrackerService) : Capability {
    /** [reason] is the tracker's own code. One the contract does not know is a failure like any other. */
    protected fun refused(reason: String, args: HostArgs): HostResult.Failed =
        HostResult.Failed(HostResult.Code.entries.firstOrNull { it.id == reason } ?: HostResult.Code.FAILED, message = TrackerContract.refusal(reason, args.locale.language == "de"))
}

/**
 * A change to the show on the user's list with exactly the title in the question. The tracker gets the show's number and one value;
 * the model learns which show it was and its new state.
 */
internal abstract class ShowChange(tracker: TrackerService) : AnimeChange(tracker) {
    /** What the tracker is told, and the same as [value] of the answer's [field]. */
    protected class Change(val action: Action, val field: String, val value: Any)

    protected abstract fun change(show: WatchingItem, args: HostArgs): Change

    /** Nobody is asked about a change the tracker refuses, and the question has the show's real title. */
    final override suspend fun prepare(args: HostArgs): Prepared =
        Prepared.Ready(args = mapOf("title" to checked(args, asking = true) { return Prepared.Refused(it) }.second))

    final override suspend fun run(args: HostArgs): HostResult {
        val (change, name) = checked(args, asking = false) { return it }
        tracker.perform(change.action)?.let { return refused(it, args) }
        return HostResult.Ok(JSONObject().put("title", name).put(change.field, change.value))
    }

    /** The change to the one show that the title stands for, and the show's real title. */
    private suspend inline fun checked(args: HostArgs, asking: Boolean, refuse: (HostResult.Failed) -> Nothing): Pair<Change, String> {
        tracker.writeBlocker()?.let { refuse(refused(it, args)) }
        val title = args.required("title")
        val (show, name) = showTargets(tracker.watchingList()).aim(title) { all -> similar(title, all) }.hit(asking, none = refused("not_in_list", args), refuse = refuse)
        val change = change(show, args)
        TrackerContract.check(change.action, show, show.total)?.let { refuse(refused(it, args)) }
        return change to name
    }

    private fun similar(title: String, shows: List<Target<WatchingItem>>): List<Target<WatchingItem>> {
        fun titles(show: WatchingItem) = listOfNotNull(show.english, show.romaji)
        return FuzzyTitle.rank(title, shows.flatMap { titles(it.value) }.distinct(), limit = 2 * MAX_CHOICES)
            .flatMap { name -> shows.filter { name in titles(it.value) } }.distinct().take(MAX_CHOICES)
    }

    private companion object { const val MAX_CHOICES = 5 }
}

/** The episode the user has watched last. */
internal class AnimeProgress @Inject constructor(tracker: TrackerService) : ShowChange(tracker) {
    override val action = "anime.progress"

    override fun change(show: WatchingItem, args: HostArgs) =
        args.int("episode", 0).let { Change(Action.SetProgress(show.id, it), "progress", it) }
}

/** Whether the user watches, plans, paused, finished or dropped a show. */
internal class AnimeStatus @Inject constructor(tracker: TrackerService) : ShowChange(tracker) {
    override val action = "anime.status"

    override fun change(show: WatchingItem, args: HostArgs) =
        args.required("status").let { Change(Action.SetStatus(show.id, TrackerContract.status(it)), "status", it) }
}

/** Asks the tracker to load its lists again; it decides when. */
internal class AnimeRefresh @Inject constructor(tracker: TrackerService) : AnimeChange(tracker) {
    override val action = "anime.refresh"

    /** Nobody is asked about what the tracker refuses anyway. */
    override suspend fun prepare(args: HostArgs): Prepared = tracker.refreshBlocker()?.let { Prepared.Refused(refused(it, args)) } ?: Prepared.Ready()

    override suspend fun run(args: HostArgs): HostResult = tracker.perform(Action.Refresh)?.let { refused(it, args) } ?: HostResult.Ok()
}
