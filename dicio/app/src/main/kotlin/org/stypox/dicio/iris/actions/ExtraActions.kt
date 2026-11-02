package org.stypox.dicio.iris.actions

import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.provider.MediaStore
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.dicio.skill.context.SkillContext
import org.dicio.skill.skill.AlwaysBestScore
import org.dicio.skill.skill.Skill
import org.dicio.skill.skill.Specificity
import org.stypox.dicio.eval.SkillHandler
import org.stypox.dicio.eval.SkillWithResult
import org.stypox.dicio.iris.agent.Situation
import org.stypox.dicio.iris.nlu.IntentBridge
import org.stypox.dicio.skills.notify.NotifyHandler
import org.stypox.dicio.skills.notify.NotifyOutput
import org.stypox.dicio.skills.media.MediaSkill
import org.stypox.dicio.sentences.Sentences

object SearchPrefs {
    fun get(context: android.content.Context) = SearchProvider.find(context.getSharedPreferences("iris-capabilities",0).getString("search",null)) ?: SearchProvider.DUCKDUCKGO
    fun set(context: android.content.Context, provider: SearchProvider) { context.getSharedPreferences("iris-capabilities",0).edit().putString("search",provider.name).apply() }
}

object ExtraActions {
    fun prepare(command: ExtraCommand, skills: SkillHandler): IntentBridge.Outcome {
        val base=skills.skillsById.value[command.kind.skillId] ?: return IntentBridge.Outcome.Message(Situation.CAPABILITY_UNAVAILABLE,mapOf("action" to command.kind.skillId))
        val info=if(command.kind==ExtraKind.MUSIC) MusicHandoverInfo else base.correspondingSkillInfo
        val wrapper=object : Skill<ExtraCommand>(info,Specificity.HIGH) {
            override fun score(ctx: SkillContext,input: String) = AlwaysBestScore to command
            override suspend fun generateOutput(ctx: SkillContext,inputData: ExtraCommand) = execute(ctx,inputData,base)
        }
        return IntentBridge.Outcome.Skill(SkillWithResult(wrapper,AlwaysBestScore,command))
    }
    suspend fun execute(ctx: SkillContext, c: ExtraCommand, base: Skill<*>? = null): org.dicio.skill.skill.SkillOutput {
        val en=ctx.locale.language=="en"
        fun error(de: String, english: String) = StructuredOutput(Situation.ERROR,mapOf("reason" to if(en)english else de))
        suspend fun launch(intent: Intent, action: String): StructuredOutput = try {
            withContext(Dispatchers.Main) { ctx.android.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            StructuredOutput(Situation.ACTION_SENT,mapOf("action" to action))
        } catch (_: android.content.ActivityNotFoundException) { error("Keine passende App installiert.","No compatible app is installed.") }
          catch (_: SecurityException) { error("Android hat die Übergabe verweigert.","Android refused the request.") }
        return when(c.kind) {
            ExtraKind.CALCULATE -> {
                val r=SpokenCalculator.calculate(c.text,ctx.locale) ?: return error("Diese Rechnung ist nicht eindeutig oder nicht gültig.","This calculation is ambiguous or invalid.")
                StructuredOutput(Situation.CALCULATION,mapOf("result" to (if(r.rounded) { if(en)"approximately " else "gerundet " } else "")+r.number))
            }
            ExtraKind.SEARCH -> {
                val engine=c.provider ?: SearchPrefs.get(ctx.android)
                launch(Intent(Intent.ACTION_VIEW,engine.url(c.text).toUri()),if(en)"Search with ${engine.label}: ${c.text}" else "Suche mit ${engine.label}: ${c.text}")
            }
            ExtraKind.WEBSITE -> {
                val address=WebAddress.parse(c.text) ?: return error("Bitte nenne eine gültige HTTP- oder HTTPS-Webadresse.","Please give a valid HTTP or HTTPS web address.")
                launch(Intent(Intent.ACTION_VIEW,address.toUri()),if(en)"Open $address in the browser" else "$address im Browser öffnen")
            }
            ExtraKind.MUSIC -> launch(Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).putExtra(android.app.SearchManager.QUERY,c.text).putExtra(MediaStore.EXTRA_MEDIA_FOCUS,"vnd.android.cursor.item/audio"), if(en)"Music request: ${c.text.ifBlank { "music" }}" else "Musikanfrage: ${c.text.ifBlank { "Musik" }}")
            ExtraKind.MEDIA -> if (c.text == "query") MediaSessionActions.perform(ctx,null) else if (base is MediaSkill) base.generateOutput(ctx,when(c.text) { "pause"->Sentences.Media.Pause;"next"->Sentences.Media.Next;"previous"->Sentences.Media.Previous;else->Sentences.Media.Play })
                else error("Mediensteuerung ist nicht verfügbar.","Media control is unavailable.")
            ExtraKind.BATTERY -> {
                val status=ctx.android.registerReceiver(null,IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                val level=status?.getIntExtra(BatteryManager.EXTRA_LEVEL,-1) ?: -1
                val scale=status?.getIntExtra(BatteryManager.EXTRA_SCALE,-1) ?: -1
                if (level < 0 || scale <= 0 || level > scale) return error("Android meldet keinen gültigen Akkustand.","Android did not report a valid battery level.")
                val charging=status?.getIntExtra(BatteryManager.EXTRA_STATUS,-1) in setOf(BatteryManager.BATTERY_STATUS_CHARGING,BatteryManager.BATTERY_STATUS_FULL)
                StructuredOutput(Situation.BATTERY_STATUS,mapOf("level" to ((level*100L)/scale).toString(),"state" to if(charging) { if(en)"Charging." else "Wird geladen." } else ""))
            }
            ExtraKind.NOTIFICATIONS -> {
                val notices=NotifyHandler.Instance?.getActiveNotificationsList() ?: return error("Benachrichtigungszugriff ist noch nicht verbunden.","Notification access is not connected.")
                NotifyOutput(notices.filter { it.appName.equals(c.text,true) || it.appName.lowercase(ctx.locale).contains(c.text.lowercase(ctx.locale)) })
            }
        }
    }
}
