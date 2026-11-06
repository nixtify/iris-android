package org.stypox.dicio.iris.dialog

import java.time.LocalDate
import org.stypox.dicio.iris.nlu.DateExtractor
import org.stypox.dicio.iris.nlu.DurationExtractor
import org.stypox.dicio.iris.nlu.NetCommands
import org.stypox.dicio.iris.nlu.Normalizer
import org.stypox.dicio.iris.nlu.PlaceExtractor
import org.stypox.dicio.iris.nlu.SlotReader
import org.stypox.dicio.iris.nlu.TimeExtractor
import org.stypox.dicio.iris.untis.UntisCommands

/** Turns "the network chose [label]" plus the sentence into a [Frame] with typed details, and fills gaps from the conversation. */
object FrameBuilder {
    /** "Can you open?" names no app: Iris asks which one instead of looking for an app called "open". */
    private val GENERIC_APP_WORDS = setOf("open", "launch", "start", "run", "app", "an app", "the app", "öffne", "öffnen", "starte", "starten", "eine app", "die app", "can you open", "can you open?", "kannst du öffnen")

    /** Which string slot a function mainly needs. */
    fun primarySlot(label: String): String? = when (label) {
        "call" -> "person"; "navigation" -> "dest"; "open_app" -> "app"; "search_web" -> "query"; "lyrics" -> "song"
        "memory_remember" -> "fact"; "tasks_create" -> "title"; "anime_title" -> "title"; "translate" -> "text"
        else -> null
    }

    /**
     * @param heads the network's decisions for this sentence (nav, attr, tt, scope, status, ep, src_*, fut ...). Where a head exists it decides; the typed parsers
     * (dates, times, durations, places, names) only read the VALUES. Without heads (a follow-up inside an open question) the parsers read what they find.
     */
    fun build(label: String, text: String, today: LocalDate = LocalDate.now(), heads: Map<String, String> = emptyMap()): Frame {
        val h = heads.filterValues { it != "none" }
        SlotReader.routed(label, text, today)?.let { r ->
            val explicit = buildSet {
                val d = DateExtractor.extract(Normalizer.normalize(text), today)
                if (h["src_date"] == "utt" || (heads.isEmpty() && d.slot != null)) add("date")
                if (h["src_time"] == "utt" || (heads.isEmpty() && TimeExtractor.extract(d.rest).time != null)) add("time")
                if (h["src_place"] == "utt" || (heads.isEmpty() && r.place != null)) add("place")
                if (r.duration != null) add("duration")
            }
            return Frame(label, routed = r, heads = h, explicit = explicit, slots = mapOf("text" to text))
        }
        SlotReader.untisView(label)?.let { view ->
            var req = UntisCommands.forView(view, text, today)
            if (h["fut"] == "next" && view == org.stypox.dicio.iris.untis.UntisView.EXAMS) req = req.copy(single = true)
            val explicit = buildSet { if (req.explicit) add("date"); if (h["src_subject"] == "utt") add("subject") }
            return Frame(label, untis = req, heads = h, explicit = explicit, slots = mapOf("text" to text))
        }
        if (label.startsWith("anime_")) return buildAnime(label, text, today, h)
        val value = when (label) {
            "call" -> SlotReader.callTarget(text)
            "navigation" -> SlotReader.destination(text)
            "open_app" -> SlotReader.appName(text).takeUnless { it.trim().lowercase() in GENERIC_APP_WORDS }
            "search_web" -> SlotReader.searchQuery(text)
            "memory_remember" -> SlotReader.fact(text)
            "tasks_create" -> SlotReader.taskTitle(text)
            "lyrics", "translate" -> NetCommands.clean(text)
            else -> null
        }
        val slot = primarySlot(label)
        val explicit = if (slot != null && value != null && h["src_person"] != "ctx") setOf(when (slot) { "person" -> "person"; "dest" -> "place"; "song" -> "song"; else -> slot }) else emptySet()
        return Frame(label, slots = if (slot != null && value != null) mapOf(slot to value) else emptyMap(), heads = h, explicit = explicit)
    }

    /** Anime: days (also past), own list vs everything, episode, list state, show name. The network decides scope / status / episode kind; the parsers read the numbers and the title. */
    private fun buildAnime(label: String, text: String, today: LocalDate, h: Map<String, String>): Frame {
        val slots = HashMap<String, String>()
        when (label) {
            "anime_airing" -> {
                val r = org.stypox.dicio.iris.nlu.AnimeSlots.range(text, today)
                slots["from"] = r.from.toString(); slots["to"] = r.toExclusive.toString()
                if (h["scope"] == "all") slots["scope"] = "all"
                if (h["fut"] == "upcoming") slots["fut"] = "upcoming"
            }
            "anime_progress" -> {
                org.stypox.dicio.iris.nlu.AnimeSlots.episode(text)?.let { slots["episode"] = it.toString() }
                if (h["ep"] == "one_more") slots["delta"] = "1"
                org.stypox.dicio.iris.nlu.AnimeSlots.titleGuess(text)?.let { slots["title"] = it }
            }
            "anime_status" -> {
                h["status"]?.let { slots["status"] = it }
                org.stypox.dicio.iris.nlu.AnimeSlots.titleGuess(text)?.let { slots["title"] = it }
            }
            "anime_title" -> NetCommands.clean(text).takeIf { it.length >= 2 }?.let { slots["title"] = it }
        }
        return Frame(label, slots = slots, heads = h, explicit = if (label == "anime_airing") setOf("date") else emptySet())
    }

    private val pronoun = Regex("(?iu)^(?:ihn|sie|ihr|ihm|den|die|das|es|him|her|them|it|that one|der|dort|dorthin|there|hin|dahin)$")

    /** "ruf ihn an", "und der Text dazu", "navigier dorthin": a pronoun or a missing value is filled from what was just talked about. */
    fun fill(frame: Frame, state: DialogState): Frame {
        val slot = primarySlot(frame.label) ?: return frame
        val current = frame.slots[slot]
        if (current != null && !pronoun.matches(current.trim())) return frame
        val entity = when (frame.label) {
            "call" -> state.recent("contact")
            "lyrics" -> state.recent("song")
            "navigation" -> state.recent("place")
            else -> null
        } ?: return frame
        return frame.copy(slots = frame.slots + (slot to entity.title))
    }
}

/**
 * Short sentences that change the last request instead of making a new one: "and tomorrow?", "no, I meant Tuesday", "in Munich?".
 * They inherit the function and every detail they do not mention.
 */
object Ellipsis {
    private val correction = Regex("(?iu)^(?:nein|no|nee|ne|nö|ach|sorry|doch|actually|i meant|i mean|ich meinte|ich meine)\\b[,.\\s]*")
    private val conj = Regex("(?iu)^(?:und|and|aber|but|dann|then|also|what about|wie ist es mit|how about|und was ist mit|und wie ist)\\b[,.\\s]*")
    private val stop = setOf("und", "and", "aber", "but", "dann", "then", "also", "dort", "da", "there", "auch")

    fun isCorrection(text: String) = correction.containsMatchIn(text.trim())
    fun startsWithConjunction(text: String) = conj.containsMatchIn(text.trim())

    /** The fragment without a leading "no," / "and". */
    fun core(text: String): String = text.trim().replace(correction, "").replace(conj, "").trim().trimEnd('?', '.', '!', ' ')

    fun apply(last: Frame, fragment: String, today: LocalDate = LocalDate.now(), heads: Map<String, String> = emptyMap()): Frame? {
        val core = core(fragment).ifBlank { return null }
        val n = Normalizer.normalize(core)
        // Anime calendar: "and tomorrow?" keeps the scope (own list / everything) and asks for the other days.
        if (last.label == "anime_airing") {
            val d = DateExtractor.extract(n, today)
            if (d.slot == null || d.invalid) return null
            return FrameBuilder.build("anime_airing", core, today, last.heads + heads.filterKeys { it != "fut" || true })
        }
        last.routed?.let { r ->
            val d = DateExtractor.extract(n, today)
            val t = TimeExtractor.extract(d.rest)
            val dur = DurationExtractor.extract(d.rest)
            val withPlace = Regex("(?iu)\\b(?:in|im|bei|nach|für|fuer|at|for|near)\\s+\\p{L}").containsMatchIn(n)
            val place = if (r.kind == org.stypox.dicio.iris.nlu.IntentKind.WEATHER) PlaceExtractor.resolve(t.rest).place?.takeIf { p -> withPlace && p.lowercase() !in stop } else null
            if (d.slot == null && t.time == null && dur == null && place == null) return null
            val merged = r.copy(date = d.slot ?: r.date, time = t.time ?: r.time, duration = dur ?: r.duration, place = place ?: r.place, clarification = null)
            return last.copy(routed = merged)
        }
        last.untis?.let { u ->
            val d = DateExtractor.extract(n, today)
            if (d.slot == null || d.invalid) return null
            return last.copy(untis = UntisCommands.forView(u.view, core, today).copy(alternatives = u.alternatives))
        }
        val slot = FrameBuilder.primarySlot(last.label) ?: return null
        if (core.split(' ').size > 4) return null
        return last.copy(slots = last.slots + (slot to core))
    }
}
