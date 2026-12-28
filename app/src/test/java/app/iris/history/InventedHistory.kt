package app.iris.history

import app.iris.assistant.ChatCard
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CompletableDeferred

/** A history that answers as the core's does: by place, the last ones first asked for. Everything in it is invented. */
class InventedHistory : ChatHistory {
    override var keeps = true
    private val kept = mutableListOf<Pair<PastTalk, List<PastMessage>>>()
    val talks: List<PastTalk> get() = kept.map { it.first }
    var places = 0L
        private set
    /** The next reads fail. */
    var fails = 0
    /** Reads wait for it. */
    var gate: CompletableDeferred<Unit>? = null
    /** What a page has is settled, but it arrives only after this. */
    var late: CompletableDeferred<Unit>? = null
    /** What was asked for, in this order. */
    val reads = mutableListOf<String>()

    /** What the user and Iris say in turn. */
    fun talk(id: String, title: String?, at: Instant, vararg says: String, card: ChatCard? = null): PastTalk {
        val talk = PastTalk(id, at, title)
        kept += talk to says.mapIndexed { i, text -> PastMessage(++places, byUser = i % 2 == 0, text, at.plusSeconds(20L * i), card.takeIf { i == says.lastIndex }) }
        return talk
    }

    fun long(id: String, count: Int, at: Instant = yesterday(18, 20)) = talk(id, "Lange Runde", at, *Array(count) { "Nachricht ${it + 1} von $count" })

    fun next() = ++places

    fun said(talk: String): List<PastMessage> = kept.first { it.first.id == talk }.second
    fun file(talk: String, topic: String, title: String?) { kept.replaceAll { (it, said) -> (if (it.id == talk) it.copy(topic = topic, title = title) else it) to said } }
    fun forget(which: (PastTalk) -> Boolean) { kept.removeAll { which(it.first) } }

    /** The same history with only the talks that fit [which]. */
    fun only(which: (PastTalk) -> Boolean): ChatHistory = object : ChatHistory by this {
        override suspend fun talkBefore(place: Long?) = talkBefore(place, which)
    }

    private suspend fun read(what: String) {
        reads += what
        gate?.await()
        if (fails > 0) { fails--; error("not readable") }
    }

    override suspend fun talkBefore(place: Long?): PastTalk? = talkBefore(place) { true }

    private suspend fun talkBefore(place: Long?, which: (PastTalk) -> Boolean): PastTalk? {
        read("talk before $place")
        return kept.lastOrNull { (talk, said) -> which(talk) && said.any { it.place < (place ?: Long.MAX_VALUE) } }?.first
    }

    override suspend fun page(id: String, place: Long?, count: Int): PastPage {
        read("$id before $place")
        val all = kept.firstOrNull { it.first.id == id }?.second.orEmpty().filter { it.place < (place ?: Long.MAX_VALUE) }
        late?.await()
        return PastPage(all.takeLast(count), all.size > count)
    }

    override suspend fun talk(id: String): PastTalk? { read("talk $id"); return talks.firstOrNull { it.id == id } }

    companion object {
        fun yesterday(hour: Int, minute: Int): Instant = LocalDate.now().minusDays(1).atTime(hour, minute).atZone(ZoneId.systemDefault()).toInstant()

        fun ofThree() = InventedHistory().apply {
            talk("a", "Einkauf", yesterday(9, 5), "Setz Milch auf die Liste.", "Milch steht drauf.")
            talk("b", null, yesterday(12, 40), "Wie wird das Wetter\nam Wochenende?", "Samstag trocken, Sonntag Regen.")
            talk("c", "Schule", yesterday(18, 20), "Was habe ich morgen in der ersten Stunde?", "Biologie in Raum B12, um 7:45 Uhr.", "Und danach?", "Mathematik fällt aus, du hast bis 10:45 Uhr frei.")
        }
    }
}
