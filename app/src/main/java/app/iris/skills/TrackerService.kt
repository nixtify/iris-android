package app.iris.skills

import android.content.Context
import android.database.Cursor
import android.net.Uri
import app.iris.assistant.ChatCard
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.WeakHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One show on the user's watching list, as the tracker app reports it. */
data class WatchingItem(
    val id: Long, val romaji: String, val english: String?, val cover: String?, val progress: Int,
    val latestEpisode: Int?, val nextEpisode: Int?, val nextAiringAt: Long?, val url: String?,
    /** v2: total episodes, where the time comes from ("anilist" / "extension:<id>"), and the time it was moved from. */
    val total: Int? = null, val source: String? = null, val previousAiringAt: Long? = null,
) {
    val title: String get() = english?.takeIf { it.isNotBlank() } ?: romaji
    val behindBy: Int get() = max(0, (latestEpisode ?: progress) - progress)
}

/** One episode airing at a time, as the tracker app reports it. */
data class AiringItem(
    val id: Long, val romaji: String, val english: String?, val cover: String?, val episode: Int, val airingAt: Long,
    val inMyList: Boolean, val listStatus: String?, val url: String?,
    val source: String? = null, val previousAiringAt: Long? = null,
) {
    val title: String get() = english?.takeIf { it.isNotBlank() } ?: romaji
}

sealed interface TrackerData<out T> {
    data class Ok<T>(val value: T) : TrackerData<T>
    data object NoApp : TrackerData<Nothing>
    data object NoPermission : TrackerData<Nothing>
    data object Unavailable : TrackerData<Nothing>
    data object CacheMissing : TrackerData<Nothing>
}

/**
 * Reads anime tracking data from an installed tracker app through a small, generic Android interface (a read-only content
 * provider, documented in docs/TRACKER_CONTRACT.md). The tracker app only hands out data; nothing in it is specific to
 * Iris, and Iris does not know the tracker's login. Without a tracker installed, or without the permission, Iris says so.
 *
 * The shows are drawn as a list with covers; tapping one opens the tracker's own page for it (the web address the tracker
 * reports, which the tracker app handles itself).
 *
 * The changes of the last hour are counted for the whole app, whoever made them: the answers without the AI have a service of their own.
 */
@Singleton
class TrackerService @Inject constructor(@ApplicationContext private val context: Context) {

    /** The authority of the first installed tracker that offers the interface, or null. */
    fun authority(): String? {
        val pm = context.packageManager
        val chosen = context.getSharedPreferences("iris-tracker", Context.MODE_PRIVATE).getString("authority", null)
        val candidates = listOfNotNull(chosen) + KNOWN_PACKAGES.map { "$it.tracker" }
        return candidates.firstOrNull { runCatching { pm.resolveContentProvider(it, 0) }.getOrNull() != null }
    }

    val available: Boolean get() = authority() != null

    /** The permission the tracker declares for reading its data, for the package behind [authority]. */
    fun permission(): String? = authority()?.removeSuffix(".tracker")?.let { "$it.permission.READ_TRACKER_DATA" }

    val permitted: Boolean get() = permission()?.let {
        androidx.core.content.ContextCompat.checkSelfPermission(context, it) == android.content.pm.PackageManager.PERMISSION_GRANTED
    } == true

    /** The tracker app's name, as its launcher shows it, or null. */
    fun appLabel(): String? {
        val pkg = authority()?.removeSuffix(".tracker") ?: return null
        val pm = context.packageManager
        return runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrNull()
    }

    suspend fun watching(): TrackerData<List<WatchingItem>> = query("watching", emptyMap()) { c ->
        WatchingItem(
            id = c.long("media_id") ?: return@query null,
            romaji = c.str("title_romaji") ?: c.str("title_english") ?: return@query null,
            english = c.str("title_english"), cover = c.str("cover_url"),
            progress = c.int("progress") ?: 0, latestEpisode = c.int("latest_episode"),
            nextEpisode = c.int("next_episode"), nextAiringAt = c.long("next_airing_at"), url = c.str("site_url"),
            total = c.int("episodes_total"), source = c.str("release_source"), previousAiringAt = c.long("previous_airing_at"),
        )
    }

    suspend fun airing(from: Instant, to: Instant, onlyMine: Boolean): TrackerData<List<AiringItem>> =
        query("airing", mapOf("from" to from.epochSecond.toString(), "to" to to.epochSecond.toString(), "mine" to if (onlyMine) "1" else "0")) { c ->
            AiringItem(
                id = c.long("media_id") ?: return@query null,
                romaji = c.str("title_romaji") ?: c.str("title_english") ?: return@query null,
                english = c.str("title_english"), cover = c.str("cover_url"),
                episode = c.int("episode") ?: return@query null, airingAt = c.long("airing_at") ?: return@query null,
                inMyList = (c.int("in_my_list") ?: 0) == 1, listStatus = c.str("list_status"), url = c.str("site_url"),
                source = c.str("release_source"), previousAiringAt = c.long("previous_airing_at"),
            )
        }.let { r -> if (r is TrackerData.Ok) TrackerData.Ok(r.value.sortedBy { it.airingAt }) else r }

    private suspend fun <T : Any> query(path: String, params: Map<String, String>, row: (Cursor) -> T?): TrackerData<List<T>> {
        val authority = authority() ?: return TrackerData.NoApp
        return withContext(Dispatchers.IO) {
            try {
                val uri = Uri.parse("content://$authority/$path").buildUpon().apply { params.forEach { (k, v) -> appendQueryParameter(k, v) } }.build()
                val cursor = context.contentResolver.query(uri, null, null, null, null) ?: return@withContext TrackerData.Unavailable
                cursor.use { c ->
                    when (c.extras.getString("tracker_status")) {
                        "cache_missing", "signed_out" -> return@withContext TrackerData.CacheMissing
                        "unsupported" -> return@withContext TrackerData.Unavailable
                    }
                    if (c.count > 1000) return@withContext TrackerData.Unavailable
                    val out = ArrayList<T>()
                    while (c.moveToNext()) row(c)?.let(out::add)
                    TrackerData.Ok(out)
                }
            } catch (_: SecurityException) {
                TrackerData.NoPermission
            } catch (_: Exception) {
                TrackerData.Unavailable
            }
        }
    }

    // --- contract v2: capabilities, calendar with history, permissioned actions -----------------------

    @Volatile private var caps: Pair<TrackerContract.Capabilities, Long>? = null
    private val writes = synchronized(limits) { limits.getOrPut(context.applicationContext ?: context) { TrackerContract.RateLimiter() } }

    /** What this tracker version offers; v1 (read only) when it does not answer. Cached for five minutes. */
    suspend fun capabilities(): TrackerContract.Capabilities {
        caps?.takeIf { System.currentTimeMillis() - it.second < 5 * 60_000L }?.let { return it.first }
        val authority = authority() ?: return TrackerContract.Capabilities.NONE
        val result = withContext(Dispatchers.IO) {
            runCatching { context.contentResolver.call(Uri.parse("content://$authority"), "capabilities", null, null) }.getOrNull()
        }
        val parsed = TrackerContract.parseCapabilities(result?.keySet()?.associateWith { result.get(it) })
        caps = parsed to System.currentTimeMillis()
        return parsed
    }

    /** Iris-side switch (default off): writes need this AND Android's permission AND a yes in the chat. */
    var writeEnabled: Boolean
        get() = context.getSharedPreferences("iris-tracker", Context.MODE_PRIVATE).getBoolean("write_enabled", false)
        set(v) { context.getSharedPreferences("iris-tracker", Context.MODE_PRIVATE).edit().putBoolean("write_enabled", v).apply() }

    fun writePermission(): String? = authority()?.removeSuffix(".tracker")?.let { it + TrackerContract.WRITE_PERMISSION }
    val writePermitted: Boolean get() = writePermission()?.let {
        androidx.core.content.ContextCompat.checkSelfPermission(context, it) == android.content.pm.PackageManager.PERMISSION_GRANTED
    } == true

    /** As [writeBlocker], for the request to load the lists again, which not every version takes. */
    suspend fun refreshBlocker(): String? = writeBlocker() ?: "unsupported".takeUnless { capabilities().refresh }

    /** The reason key (see [TrackerContract.refusal]) if a write cannot even be tried, else null. */
    suspend fun writeBlocker(): String? = when {
        !available -> "no_app"
        !writeEnabled -> "disabled"
        !writePermitted -> "no_permission"
        !capabilities().write -> "unsupported"
        else -> null
    }

    /** Carries out one confirmed action. Returns null on success or a reason key. Only a show number and one value ever leave Iris. */
    suspend fun perform(action: TrackerContract.Action): String? {
        (if (action == TrackerContract.Action.Refresh) refreshBlocker() else writeBlocker())?.let { return it }
        if (!writes.tryAcquire()) return "rate_limit"
        val authority = authority() ?: return "no_app"
        val (method, extras) = when (action) {
            is TrackerContract.Action.SetProgress -> "set_progress" to android.os.Bundle().apply { putLong("media_id", action.mediaId); putInt("progress", action.progress) }
            is TrackerContract.Action.SetStatus -> "set_status" to android.os.Bundle().apply { putLong("media_id", action.mediaId); putString("status", action.status) }
            TrackerContract.Action.Refresh -> "refresh" to android.os.Bundle()
        }
        return withContext(Dispatchers.IO) {
            try {
                val r = context.contentResolver.call(Uri.parse("content://$authority"), method, null, extras) ?: return@withContext "unsupported"
                if (r.getBoolean("ok")) null else r.getString("error") ?: "failed"
            } catch (_: SecurityException) { "no_permission" } catch (_: IllegalArgumentException) { "unsupported" } catch (_: Exception) { "failed" }
        }
    }

    /** The user's watching list for matching a spoken title; empty if the tracker does not answer. */
    suspend fun watchingList(): List<WatchingItem> = (watching() as? TrackerData.Ok)?.value.orEmpty()

    /**
     * Anime calendar for the days [from] until [toExclusive] (the past is allowed). Default scope is the user's own list; [all] means exactly
     * what Kiyori's calendar screen shows with its own filters, and is only used when the user asked for everything.
     */
    suspend fun calendarAnswer(from: LocalDate, toExclusive: LocalDate, all: Boolean, label: String, locale: Locale, upcomingOnly: Boolean = false): Answer {
        val en = locale.language != "de"
        val rows0 = when (val r = airingRows(from, toExclusive, all)) {
            null -> return Answer(noCalendarText(locale), null, null, ok = false)
            is TrackerData.Ok -> r.value
            else -> return failure(r, en)
        }
        val nowEpoch = Instant.now().epochSecond
        val rows = if (upcomingOnly) rows0.filter { it.airingAt >= nowEpoch } else rows0
        if (upcomingOnly && rows.isEmpty()) return Answer(if (en) "Nothing more is airing $label." else "Es kommt $label nichts mehr raus.", null, null)
        if (upcomingOnly) return calendarListAnswer(rows, all, if (en) "still to come $label" else "$label noch", locale, from, toExclusive, yes = true)
        if (rows.isEmpty()) return Answer(
            if (all) (if (en) "Nothing is in the calendar $label." else "Im Kalender steht $label nichts.")
            else (if (en) "Nothing from your list airs $label." else "Aus deiner Liste erscheint $label nichts."), null, null,
        )
        return calendarListAnswer(rows, all, label, locale, from, toExclusive)
    }

    /**
     * The episodes airing between [from] and [toExclusive]: from the user's list, or with [all] the tracker's whole calendar. Null
     * when this version of the tracker cannot show that ([noCalendarText]).
     */
    suspend fun airingRows(from: LocalDate, toExclusive: LocalDate, all: Boolean): TrackerData<List<AiringItem>>? {
        val zone = ZoneId.systemDefault()
        val fromI = from.atStartOfDay(zone).toInstant(); val toI = toExclusive.atStartOfDay(zone).toInstant()
        val read = when {
            capabilities().calendar -> query("calendar", mapOf("from" to fromI.epochSecond.toString(), "to" to toI.epochSecond.toString(), "scope" to if (all) "all" else "mine")) { c -> airingRow(c) }
            !all && !from.isBefore(LocalDate.now()) -> airing(fromI, toI, true).let { r -> if (r is TrackerData.Ok) TrackerData.Ok(r.value.filter(::watched)) else r }
            else -> return null
        }
        return if (read is TrackerData.Ok) TrackerData.Ok(read.value.sortedBy { it.airingAt }) else read
    }

    /** On the user's list and being watched (a tracker that sends no list status shares only such shows). */
    internal fun watched(item: AiringItem) = item.inMyList && (item.listStatus == null || item.listStatus in setOf("CURRENT", "REPEATING"))

    fun noCalendarText(locale: Locale): String =
        if (locale.language != "de") "Your version of the tracker app cannot show past days or the full calendar yet." else "Deine Version der Tracker-App kann noch keine vergangenen Tage und nicht den ganzen Kalender anzeigen."

    /** Why the tracker could not be read, as said to the user. */
    internal fun failureText(r: TrackerData<*>, locale: Locale): String = failure(r, locale.language != "de").text

    private fun calendarListAnswer(rows: List<AiringItem>, all: Boolean, label: String, locale: Locale, from: LocalDate, toExclusive: LocalDate, yes: Boolean = false): Answer {
        val en = locale.language != "de"
        val card = TrackerCards(context, locale).airing(rows, label.replaceFirstChar { it.uppercase() }, withDay = toExclusive.isAfter(from.plusDays(1)))
        val head = if (yes) (if (en) "Yes, ${rows.size} more: " else "Ja, noch ${rows.size}:") else if (all) (if (en) "${rows.size} in the calendar $label:" else "${rows.size} im Kalender $label:") else (if (en) "${rows.size} from your list $label:" else "${rows.size} aus deiner Liste $label:")
        val spoken = spokenList(rows.map { it.english to timeOf(it.airingAt, locale) }, en)
        return Answer(head, card, "$label: $spoken",
            shown = animeShown(rows.take(MAX_ITEMS).map { AnimeRow(it.id, it.title, null, it.episode, it.airingAt) }, locale))
    }

    /** Shows whose release time was moved (by an extension refresh or AniList), so the user can see what shifted. */
    suspend fun changesAnswer(locale: Locale): Answer {
        val en = locale.language != "de"
        return when (val r = watching()) {
            is TrackerData.Ok -> {
                val moved = r.value.filter { it.previousAiringAt != null && it.nextAiringAt != null }
                if (moved.isEmpty()) Answer(
                    if (en) "Nothing on your list has been moved. If you expect a change, ask me to refresh the tracker." else "Bei nichts auf deiner Liste wurde etwas verschoben. Wenn du eine Änderung erwartest, bitte mich, den Tracker zu aktualisieren.", null, null,
                ) else {
                    Answer(if (en) "${moved.size} release time(s) moved:" else "${moved.size} Erscheinungszeit(en) verschoben:", TrackerCards(context, locale).moved(moved), spokenList(moved.map { it.english to dayTime(it.nextAiringAt!!, locale) }, en))
                }
            }
            else -> failure(r, en)
        }
    }

    /** The shows just listed, so "I watched the second one" or "set that one to paused" can point at them. */
    private data class AnimeRow(val id: Long, val title: String, val progress: Int? = null, val episode: Int? = null, val at: Long? = null)
    private fun animeShown(entries: List<AnimeRow>, locale: Locale) = org.stypox.dicio.iris.dialog.ShownList("anime",
        entries.map { r -> org.stypox.dicio.iris.dialog.Entity("anime", r.title, buildMap {
            put("id", r.id.toString()); r.progress?.let { put("progress", it.toString()) }; r.episode?.let { put("episode", it.toString()) }; r.at?.let { put("time", dayTime(it, locale)) } }) },
        if (entries.size == 1) 0 else -1)

    private fun airingRow(c: Cursor): AiringItem? = AiringItem(
        id = c.long("media_id") ?: return null, romaji = c.str("title_romaji") ?: c.str("title_english") ?: return null,
        english = c.str("title_english"), cover = c.str("cover_url"), episode = c.int("episode") ?: return null, airingAt = c.long("airing_at") ?: return null,
        inMyList = (c.int("in_my_list") ?: 0) == 1, listStatus = c.str("list_status"), url = c.str("site_url"),
        source = c.str("release_source"), previousAiringAt = c.long("previous_airing_at"),
    )

    // --- answers ---------------------------------------------------------------------------------

    /** Shows the user has aired episodes waiting for. */
    suspend fun behindAnswer(locale: Locale): Answer {
        val en = locale.language != "de"
        return when (val r = watching()) {
            is TrackerData.Ok -> {
                val behind = r.value.filter { it.behindBy > 0 }.sortedByDescending { it.behindBy }
                if (behind.isEmpty() && r.value.any { it.latestEpisode == null }) return failure(TrackerData.CacheMissing, en)
                if (behind.isEmpty()) Answer(
                    if (en) "You are caught up on everything you are watching." else "Du bist bei allem, was du schaust, auf dem neuesten Stand.", null, null,
                ) else {
                    Answer(
                        if (en) "You have ${behind.size} to catch up on:" else "Bei ${behind.size} bist du noch im Rückstand:",
                        TrackerCards(context, locale).behind(behind),
                        spokenBehind(behind, en),
                        shown = animeShown(behind.take(MAX_ITEMS).map { AnimeRow(it.id, it.title, it.progress, it.progress + 1, null) }, locale),
                    )
                }
            }
            else -> failure(r, en)
        }
    }

    /** The next episode that airs from the user's list after now. */
    suspend fun nextAnswer(locale: Locale): Answer {
        val en = locale.language != "de"
        val now = Instant.now()
        val cards = TrackerCards(context, locale)
        return when (val r = airing(now, now.plusSeconds(14 * 86_400L), true)) {
            is TrackerData.Ok -> {
                val next = r.value.firstOrNull(::watched)
                if (next == null) Answer(trackerString(locale, com.anisync.android.R.string.tracker_no_known_next), null, null)
                else Answer(
                    if (en) "Next up:" else "Als Nächstes:",
                    cards.next(next),
                    next.english?.let { "$it, ${cards.episode(next.episode)}, ${dayTime(next.airingAt, locale)}" },
                    shown = animeShown(listOf(AnimeRow(next.id, next.title, null, next.episode, next.airingAt)), locale),
                )
            }
            else -> failure(r, en)
        }
    }

    /** "When does X air?" with a forgiving title match, because speech recognition garbles names. */
    suspend fun titleAnswer(query: String, locale: Locale): Answer {
        val en = locale.language != "de"
        val now = Instant.now()
        val airing = when (val r = airing(now, now.plusSeconds(21 * 86_400L), true)) {
            is TrackerData.Ok -> r.value
            else -> return failure(r, en)
        }
        val watching = (watching() as? TrackerData.Ok)?.value.orEmpty()
        val names = (airing.flatMap { listOfNotNull(it.english, it.romaji) } + watching.flatMap { listOfNotNull(it.english, it.romaji) }).distinct()
        val best = FuzzyTitle.best(query, names) ?: return Answer(
            if (en) "I could not find a show like \"$query\" in the coming weeks." else "Ich habe keine Serie wie \"$query\" in den nächsten Wochen gefunden.", null, null,
        )
        val hit = airing.firstOrNull { it.english == best || it.romaji == best }
        val w = watching.firstOrNull { it.english == best || it.romaji == best }
        val cards = TrackerCards(context, locale)
        val item = when {
            hit != null -> cards.upcoming(hit)
            w?.nextAiringAt != null -> cards.upcoming(w)
            else -> return Answer(if (en) "I found $best, but no upcoming episode is scheduled." else "Ich habe $best gefunden, aber es ist keine Folge angesetzt.", null, null)
        }
        return Answer(
            if (en) "I think you mean ${item.title}:" else "Ich glaube, du meinst ${item.title}:",
            cards.release(item),
            (hit?.english ?: w?.english)?.let { "$it, ${item.subtitle}" },
        )
    }

    private fun failure(r: TrackerData<*>, en: Boolean): Answer = Answer(
        when (r) {
            TrackerData.NoApp -> if (en) "I do not see an anime tracker app that shares its data with me. See Settings, Skills, Anime tracker."
            else "Ich sehe keine Anime-Tracker-App, die ihre Daten mit mir teilt. Siehe Einstellungen, Fähigkeiten, Anime-Tracker."
            TrackerData.NoPermission -> if (en) "The tracker app needs your permission to share its data with Iris. Allow it in Settings, Skills, Anime tracker."
            else "Die Tracker-App braucht deine Erlaubnis, ihre Daten mit Iris zu teilen. Erlaube sie unter Einstellungen, Fähigkeiten, Anime-Tracker."
            TrackerData.CacheMissing -> {
                val locale = if (en) Locale.ENGLISH else Locale.GERMAN
                context.createConfigurationContext(android.content.res.Configuration(context.resources.configuration).apply { setLocale(locale) })
                    .getString(com.anisync.android.R.string.tracker_cache_missing)
            }
            else -> if (en) "The tracker app did not answer." else "Die Tracker-App hat nicht geantwortet."
        }, null, null, ok = false,
    )

    class Answer(val text: String, val card: ChatCard?, val spoken: String?, val ok: Boolean = true, val shown: org.stypox.dicio.iris.dialog.ShownList? = null)

    private fun trackerString(locale: Locale, id: Int, vararg args: Any): String = context.createConfigurationContext(
        android.content.res.Configuration(context.resources.configuration).apply { setLocale(locale) },
    ).getString(id, *args)

    private fun timeOf(epoch: Long, locale: Locale) = TrackerCards(context, locale).time(epoch)
    private fun dayTime(epoch: Long, locale: Locale) = TrackerCards(context, locale).dayTime(epoch)

    /** Only English titles are read out, because the voice garbles the Japanese ones; with none, only the count. */
    private fun spokenList(entries: List<Pair<String?, String>>, en: Boolean): String {
        val named = entries.filter { !it.first.isNullOrBlank() }
        if (named.isEmpty()) return if (en) "${entries.size} episodes, see the list." else "${entries.size} Folgen, siehe Liste."
        val head = named.take(4).joinToString(", ") { (t, time) -> "$t ${if (en) "at" else "um"} $time" }
        val rest = entries.size - minOf(named.size, 4)
        return head + if (rest > 0) (if (en) " and $rest more" else " und $rest weitere") else ""
    }

    private fun spokenBehind(behind: List<WatchingItem>, en: Boolean): String {
        val named = behind.mapNotNull { it.english?.takeIf { t -> t.isNotBlank() } }
        if (named.isEmpty()) return if (en) "You are behind on ${behind.size} shows, see the list." else "Du bist bei ${behind.size} Serien im Rückstand, siehe Liste."
        val head = named.take(4).joinToString(", ")
        val rest = behind.size - minOf(named.size, 4)
        return (if (en) "You are behind on $head" else "Du bist im Rückstand bei $head") + if (rest > 0) (if (en) " and $rest more." else " und $rest weiteren.") else "."
    }

    private fun Cursor.idx(n: String) = getColumnIndex(n)
    private fun Cursor.str(n: String): String? = idx(n).takeIf { it >= 0 && !isNull(it) }?.let { getString(it) }?.takeIf { it.isNotBlank() }
    private fun Cursor.int(n: String): Int? = idx(n).takeIf { it >= 0 && !isNull(it) }?.let { getInt(it) }
    private fun Cursor.long(n: String): Long? = idx(n).takeIf { it >= 0 && !isNull(it) }?.let { getLong(it) }

    companion object {
        const val MAX_ITEMS = 8

        /** Packages known to offer the interface; their authority is "<package>.tracker". */
        val KNOWN_PACKAGES = listOf("app.kiyori", "app.kiyori.debug", "com.axiel7.anihyou", "com.axiel7.anihyou.debug")

        /** One for each app context, of which there is one, but for tests. */
        private val limits = WeakHashMap<Context, TrackerContract.RateLimiter>()
    }
}
