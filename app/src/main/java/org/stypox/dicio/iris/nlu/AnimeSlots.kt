package org.stypox.dicio.iris.nlu

import java.time.LocalDate

/** Details of anime sentences: which days, whether the user asked for everything, which episode, which list state, which show. */
object AnimeSlots {
    data class Range(val from: LocalDate, val toExclusive: LocalDate)

    // "alle" alone means everything in the calendar; "alle meine" / "all of my" still means the user's own list.
    private val everything = Regex("(?iu)\\b(?:alle|alles|all|everything|every|komplett\\w*|gesamte\\w*|ganze\\w*|vollständig\\w*|full)\\b(?!\\s+(?:meine|meinen|meiner|my|mine|von mir|of my))")
    fun wantsEverything(text: String): Boolean = everything.containsMatchIn(text) && !Regex("(?iu)\\b(?:meine liste|my list|am schauen|watching)\\b").containsMatchIn(text)

    fun range(text: String, today: LocalDate = LocalDate.now()): Range {
        val slot = DateExtractor.extract(Normalizer.normalize(text), today).slot ?: return Range(today, today.plusDays(1))
        val span = if (slot.period == Period.WEEK) 7 else slot.days.coerceIn(1, 31)
        return Range(slot.date, slot.date.plusDays(span.toLong()))
    }

    fun episode(text: String): Int? {
        val n = Normalizer.normalize(text)
        // "noch eine Folge" is one more, not episode 1 (number words become digits in the normalised text).
        if (isOneMore(text) && !Regex("(?iu)(?:folge|episode|ep)\\s*\\d").containsMatchIn(n)) return null
        return episodeNumber(n)
    }

    private fun episodeNumber(n: String): Int? = Regex("(?iu)(?:folge|episode|ep\\.?|e)\\s*(\\d{1,4})\\b|\\b(\\d{1,4})\\.?\\s*(?:folge|episode)\\b").find(n)
        ?.let { m -> (m.groupValues[1].ifEmpty { m.groupValues[2] }).toIntOrNull() }

    /** "noch eine Folge", "the next episode": one more than before. */
    fun isOneMore(text: String): Boolean = Regex("(?iu)\\b(?:noch eine|eine weitere|nächste|naechste|nächsten|next|one more|another)\\b.*\\b(?:folge|episode)\\b|\\b(?:folge|episode)\\b.*\\b(?:weiter|more)\\b").containsMatchIn(text)

    private val noise = Regex("(?iu)\\b(?:ich|habe|hab|have|i|just|gerade|jetzt|now|die|der|das|den|dem|the|a|eine?n?|noch|weitere?|nächste[ns]?|next|more|another|folge|episode|ep|geschaut|gesehen|watched|seen|finished|schaue|schau|watching|setze|setz|stelle|stell|markiere|mark|set|put|move|auf|to|as|als|von|of|bei|at|anime|serie|show|bitte|please|status|fortschritt|progress|pausiert|pausieren|pause|geplant|abgeschlossen|fertig|abgebrochen|dropped|completed|paused|planning|hold|on|nicht|mehr|durch|beendet|aufgegeben|aufgeben|kiyori|tracker|liste|list|meine?r?|my|mich|me|bis|until|up)\\b|\\d+\\.?")
    /** What is left of the sentence once the function words are gone: most likely the show's name (matched fuzzily by the caller). */
    fun titleGuess(text: String): String? = NetCommands.clean(text).replace(noise, " ").replace(Regex("\\s+"), " ").trim().takeIf { it.length >= 2 }
}
