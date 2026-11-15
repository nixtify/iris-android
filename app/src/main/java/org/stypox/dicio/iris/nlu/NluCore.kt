package org.stypox.dicio.iris.nlu

import org.json.JSONArray
import org.json.JSONObject
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime

/**
 * The language readers live in the Rust core (`iris-nlu`); this turns their JSON into the app's types.
 * The Kotlin objects of this package keep their names and signatures and call through here.
 */
internal object NluCore {
    fun slot(v: Any?): DateSlot? = (v as? JSONObject)?.let {
        DateSlot(LocalDate.parse(it.getString("date")), Period.valueOf(it.getString("period")), if (it.isNull("hours")) null else it.getInt("hours"), it.getInt("days"))
    }

    fun time(v: Any?): LocalTime? = (v as? String)?.let(LocalTime::parse)

    fun str(o: JSONObject, key: String): String? = if (o.isNull(key)) null else o.getString(key)

    fun routed(json: String?): RoutedIntent? = json?.let { JSONObject(it) }?.let { o ->
        RoutedIntent(
            kind = IntentKind.valueOf(o.getString("kind")),
            date = slot(o.opt("date")),
            place = str(o, "place"),
            time = time(o.opt("time")),
            duration = if (o.isNull("duration")) null else Duration.ofSeconds(o.getLong("duration")),
            clarification = str(o, "clarification")?.let(Clarification::valueOf),
            advice = o.getJSONArray("advice").let { a -> (0 until a.length()).map { WeatherAdvice.valueOf(a.getString(it)) }.toSet() },
            timerName = str(o, "timer_name"),
        )
    }

    /** Non-finite scores cannot travel as JSON; the core drops them anyway (offers and ambiguity read only finite ones). */
    fun predictions(top: List<Prediction>): String = JSONArray(top.filter { it.probability.isFinite() }.map { JSONObject().put("label", it.label).put("p", it.probability.toDouble()) }).toString()
}
