package app.iris.skills

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.location.LocationManager
import android.net.wifi.WifiManager
import android.provider.Settings
import java.util.Locale
import org.stypox.dicio.iris.agent.PersonaDefaults
import org.stypox.dicio.iris.agent.Situation
import org.stypox.dicio.iris.device.SystemCommand
import org.stypox.dicio.iris.device.SystemPanel
import org.stypox.dicio.iris.dialogue.DialogReply
import org.stypox.dicio.iris.nlu.nluRegex

/**
 * Phone switches. Android does not let an app turn Wi-Fi, Bluetooth and the like on or off by itself, so Iris opens the
 * right settings panel and says so. It reads a state only where Android lets it (Wi-Fi, airplane mode, location), and the
 * flashlight is switched for real and only reported after Android accepted it.
 */
class SystemService(private val context: Context) {

    sealed interface Flashlight { data object On : Flashlight; data object Off : Flashlight }

    fun parseFlashlight(raw: String, language: String): Flashlight? {
        if (language !in setOf("de", "en")) return null
        val t = DialogReply.normalize(raw)
        if (!nluRegex("\\b(?:taschenlampe|lampe|licht|blitz|flashlight|torch)\\b").containsMatchIn(t)) return null
        val off = nluRegex("\\b(?:aus|ausschalten|ausmachen|schalte aus|mach aus|off|disable|stop)\\b").containsMatchIn(t)
        val on = nluRegex("\\b(?:an|einschalten|anmachen|schalte an|mach an|on|enable|start|turn on)\\b").containsMatchIn(t)
        return when {
            off && !on -> Flashlight.Off
            on && !off -> Flashlight.On
            else -> null
        }
    }

    /** Whether this phone has a flashlight Iris can switch. */
    fun hasFlashlight(): Boolean = try {
        val cm = context.getSystemService(CameraManager::class.java)
        cm.cameraIdList.any { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
    } catch (_: Exception) { false }

    /** Switches the flashlight; true only when Android accepted it. */
    fun setFlashlight(on: Boolean): Boolean = try {
        val cm = context.getSystemService(CameraManager::class.java)
        val id = cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
        if (id == null) false else { cm.setTorchMode(id, on); true }
    } catch (_: Exception) { false }

    fun flashlight(state: Flashlight, locale: Locale): String {
        val pack = PersonaDefaults.pack(if (locale.language == "de") "de" else "en")
        val en = locale.language != "de"
        val cm = context.getSystemService(CameraManager::class.java)
        val id = try {
            cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
        } catch (_: Exception) { null }
            ?: return if (en) "This phone has no flashlight I can reach." else "Dieses Handy hat keine Taschenlampe, die ich erreichen kann."
        return try {
            cm.setTorchMode(id, state is Flashlight.On)
            pack.render(if (state is Flashlight.On) Situation.FLASHLIGHT_ON else Situation.FLASHLIGHT_OFF, emptyMap()).orEmpty()
        } catch (_: Exception) {
            if (en) "Android did not let me switch the flashlight." else "Android hat das Schalten der Taschenlampe nicht erlaubt."
        }
    }

    fun run(cmd: SystemCommand, locale: Locale): String {
        val en = locale.language != "de"
        val pack = PersonaDefaults.pack(if (en) "en" else "de")
        val name = panelName(cmd.panel, en)
        if (cmd.query) {
            readState(cmd.panel)?.let { on ->
                return pack.render(Situation.SYSTEM_STATE, mapOf("setting" to name, "state" to if (on) (if (en) "on" else "an") else (if (en) "off" else "aus"))).orEmpty()
            }
        }
        val intent = Intent(panelAction(cmd.panel)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            pack.render(Situation.SYSTEM_PANEL, mapOf("setting" to name)).orEmpty()
        } catch (_: Exception) {
            if (en) "I could not open the settings for $name." else "Ich konnte die Einstellungen für $name nicht öffnen."
        }
    }

    /** Opens the settings panel; true when Android accepted it (apps may open the panel, not switch the setting). */
    fun openPanel(panel: SystemPanel): Boolean = try {
        context.startActivity(Intent(panelAction(panel)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
    } catch (_: Exception) { false }

    /** Whether the setting is on, where Android tells it (Wi-Fi, airplane mode, location); null otherwise. */
    fun state(panel: SystemPanel): Boolean? = readState(panel)

    /** True or false where Android allows reading the state without special access; null otherwise. */
    @Suppress("DEPRECATION")
    private fun readState(panel: SystemPanel): Boolean? = try {
        when (panel) {
            SystemPanel.WIFI, SystemPanel.INTERNET -> context.applicationContext.getSystemService(WifiManager::class.java)?.isWifiEnabled
            SystemPanel.AIRPLANE -> Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1
            SystemPanel.LOCATION -> context.getSystemService(LocationManager::class.java)?.isLocationEnabled
            else -> null
        }
    } catch (_: Exception) { null }

    private fun panelAction(p: SystemPanel): String = when (p) {
        SystemPanel.WIFI -> Settings.Panel.ACTION_WIFI
        SystemPanel.INTERNET -> Settings.Panel.ACTION_INTERNET_CONNECTIVITY
        SystemPanel.MOBILE_DATA -> Settings.ACTION_DATA_ROAMING_SETTINGS
        SystemPanel.AIRPLANE -> Settings.ACTION_AIRPLANE_MODE_SETTINGS
        SystemPanel.BLUETOOTH -> Settings.ACTION_BLUETOOTH_SETTINGS
        SystemPanel.SOUND -> Settings.Panel.ACTION_VOLUME
        SystemPanel.LOCATION -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
        SystemPanel.NFC -> Settings.Panel.ACTION_NFC
        SystemPanel.BATTERY_SAVER -> Settings.ACTION_BATTERY_SAVER_SETTINGS
        SystemPanel.DISPLAY -> Settings.ACTION_DISPLAY_SETTINGS
    }

    private fun panelName(p: SystemPanel, en: Boolean): String = when (p) {
        SystemPanel.WIFI -> "Wi-Fi"
        SystemPanel.INTERNET -> if (en) "internet" else "Internet"
        SystemPanel.MOBILE_DATA -> if (en) "mobile data" else "mobile Daten"
        SystemPanel.AIRPLANE -> if (en) "airplane mode" else "Flugmodus"
        SystemPanel.BLUETOOTH -> "Bluetooth"
        SystemPanel.SOUND -> if (en) "volume" else "Lautstärke"
        SystemPanel.LOCATION -> if (en) "location" else "Standort"
        SystemPanel.NFC -> "NFC"
        SystemPanel.BATTERY_SAVER -> if (en) "battery saver" else "Energiesparmodus"
        SystemPanel.DISPLAY -> if (en) "display" else "Display"
    }
}
