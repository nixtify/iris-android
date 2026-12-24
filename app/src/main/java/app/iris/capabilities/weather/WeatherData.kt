package app.iris.capabilities.weather

import app.iris.assistant.ChatCard
import app.iris.capabilities.known
import java.time.LocalDate
import org.json.JSONObject

/** One day's weather, or that of this moment, as the contract writes it. */
internal fun ChatCard.Weather.data(day: LocalDate): JSONObject {
    val range = range?.split(" / ")
    return JSONObject().put("place", city).put("date", day.toString()).put("condition", condition)
        .put("temperature", temperature).known("low", range?.getOrNull(0)).known("high", range?.getOrNull(1)).known("rain_chance", rainChance)
}
