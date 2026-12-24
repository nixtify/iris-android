package app.iris.skills

import android.content.Context
import app.iris.assistant.ChatCard
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** The cards of the anime tracker, made from what the tracker reported. */
internal class TrackerCards(private val context: Context, private val locale: Locale, private val clock: Clock = Clock.systemDefaultZone()) {
    private val german = locale.language == "de"

    /** Episodes by the time they air. [withDay]: they are of several days. */
    fun airing(rows: List<AiringItem>, title: String, withDay: Boolean): ChatCard = list(title, rows) {
        item(it.title, "${episode(it.episode)} · ${if (withDay) dayTime(it.airingAt) else time(it.airingAt)}${shift(it.airingAt, it.previousAiringAt, it.source)}", it.cover, it.url)
    }

    fun next(e: AiringItem): ChatCard = list(if (german) "Nächste Folge" else "Next episode", listOf(e)) { upcoming(it) }

    fun behind(shows: List<WatchingItem>): ChatCard = list(if (german) "Im Rückstand" else "Behind", shows) {
        item(it.title, if (german) "Als Nächstes Folge ${it.progress + 1} · ${it.behindBy} im Rückstand" else "Episode ${it.progress + 1} next · ${it.behindBy} behind", it.cover, it.url)
    }

    /** Shows whose next episode moved; the old time is on the card too. */
    fun moved(shows: List<WatchingItem>): ChatCard = list(if (german) "Verschoben" else "Moved", shows) {
        item(it.title, upcoming(it).subtitle + shift(it.nextAiringAt!!, it.previousAiringAt, it.source), it.cover, it.url)
    }

    /** When the next episode of one show airs. */
    fun release(item: ChatCard.MediaList.Item): ChatCard = list(if (german) "Erscheinung" else "Release", listOf(item)) { it }

    fun upcoming(e: AiringItem) = item(e.title, "${episode(e.episode)} · ${dayTime(e.airingAt)}", e.cover, e.url)
    /** Only for a show with a known time of its next episode. */
    fun upcoming(show: WatchingItem) = item(show.title, "${episode(show.nextEpisode ?: (show.progress + 1))} · ${dayTime(show.nextAiringAt!!)}", show.cover, show.url)

    fun episode(n: Int) = if (german) "Folge $n" else "Episode $n"

    fun time(epochSecond: Long): String = ClockFormat.formatter(context, locale).format(Instant.ofEpochSecond(epochSecond).atZone(clock.zone))

    fun dayTime(epochSecond: Long): String {
        val at = Instant.ofEpochSecond(epochSecond).atZone(clock.zone)
        val today = LocalDate.now(clock)
        val day = when (at.toLocalDate()) {
            today -> if (german) "heute" else "today"
            today.plusDays(1) -> if (german) "morgen" else "tomorrow"
            else -> at.format(DateTimeFormatter.ofPattern("EEEE d. MMM", locale))
        }
        return "$day ${time(epochSecond)}"
    }

    /** The days a card is about, as its title. */
    fun span(first: LocalDate, last: LocalDate): String {
        val format = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
        return if (first == last) first.format(format) else first.format(format) + " – " + last.format(format)
    }

    /** " · verschoben (vorher Mi 18:00)" when the time moved; the source is named when an extension supplied it. */
    private fun shift(at: Long, previous: Long?, source: String?): String {
        val moved = if (previous != null && previous != at) (if (german) " · verschoben (vorher ${dayTime(previous)})" else " · moved (was ${dayTime(previous)})") else ""
        val extension = if (source?.startsWith("extension:") == true) (if (german) " · Zeit der Erweiterung" else " · extension time") else ""
        return moved + extension
    }

    private fun item(title: String, subtitle: String, cover: String?, url: String?) = ChatCard.MediaList.Item(title, subtitle, cover, url)

    private fun <T> list(title: String, rows: List<T>, row: (T) -> ChatCard.MediaList.Item) =
        ChatCard.MediaList(title, rows.take(TrackerService.MAX_ITEMS).map(row), (rows.size - TrackerService.MAX_ITEMS).coerceAtLeast(0))
}
