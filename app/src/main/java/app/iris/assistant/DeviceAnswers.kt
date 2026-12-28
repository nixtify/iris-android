package app.iris.assistant

import android.content.Context
import app.iris.capabilities.HostResult
import app.iris.capabilities.app.InstalledApp
import app.iris.capabilities.app.InstalledApps
import app.iris.capabilities.app.chooser
import app.iris.capabilities.battery.BatteryShow
import app.iris.capabilities.settings.id
import app.iris.capabilities.song.SongRecognize
import app.iris.log.IrisLog
import app.iris.skills.SystemService
import app.iris.skills.localized
import com.anisync.android.R
import java.util.Locale
import kotlin.time.Duration
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import org.stypox.dicio.iris.actions.SpokenCalculator
import org.stypox.dicio.iris.agent.PersonaDefaults
import org.stypox.dicio.iris.agent.Situation
import org.stypox.dicio.iris.device.SystemCommand
import org.stypox.dicio.iris.device.SystemPanel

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
    private val own = OwnActions(context)
    private val apps = InstalledApps(context)

    private fun Locale.text(id: Int, vararg args: Any): String = context.localized(this).getString(id, *args)

    suspend fun flashlight(on: Boolean, lang: String, locale: Locale): Reply {
        val result = own.run("flashlight.set", locale, "on" to on)
        // the code does not tell a phone without a flashlight from one where Android refused
        if (result is HostResult.Failed)
            return Reply(locale.text(if (SystemService(context).hasFlashlight()) R.string.device_flashlight_refused else R.string.device_flashlight_none), ok = false)
        val said = PersonaDefaults.pack(lang).render(if (on) Situation.FLASHLIGHT_ON else Situation.FLASHLIGHT_OFF, emptyMap()).orEmpty()
        return Reply(said, card = (result.cards.single() as ChatCard.Status).copy(title = said), spoken = said, quiet = true)
    }

    /** [howLong]: the user asked how long it lasts, not only how full it is. */
    suspend fun battery(howLong: Boolean, locale: Locale): Reply {
        log.skill = "battery"
        val result = own.run("battery.show", locale) as? HostResult.Ok ?: return Reply(locale.text(R.string.device_battery_unknown))
        val charging = result.data.getBoolean("charging")
        val level = locale.text(if (charging) R.string.device_battery_charging else R.string.device_battery, result.data.getInt("percent"))
        if (!howLong) return Reply(level, card = result.cards.single(), spoken = level, quiet = true)
        val left = result.data.optString(if (charging) BatteryShow.UNTIL_FULL else BatteryShow.UNTIL_EMPTY).takeIf { it.isNotEmpty() }?.let { Duration.parse(it) }
        val said = level + " " + (left?.toComponents { hours, minutes, _, _ -> locale.text(if (charging) R.string.device_battery_full_in else R.string.device_battery_left, hours, minutes) }
            ?: locale.text(R.string.device_battery_left_unknown))
        return Reply(said, card = result.cards.single(), spoken = said)
    }

    /** [query]: what to play, when the user named something. */
    suspend fun music(command: String, query: String?, locale: Locale): Reply {
        val result = own.run("music.control", locale, "action" to command, "query" to query)
        return when {
            result is HostResult.Failed -> Reply(locale.text(if (query == null) R.string.device_music_refused else R.string.device_music_no_app), ok = false)
            query == null -> Reply(locale.text(R.string.device_music_sent))
            else -> Reply(locale.text(R.string.device_music_asked, query))
        }
    }

    suspend fun navigation(place: String, locale: Locale): Reply =
        if (own.run("navigation.start", locale, "place" to place) is HostResult.Failed) Reply(locale.text(R.string.device_map_none), ok = false)
        else Reply(context.localized(locale).resources.getStringArray(R.array.device_map_opening).random().format(place))

    /** Says whether a setting is on where Android tells it, and otherwise opens its page: only the user can switch it there. */
    suspend fun setting(asked: SystemCommand, lang: String, locale: Locale): Reply {
        val name = locale.text(asked.panel.title); val pack = PersonaDefaults.pack(lang)
        val state = if (asked.query) own.run("settings.state", locale, "panel" to asked.panel.id) as? HostResult.Ok else null
        if (state != null) {
            val on = locale.text(if (state.data.getBoolean("on")) R.string.device_setting_on else R.string.device_setting_off)
            return Reply(pack.render(Situation.SYSTEM_STATE, mapOf("setting" to name, "state" to on)).orEmpty())
        }
        if (own.run("settings.open", locale, "panel" to asked.panel.id) is HostResult.Failed) return Reply(locale.text(R.string.device_setting_refused, name), ok = false)
        return Reply(pack.render(Situation.SYSTEM_PANEL, mapOf("setting" to name)).orEmpty())
    }

    private val SystemPanel.title: Int get() = when (this) {
        SystemPanel.WIFI -> R.string.device_setting_wifi
        SystemPanel.INTERNET -> R.string.device_setting_internet
        SystemPanel.MOBILE_DATA -> R.string.device_setting_mobile_data
        SystemPanel.AIRPLANE -> R.string.device_setting_airplane
        SystemPanel.BLUETOOTH -> R.string.device_setting_bluetooth
        SystemPanel.SOUND -> R.string.device_setting_sound
        SystemPanel.LOCATION -> R.string.device_setting_location
        SystemPanel.NFC -> R.string.device_setting_nfc
        SystemPanel.BATTERY_SAVER -> R.string.device_setting_battery_saver
        SystemPanel.DISPLAY -> R.string.device_setting_display
    }

    /** In the language of [locale], which the user may have named ("a joke in English"). */
    suspend fun joke(locale: Locale): Reply? = (own.run("joke.tell", locale) as? HostResult.Ok)?.let { Reply(it.data.getString("text")) }

    suspend fun calculation(text: String, locale: Locale): Reply {
        log.skill = "calculate"
        val result = own.run("calculator.compute", locale, "expression" to text) as? HostResult.Ok ?: return Reply(locale.text(R.string.device_calculation_failed))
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

    /** The apps may have changed since the user chose, and with them the name that means this one. If it is gone, no other one opens. */
    suspend fun openApp(app: InstalledApp, locale: Locale): Reply =
        leaveFor(app.label, app.packageName, locale) { apps.again(app)?.let { own.run("app.open", locale, "app" to it.choice) } is HostResult.Ok }

    /** "What song is this?": Iris does not listen itself, an app does, and that one shows the song. */
    suspend fun song(locale: Locale): Reply {
        val (label, pkg) = SongRecognize.recogniser(context) ?: return Reply(locale.text(R.string.device_song_no_app), ok = false)
        return leaveFor(label, pkg, locale) { own.run("song.recognize", locale) is HostResult.Ok }
    }

    /** Said first: the other app takes the screen (and the voice) the moment it opens. */
    private suspend fun leaveFor(label: String, pkg: String, locale: Locale, open: suspend () -> Boolean): Reply {
        val said = context.localized(locale).resources.getStringArray(R.array.device_app_opening).random().format(label)
        announce.tryEmit(said)
        delay(1500)
        val ok = open()
        IrisLog.d("Assistant", "open app ok=$ok")
        val say = if (ok) said else locale.text(R.string.device_app_refused, label)
        return Reply(say, ok = ok, card = ChatCard.OpenedApp(label, pkg, null), quiet = true, spoken = if (ok) "" else say)
    }
}
