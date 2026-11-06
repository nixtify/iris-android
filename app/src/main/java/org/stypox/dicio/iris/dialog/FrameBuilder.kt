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
    /** Which string slot a function mainly needs. */
    fun primarySlot(label: String): String? = when (label) {
        "call" -> "person"; "navigation" -> "dest"; "open_app" -> "app"; "search_web" -> "query"; "lyrics" -> "song"
        "memory_remember" -> "fact"; "tasks_create" -> "title"; "anime_title" -> "title"; "translate" -> "text"
        else -> null
    }

    fun build(label: String, text: String, today: LocalDate = LocalDate.now()): Frame {
        SlotReader.routed(label, text, today)?.let { return Frame(label, routed = it) }
        SlotReader.untisView(label)?.let { return Frame(label, untis = UntisCommands.forView(it, text, today)) }
        if (label.startsWith("anime_")) return buildAnime(label, text, today)
        val value = when (label) {
            "call" -> SlotReader.callTarget(text)
            "navigation" -> SlotReader.destination(text)
            "open_app" -> SlotReader.appName(text)
            "search_web" -> SlotReader.searchQuery(text)
            "memory_remember" -> SlotReader.fact(text)
            "tasks_create" -> SlotReader.taskTitle(text)
            "anime_title" -> NetCommands.clean(text).takeIf { it.length >= 2 }
            "lyrics", "translate" -> NetCommands.clean(text)
            else -> null
        }
        val slot = primarySlot(label)
        return Frame(label, slots = if (slot != null && value != null) mapOf(slot to value) else emptyMap())
    }

    /** Anime: days (also past), own list vs everything, episode, list state, show name. Slots stay plain strings. */
    private fun buildAnime(label: String, text: String, today: LocalDate): Frame {
        val slots = HashMap<String, String>()
        when (label) {
            "anime_airing" -> {
                val r = org.stypox.dicio.iris.nlu.AnimeSlots.range(text, today)
                slots["from"] = r.from.toString(); slots["to"] = r.toExclusive.toString()
                if (org.stypox.dicio.iris.nlu.AnimeSlots.wantsEverything(text)) slots["scope"] = "all"
            }
            "anime_progress" -> {
                org.stypox.dicio.iris.nlu.AnimeSlots.episode(text)?.let { slots["episode"] = it.toString() }
                if (org.stypox.dicio.iris.nlu.AnimeSlots.isOneMore(text)) slots["delta"] = "1"
                org.stypox.dicio.iris.nlu.AnimeSlots.titleGuess(text)?.let { slots["title"] = it }
            }
            "anime_status" -> {
                app.iris.skills.TrackerContract.parseStatus(text)?.let { slots["status"] = it }
                org.stypox.dicio.iris.nlu.AnimeSlots.titleGuess(text)?.let { slots["title"] = it }
            }
            "anime_title" -> NetCommands.clean(text).takeIf { it.length >= 2 }?.let { slots["title"] = it }
        }
        return Frame(label, slots = slots)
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

    fun apply(last: Frame, fragment: String, today: LocalDate = LocalDate.now()): Frame? {
        val core = core(fragment).ifBlank { return null }
        val n = Normalizer.normalize(core)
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
        if (core.split(' ').size > 4 || !(isCorrection(fragment) || startsWithConjunction(fragment))) return null
        return last.copy(slots = last.slots + (slot to core))
    }
}
