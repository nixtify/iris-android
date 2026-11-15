package app.iris.assistant

import org.stypox.dicio.iris.nlu.Prediction
import java.time.LocalDate

/** Short, parameter-free interpretations of the current Brain ranking, never generic command presets. */
object Clarifier {
    data class Offer(
        val display: String,
        val label: String,
        /** Keep only values the user actually supplied. */
        val text: String,
        val heads: Map<String, String> = emptyMap(),
        val day: LocalDate = LocalDate.now(),
        val token: String = java.util.UUID.randomUUID().toString(),
    )
    const val MAX = 3
    const val MIN_SHARE = .12f

    /** A tail of unrelated low scores must not become a random recommendation. Which readings to offer is the core's (`iris_nlu::clarify`). */
    fun offers(top: List<Prediction>, text: String, de: Boolean, heads: Map<String, String> = emptyMap(), today: LocalDate = LocalDate.now()): List<Offer> {
        val a = org.json.JSONArray(uniffi.iris_ffi.nluOffers(org.stypox.dicio.iris.nlu.NluCore.predictions(top), text, de, org.json.JSONObject(heads).toString(), today.toString()))
        return List(a.length()) { i ->
            val o = a.getJSONObject(i)
            val h = o.getJSONObject("heads")
            Offer(o.getString("display"), o.getString("label"), o.getString("text"), h.keys().asSequence().associateWith { h.getString(it) }, LocalDate.parse(o.getString("day")))
        }
    }

    /** Offer a choice before execution when the two strongest functions are genuinely close. */
    fun ambiguous(top: List<Prediction>): Boolean = uniffi.iris_ffi.nluAmbiguous(org.stypox.dicio.iris.nlu.NluCore.predictions(top))

    /** A chosen intent keeps explicit parameters, never a parser's full-utterance fallback as a contact/app/fact. */
    fun frame(offer: Offer): org.stypox.dicio.iris.dialog.Frame {
        val frame = org.stypox.dicio.iris.dialog.FrameBuilder.build(offer.label, offer.text, offer.day, offer.heads)
        val slot = org.stypox.dicio.iris.dialog.FrameBuilder.primarySlot(offer.label)
        val clean = org.stypox.dicio.iris.nlu.NetCommands.clean(offer.text)
        return if (offer.label in setOf("call", "navigation", "open_app", "memory_remember", "tasks_create") && slot != null && frame.slots[slot] == clean)
            frame.copy(slots = frame.slots - slot) else frame
    }

    /** A short name of a function as a heading: "Raum", "Timer stellen". Null: nothing to offer for it. */
    fun title(label: String, de: Boolean): String? = uniffi.iris_ffi.nluOfferTitle(label, de)
}
