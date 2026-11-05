package app.iris.skills

import android.content.Context
import android.database.Cursor
import android.net.Uri
import app.iris.assistant.ChatCard
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One show on the user's watching list, as the tracker app reports it. */
data class WatchingItem(
    val id: Long, val romaji: String, val english: String?, val cover: String?, val progress: Int,
    val latestEpisode: Int?, val nextEpisode: Int?, val nextAiringAt: Long?, val url: String?,
) {
    val title: String get() = english?.takeIf { it.isNotBlank() } ?: romaji
    val behindBy: Int get() = max(0, (latestEpisode ?: progress) - progress)
}

/** One episode airing at a time, as the tracker app reports it. */
data class AiringItem(
    val id: Long, val romaji: String, val english: String?, val cover: String?, val episode: Int, val airingAt: Long,
    val inMyList: Boolean, val listStatus: String?, val url: String?,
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
 */
class TrackerService(private val context: Context) {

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

    // --- answers ---------------------------------------------------------------------------------

    /** What airs between [from] and [to] on the user's list. [label] is the day as said ("today"). */
    suspend fun airingAnswer(from: Instant, to: Instant, label: String, locale: Locale, onlyMine: Boolean = true): Answer {
        val en = locale.language != "de"
        return when (val r = airing(from, to, onlyMine)) {
            is TrackerData.Ok -> {
                val shown = r.value.filter { !onlyMine || it.inMyList && (it.listStatus == null || it.listStatus in setOf("CURRENT", "REPEATING")) }
                if (shown.isEmpty()) Answer(
                    trackerString(locale, com.anisync.android.R.string.tracker_no_known_airing, label), null, null,
                ) else {
                    val items = shown.take(MAX_ITEMS).map { Item(it.title, "${episodeLabel(it.episode, en)} · ${timeOf(it.airingAt, locale)}", it.cover, it.url) }
                    val spoken = spokenList(shown.map { it.english to "${timeOfSpoken(it.airingAt, locale)}" }, en)
                    Answer(
                        if (en) "${shown.size} from your list airs $label:" else "${shown.size} aus deiner Liste erscheint $label:",
                        mediaList(label.replaceFirstChar { it.uppercase() }, items, (shown.size - MAX_ITEMS).coerceAtLeast(0)),
                        (if (en) "$label: " else "$label: ") + spoken,
                    )
                }
            }
            else -> failure(r, en)
        }
    }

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
                    val items = behind.take(MAX_ITEMS).map {
                        Item(it.title, if (en) "Episode ${it.progress + 1} next · ${it.behindBy} behind" else "Als Nächstes Folge ${it.progress + 1} · ${it.behindBy} im Rückstand", it.cover, it.url)
                    }
                    Answer(
                        if (en) "You have ${behind.size} to catch up on:" else "Bei ${behind.size} bist du noch im Rückstand:",
                        mediaList(if (en) "Behind" else "Im Rückstand", items, (behind.size - MAX_ITEMS).coerceAtLeast(0)),
                        spokenBehind(behind, en),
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
        return when (val r = airing(now, now.plusSeconds(14 * 86_400L), true)) {
            is TrackerData.Ok -> {
                val next = r.value.firstOrNull { it.inMyList && (it.listStatus == null || it.listStatus in setOf("CURRENT", "REPEATING")) }
                if (next == null) Answer(trackerString(locale, com.anisync.android.R.string.tracker_no_known_next), null, null)
                else Answer(
                    if (en) "Next up:" else "Als Nächstes:",
                    mediaList(if (en) "Next episode" else "Nächste Folge", listOf(Item(next.title, "${episodeLabel(next.episode, en)} · ${dayTime(next.airingAt, locale)}", next.cover, next.url))),
                    next.english?.let { "$it, ${episodeLabel(next.episode, en)}, ${dayTime(next.airingAt, locale)}" },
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
        val item = when {
            hit != null -> Item(hit.title, "${episodeLabel(hit.episode, en)} · ${dayTime(hit.airingAt, locale)}", hit.cover, hit.url)
            w?.nextAiringAt != null -> Item(w.title, "${episodeLabel(w.nextEpisode ?: (w.progress + 1), en)} · ${dayTime(w.nextAiringAt, locale)}", w.cover, w.url)
            else -> return Answer(if (en) "I found $best, but no upcoming episode is scheduled." else "Ich habe $best gefunden, aber es ist keine Folge angesetzt.", null, null)
        }
        return Answer(
            if (en) "I think you mean ${item.title}:" else "Ich glaube, du meinst ${item.title}:",
            mediaList(if (en) "Release" else "Erscheinung", listOf(item)),
            (hit?.english ?: w?.english)?.let { "$it, ${item.subtitle}" },
        )
    }

    private fun failure(r: TrackerData<*>, en: Boolean): Answer = Answer(
        when (r) {
            TrackerData.NoApp -> if (en) "I do not see an anime tracker app that shares its data with me. See Settings, Services, Anime tracker."
            else "Ich sehe keine Anime-Tracker-App, die ihre Daten mit mir teilt. Siehe Einstellungen, Dienste, Anime-Tracker."
            TrackerData.NoPermission -> if (en) "The tracker app needs your permission to share its data with Iris. Allow it in Settings, Services, Anime tracker."
            else "Die Tracker-App braucht deine Erlaubnis, ihre Daten mit Iris zu teilen. Erlaube sie unter Einstellungen, Dienste, Anime-Tracker."
            TrackerData.CacheMissing -> {
                val locale = if (en) Locale.ENGLISH else Locale.GERMAN
                context.createConfigurationContext(android.content.res.Configuration(context.resources.configuration).apply { setLocale(locale) })
                    .getString(com.anisync.android.R.string.tracker_cache_missing)
            }
            else -> if (en) "The tracker app did not answer." else "Die Tracker-App hat nicht geantwortet."
        }, null, null, ok = false,
    )

    data class Item(val title: String, val subtitle: String, val cover: String?, val url: String?) {
        fun card() = ChatCard.MediaList.Item(title, subtitle, cover, url)
    }

    class Answer(val text: String, val card: ChatCard?, val spoken: String?, val ok: Boolean = true)

    private fun trackerString(locale: Locale, id: Int, vararg args: Any): String = context.createConfigurationContext(
        android.content.res.Configuration(context.resources.configuration).apply { setLocale(locale) },
    ).getString(id, *args)

    private fun mediaList(title: String, items: List<Item>, more: Int = 0) = ChatCard.MediaList(title, items.map { it.card() }, more)

    private fun episodeLabel(n: Int, en: Boolean) = if (en) "Episode $n" else "Folge $n"
    private fun timeOf(epoch: Long, locale: Locale) = ClockFormat.formatter(context, locale).format(Instant.ofEpochSecond(epoch).atZone(ZoneId.systemDefault()))
    private fun timeOfSpoken(epoch: Long, locale: Locale) = timeOf(epoch, locale)
    private fun dayTime(epoch: Long, locale: Locale): String {
        val z = Instant.ofEpochSecond(epoch).atZone(ZoneId.systemDefault())
        val day = when (z.toLocalDate()) {
            LocalDate.now() -> if (locale.language == "de") "heute" else "today"
            LocalDate.now().plusDays(1) -> if (locale.language == "de") "morgen" else "tomorrow"
            else -> z.format(DateTimeFormatter.ofPattern("EEEE d. MMM", locale))
        }
        return "$day ${timeOf(epoch, locale)}"
    }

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
    }
}
