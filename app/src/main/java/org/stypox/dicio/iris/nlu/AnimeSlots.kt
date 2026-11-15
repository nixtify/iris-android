package org.stypox.dicio.iris.nlu

import org.json.JSONObject
import java.time.LocalDate

/** Details of anime sentences: which days, whether the user asked for everything, which episode, the show (the core's `iris_nlu::anime`). */
object AnimeSlots {
    data class Range(val from: LocalDate, val toExclusive: LocalDate)

    /** "alle" alone means everything in the calendar; "alle meine" / "all of my" still means the user's own list. */
    fun wantsEverything(text: String): Boolean = uniffi.iris_ffi.nluAnimeEverything(text)

    fun range(text: String, today: LocalDate = LocalDate.now()): Range =
        JSONObject(uniffi.iris_ffi.nluAnimeRange(text, today.toString())).let { Range(LocalDate.parse(it.getString("from")), LocalDate.parse(it.getString("to"))) }

    fun episode(text: String): Int? = uniffi.iris_ffi.nluAnimeEpisode(text)?.toInt()

    /** "noch eine Folge", "the next episode": one more than before. */
    fun isOneMore(text: String): Boolean = uniffi.iris_ffi.nluAnimeOneMore(text)

    /** What is left once the function words are gone: most likely the show's name (matched fuzzily by the caller). */
    fun titleGuess(text: String): String? = uniffi.iris_ffi.nluAnimeTitle(text)
}
