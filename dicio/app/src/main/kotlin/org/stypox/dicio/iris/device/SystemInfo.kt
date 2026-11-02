package org.stypox.dicio.iris.device

import android.content.Context
import android.content.Intent
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.Settings
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.dicio.skill.context.SkillContext
import org.dicio.skill.skill.*
import org.stypox.dicio.iris.actions.StructuredOutput
import org.stypox.dicio.iris.agent.Situation

object SystemInfo : SkillInfo("system-panels") {
    override fun name(context: Context)=if(context.resources.configuration.locales[0].language=="en") "Android settings" else "Android-Einstellungen"
    override fun sentenceExample(context: Context)=if(context.resources.configuration.locales[0].language=="en") "Open Wi-Fi settings" else "Öffne die WLAN-Einstellung"
    @Composable override fun icon()=rememberVectorPainter(Icons.Default.Settings)
    override fun build(ctx: SkillContext): Skill<*> = SystemSkill()
}
class SystemSkill : Skill<SystemCommand?>(SystemInfo,Specificity.HIGH) {
    override fun score(ctx: SkillContext,input: String): Pair<Score,SystemCommand?> {
        val command=SystemCommands.parse(input,ctx.locale.language)
        return (if(command==null)AlwaysWorstScore else AlwaysBestScore) to command
    }
    override suspend fun generateOutput(ctx: SkillContext,inputData: SystemCommand?): SkillOutput {
        val command=requireNotNull(inputData);val en=ctx.locale.language=="en"
        val name=when(command.panel) {
            SystemPanel.WIFI->"WLAN / Wi-Fi";SystemPanel.INTERNET->"Internet";SystemPanel.MOBILE_DATA->if(en)"Mobile data" else "Mobile Daten"
            SystemPanel.AIRPLANE->if(en)"Airplane mode" else "Flugmodus";SystemPanel.BLUETOOTH->"Bluetooth";SystemPanel.SOUND->if(en)"Sound" else "Ton"
            SystemPanel.LOCATION->if(en)"Location" else "Standort";SystemPanel.NFC->"NFC";SystemPanel.BATTERY_SAVER->if(en)"Battery saver" else "Energiesparmodus";SystemPanel.DISPLAY->if(en)"Display" else "Anzeige"
        }
        if(command.query && command.panel in setOf(SystemPanel.WIFI,SystemPanel.AIRPLANE,SystemPanel.BATTERY_SAVER)) {
            val enabled=when(command.panel) {
                SystemPanel.WIFI->ctx.android.applicationContext.getSystemService(WifiManager::class.java)?.isWifiEnabled
                SystemPanel.AIRPLANE->Settings.Global.getInt(ctx.android.contentResolver,Settings.Global.AIRPLANE_MODE_ON,-1).let { if(it in 0..1)it==1 else null }
                else->ctx.android.getSystemService(android.os.PowerManager::class.java)?.isPowerSaveMode
            }
            if(enabled!=null)return StructuredOutput(Situation.SYSTEM_STATE,mapOf("setting" to name,"state" to if(enabled) {if(en)"on" else "an"} else {if(en)"off" else "aus"}))
        }
        val action=when(command.panel) {
            SystemPanel.WIFI->if(Build.VERSION.SDK_INT>=29)Settings.Panel.ACTION_WIFI else Settings.ACTION_WIFI_SETTINGS
            SystemPanel.INTERNET,SystemPanel.MOBILE_DATA->if(Build.VERSION.SDK_INT>=29)Settings.Panel.ACTION_INTERNET_CONNECTIVITY else Settings.ACTION_WIRELESS_SETTINGS
            SystemPanel.AIRPLANE->Settings.ACTION_AIRPLANE_MODE_SETTINGS;SystemPanel.BLUETOOTH->Settings.ACTION_BLUETOOTH_SETTINGS
            SystemPanel.SOUND->Settings.ACTION_SOUND_SETTINGS;SystemPanel.LOCATION->Settings.ACTION_LOCATION_SOURCE_SETTINGS
            SystemPanel.NFC->Settings.ACTION_NFC_SETTINGS;SystemPanel.BATTERY_SAVER->Settings.ACTION_BATTERY_SAVER_SETTINGS;SystemPanel.DISPLAY->Settings.ACTION_DISPLAY_SETTINGS
        }
        return try {
            withContext(Dispatchers.Main) { ctx.android.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            StructuredOutput(Situation.SYSTEM_PANEL,mapOf("setting" to name))
        } catch(_:Exception) { StructuredOutput(Situation.ERROR,mapOf("reason" to if(en)"Android did not open that setting." else "Android hat diese Einstellung nicht geöffnet.")) }
    }
}
