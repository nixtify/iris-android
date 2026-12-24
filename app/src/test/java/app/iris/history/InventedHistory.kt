package app.iris.history

import app.iris.assistant.ChatCard
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CompletableDeferred

/** A history that answers as the core's does: by place, the last ones first asked for. Everything in it is invented. */
class InventedHistory : ChatHistory {
    override var keeps = true
    private val talks = mutableListOf<Pair<PastTalk, List<PastMessage>>>()
    var places = 0L
        private set
    val lastTalk: PastTalk get() = talks.last().first
    /** The next reads fail. */
    var fails = 0
    /** Reads wait for it. */
    var gate: CompletableDeferred<Unit>? = null
    /** What was asked for, in this order. */
    val reads = mutableListOf<String>()

    /** What the user and Iris say in turn. */
    fun talk(id: String, title: String?, at: Instant, vararg says: String, card: ChatCard? = null): PastTalk {
        val talk = PastTalk(id, at, title)
        talks += talk to says.mapIndexed { i, text -> PastMessage(++places, byUser = i % 2 == 0, text, at.plusSeconds(20L * i), card.takeIf { i == says.lastIndex }) }
        return talk
    }

    fun long(id: String, count: Int, at: Instant = yesterday(18, 20)) = talk(id, "Lange Runde", at, *Array(count) { "Nachricht ${it + 1} von $count" })

    fun next() = ++places

    fun forget(id: String) { talks.removeAll { it.first.id == id } }

    private suspend fun read(what: String) {
        reads += what
        gate?.await()
        if (fails > 0) { fails--; error("not readable") }
    }

    override suspend fun talkBefore(place: Long?): PastTalk? {
        read("talk before $place")
        return talks.lastOrNull { (_, said) -> said.any { it.place < (place ?: Long.MAX_VALUE) } }?.first
    }

    override suspend fun page(id: String, place: Long?, count: Int): PastPage {
        read("$id before $place")
        val all = talks.firstOrNull { it.first.id == id }?.second.orEmpty().filter { it.place < (place ?: Long.MAX_VALUE) }
        return PastPage(all.takeLast(count), all.size > count)
    }

    companion object {
        fun yesterday(hour: Int, minute: Int): Instant = LocalDate.now().minusDays(1).atTime(hour, minute).atZone(ZoneId.systemDefault()).toInstant()

        fun ofThree() = InventedHistory().apply {
            talk("a", "Einkauf", yesterday(9, 5), "Setz Milch auf die Liste.", "Milch steht drauf.")
            talk("b", null, yesterday(12, 40), "Wie wird das Wetter\nam Wochenende?", "Samstag trocken, Sonntag Regen.")
            talk("c", "Schule", yesterday(18, 20), "Was habe ich morgen in der ersten Stunde?", "Biologie in Raum B12, um 7:45 Uhr.", "Und danach?", "Mathematik fällt aus, du hast bis 10:45 Uhr frei.")
        }
    }
}
