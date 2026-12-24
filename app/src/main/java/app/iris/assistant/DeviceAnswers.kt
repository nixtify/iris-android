package app.iris.assistant

import android.content.Context
import app.iris.capabilities.Capabilities
import app.iris.capabilities.HostArgs
import app.iris.capabilities.HostResult
import app.iris.capabilities.app.InstalledApp
import app.iris.capabilities.app.InstalledApps
import app.iris.capabilities.app.chooser
import app.iris.capabilities.battery.BatteryShow
import app.iris.log.IrisLog
import app.iris.skills.localized
import com.anisync.android.R
import java.util.Locale
import kotlin.time.Duration
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import org.json.JSONObject
import org.stypox.dicio.iris.actions.SpokenCalculator
import org.stypox.dicio.iris.agent.PersonaDefaults
import org.stypox.dicio.iris.agent.Situation

/**
 * The phone's own answers where a capability does the work: the same one the model calls, and here the sentence is made from its data.
 * Each says only what Android reported.
 */
internal class DeviceAnswers(
    private val context: Context,
    private val conv: Conversation,
    private val log: TurnLog,
    /** Short lines said out loud before the final answer exists. */
    private val announce: MutableSharedFlow<String>,
) {
    private val capabilities by lazy { Capabilities.of(context) }
    private val apps = InstalledApps(context)

    /** The capability finishes what it began although the user ended the line; the answer to that line ends here. */
    private suspend fun run(action: String, locale: Locale, vararg args: Pair<String, Any>): HostResult =
        capabilities.run(action, HostArgs(JSONObject(mapOf(*args)), locale)).also { currentCoroutineContext().ensureActive() }

    private fun Locale.text(id: Int, vararg args: Any): String = context.localized(this).getString(id, *args)

    suspend fun flashlight(on: Boolean, lang: String, locale: Locale): Reply {
        val result = run("flashlight.set", locale, "on" to on)
        if (result is HostResult.Failed)
            return Reply(locale.text(if (result.code == HostResult.Code.UNAVAILABLE) R.string.device_flashlight_none else R.string.device_flashlight_refused), ok = false)
        val said = PersonaDefaults.pack(lang).render(if (on) Situation.FLASHLIGHT_ON else Situation.FLASHLIGHT_OFF, emptyMap()).orEmpty()
        return Reply(said, card = (result.cards.single() as ChatCard.Status).copy(title = said), spoken = said, quiet = true)
    }

    /** [howLong]: the user asked how long it lasts, not only how full it is. */
    suspend fun battery(howLong: Boolean, locale: Locale): Reply {
        log.skill = "battery"
        val result = run("battery.show", locale) as? HostResult.Ok ?: return Reply(locale.text(R.string.device_battery_unknown))
        val charging = result.data.getBoolean("charging")
        val level = locale.text(if (charging) R.string.device_battery_charging else R.string.device_battery, result.data.getInt("percent"))
        if (!howLong) return Reply(level, card = result.cards.single(), spoken = level, quiet = true)
        val left = result.data.optString(if (charging) BatteryShow.UNTIL_FULL else BatteryShow.UNTIL_EMPTY).takeIf { it.isNotEmpty() }?.let { Duration.parse(it) }
        val said = level + " " + (left?.toComponents { hours, minutes, _, _ -> locale.text(if (charging) R.string.device_battery_full_in else R.string.device_battery_left, hours, minutes) }
            ?: locale.text(R.string.device_battery_left_unknown))
        return Reply(said, card = result.cards.single(), spoken = said)
    }

    suspend fun calculation(text: String, locale: Locale): Reply {
        log.skill = "calculate"
        val result = run("calculator.compute", locale, "expression" to text) as? HostResult.Ok ?: return Reply(locale.text(R.string.device_calculation_failed))
        // the contract with the model has no word for a rounded result; the calculator itself does
        val rounded = SpokenCalculator.calculate(text, locale)?.rounded == true
        val said = locale.text(if (rounded) R.string.device_calculation_rounded else R.string.device_calculation, result.data.getString("expression"), result.data.getString("result"))
        return Reply(said, card = result.cards.single(), spoken = said, quiet = true)
    }

    /** Looks the app up first: which one it is must be asked, or said, before another app takes the screen. */
    suspend fun openApp(name: String, locale: Locale): Reply {
        val found = apps.find(name)
        if (found.isEmpty()) return Reply(locale.text(R.string.device_app_unknown, name), ok = false)
        if (found.size > 1) {
            conv.pending = Pending.AppChoose(name, found)
            val list = found.mapIndexed { i, app -> "${i + 1}. ${app.label}" }.joinToString(", ")
            return Reply(locale.text(R.string.device_app_which, list), ok = false, card = found.chooser())
        }
        return openApp(found.single(), locale)
    }

    suspend fun openApp(app: InstalledApp, locale: Locale): Reply {
        val said = context.localized(locale).resources.getStringArray(R.array.device_app_opening).random().format(app.label)
        // Said first: the other app takes the screen (and the voice) the moment it opens.
        announce.tryEmit(said)
        delay(1500)
        // The apps may have changed since the user chose, and with them the name that means this one. If it is gone, no other one opens.
        val ok = apps.again(app)?.let { run("app.open", locale, "app" to it.choice) } is HostResult.Ok
        IrisLog.d("Assistant", "open app ok=$ok")
        val say = if (ok) said else locale.text(R.string.device_app_refused, app.label)
        return Reply(say, ok = ok, card = ChatCard.OpenedApp(app.label, app.packageName, null), quiet = true, spoken = if (ok) "" else say)
    }
}
