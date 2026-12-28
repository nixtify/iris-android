package app.iris.history

import java.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow

/** Topics over the talks of an [InventedHistory], which behave as the core's store does. Everything in them is invented. */
class InventedTopics(val history: InventedHistory = InventedHistory()) : Topics {
    override var keeps = true
    override val changes = MutableSharedFlow<Unit>(extraBufferCapacity = 8)
    override val goesOn = MutableStateFlow<GoesOn?>(null)
    /** The next calls fail. */
    var fails = 0
    /** Calls wait for it. */
    var gate: CompletableDeferred<Unit>? = null
    /** What was changed, in this order. */
    val done = mutableListOf<String>()

    private val topics = linkedMapOf<String, Topic>()
    private var ids = 0

    /** A topic with [talks] of the history in it. */
    fun topic(id: String, title: String?, vararg talks: String, pinned: Boolean = false, at: Instant = InventedHistory.yesterday(9, 0)) {
        topics[id] = Topic(id, title, at, pinned)
        talks.forEach { history.file(it, id, title) }
    }

    private suspend fun call(what: String? = null) {
        gate?.await()
        if (fails > 0) { fails--; error("not possible") }
        if (what != null) done += what
    }
    private fun last(talk: PastTalk) = history.said(talk.id).lastOrNull()?.at ?: talk.startedAt

    override suspend fun all(): List<Topic> {
        call()
        return topics.values.map { t -> t.copy(lastAt = history.talks.filter { it.topic == t.id }.maxOfOrNull(::last) ?: t.lastAt) }.sortedWith(compareBy<Topic> { !it.pinned }.thenByDescending { it.lastAt })
    }
    override suspend fun loose(): List<LooseTalk> {
        call()
        return history.talks.filter { it.topic == null }.map { LooseTalk(it.id, history.said(it.id).first().text, last(it)) }.sortedByDescending { it.lastAt }
    }
    override suspend fun talks(topic: String): List<PastTalk> { call(); return history.talks.filter { it.topic == topic } }

    override fun read(what: Reading): ChatHistory = history.only { when (what) { is Reading.OfTopic -> it.topic == what.id; is Reading.OfTalk -> it.id == what.id } }

    override suspend fun rename(topic: String, title: String) {
        call("rename $topic $title")
        topics[topic] = topics.getValue(topic).copy(title = title)
        history.talks.filter { it.topic == topic }.forEach { history.file(it.id, topic, title) }
        goesOn.value = goesOn.value?.let { if (it.topic == topic) it.copy(title = title) else it }
    }
    override suspend fun pin(topic: String, pinned: Boolean) { call("pin $topic $pinned"); topics[topic] = topics.getValue(topic).copy(pinned = pinned) }
    override suspend fun file(talk: String, topic: String) { call("file $talk $topic"); history.file(talk, topic, topics.getValue(topic).title) }
    override suspend fun fileInNew(talk: String, title: String) { call("file $talk in new $title"); topic("new${++ids}", title, talk) }
    override suspend fun delete(topic: String) { call("delete $topic"); topics.remove(topic); history.forget { it.topic == topic }; if (goesOn.value?.topic == topic) goesOn.value = null }
    override suspend fun deleteTalk(talk: String) { call("delete talk $talk"); history.forget { it.id == talk } }
    override suspend fun goOn(topic: String) { call("go on $topic"); goesOn.value = GoesOn("time${++ids}", topic, topics.getValue(topic).title, byUser = true) }
    override suspend fun takeBack() { call("take back"); goesOn.value = null }

    companion object {
        /** Four topics, one of them pinned, and two talks without one. */
        fun some() = InventedTopics(InventedHistory().apply {
            talk("exam1", null, days(16), "Was kommt in der Matheklausur dran?", "Laut deiner Notiz: Ableitungen und Kurvendiskussion.")
            talk("trip", null, days(9), "Was brauche ich für den Ausflug?", "Regenjacke, Brotdose und das Ticket.")
            talk("exam2", null, days(3), "Frag mich noch mal die Ableitungen ab", "Gern. Was ist die Ableitung von x³?", "3x²", "Richtig.")
            talk("shop", null, days(2), "Setz Milch auf die Liste.", "Milch steht drauf.")
            talk("loose1", null, days(1), "Wie spät ist es in Tokio?", "In Tokio ist es 1:20 Uhr.")
            talk("exam3", null, yesterday(18, 20), "Wann ist die Klausur noch mal?", "Am Donnerstag in der dritten Stunde.", "Und welcher Raum?", "Raum B12.")
            talk("loose2", null, yesterday(20, 5), "Erzähl mir einen Witz", "Treffen sich zwei Magnete. Sagt der eine: Was soll ich heute bloß anziehen?")
        }).apply {
            topic("math", "Matheklausur", "exam1", "exam2", "exam3")
            topic("trip", "Ausflug zum Müggelsee", "trip")
            topic("shop", "Einkauf", "shop", pinned = true)
            topic("read", "Bücher, die ich in den Ferien lesen möchte", at = days(20))
        }

        private fun yesterday(hour: Int, minute: Int) = InventedHistory.yesterday(hour, minute)
        private fun days(ago: Long): Instant = InventedHistory.yesterday(15, 10).minusSeconds((ago - 1) * 86_400)
    }
}
