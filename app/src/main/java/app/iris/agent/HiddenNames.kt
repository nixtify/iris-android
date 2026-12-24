package app.iris.agent

import android.content.Context
import app.iris.skills.ContactsService
import app.iris.skills.WeatherService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.stypox.dicio.iris.provider.IrisCloudPreferences
import org.stypox.dicio.iris.weather.WeatherStore

/**
 * What the model reads only as `[Kontakt 1]` or `[Ort 1]` when the user turned that on: the names in the phone's contacts and the places
 * of the weather. The core puts the placeholders in and takes them out again, so everything in the app stays in clear text. With the
 * names it also hides phone numbers, mail addresses and account numbers.
 */
object HiddenNames {
    /** `privacy` of the core's `agent_turn`; null while the setting is off, and then nothing is hidden. */
    suspend fun forCore(context: Context): JSONObject? {
        if (!IrisCloudPreferences.hideNames(context)) return null
        return withContext(Dispatchers.IO) {
            val places = WeatherStore.places(context).map { it.name } + WeatherService(context).defaultCity()
            JSONObject().put("contacts", JSONArray(ContactsService(context).names())).put("places", JSONArray(places.filter { it.isNotBlank() }.distinct()))
        }
    }
}
