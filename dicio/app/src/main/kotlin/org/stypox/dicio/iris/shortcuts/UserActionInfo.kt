package org.stypox.dicio.iris.shortcuts

import android.content.Context
import android.content.Intent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Extension
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.dicio.skill.context.SkillContext
import org.dicio.skill.skill.*
import org.stypox.dicio.iris.actions.StructuredOutput
import org.stypox.dicio.iris.actions.WebAddress
import org.stypox.dicio.iris.agent.Situation
import org.stypox.dicio.iris.dialogue.DialogReply
import java.util.concurrent.atomic.AtomicBoolean

object UserActionInfo : SkillInfo("user-actions") {
    override fun name(context: Context)=if(context.resources.configuration.locales[0].language=="en")"My actions" else "Eigene Aktionen"
    override fun sentenceExample(context: Context)=if(context.resources.configuration.locales[0].language=="en")"Run action read manga" else "Führe Aktion Manga weiterlesen aus"
    @Composable override fun icon()=rememberVectorPainter(Icons.Default.Extension)
    override fun build(ctx: SkillContext): Skill<*> = UserActionSkill()
}
class UserActionSkill : Skill<UserActionMatch?>(UserActionInfo,Specificity.HIGH) {
    override fun score(ctx: SkillContext,input: String): Pair<Score,UserActionMatch?> {
        val match=UserActionMatcher.match(input,UserActionStore.all(ctx.android))
        return (if(match==null)AlwaysWorstScore else AlwaysBestScore) to match
    }
    override suspend fun generateOutput(ctx: SkillContext,inputData: UserActionMatch?): SkillOutput {
        val match=requireNotNull(inputData)
        if(match.approximate || match.action.confirm) {
            val used=AtomicBoolean(false)
            val answer=object : Skill<Boolean?>(UserActionInfo,Specificity.HIGH) {
                override fun score(ctx: SkillContext,input: String): Pair<Score,Boolean?> { val reply=DialogReply.confirmation(input);return (if(reply==null)AlwaysWorstScore else AlwaysBestScore) to reply }
                override suspend fun generateOutput(ctx: SkillContext,inputData: Boolean?): SkillOutput {
                    if(!used.compareAndSet(false,true) || inputData!=true)return StructuredOutput(Situation.DIALOG_CANCELLED)
                    return execute(ctx,match.action)
                }
            }
            return object : StructuredOutput(Situation.USER_ACTION_CONFIRM,mapOf("action" to match.action.name)) {
                override fun getInteractionPlan(ctx: SkillContext)=InteractionPlan.ReplaceSubInteraction(reopenMicrophone=true,nextSkills=listOf(answer))
            }
        }
        return execute(ctx,match.action)
    }
    private suspend fun execute(ctx: SkillContext,action: UserAction): SkillOutput {
        val en=ctx.locale.language=="en"
        fun error()=StructuredOutput(Situation.ERROR,mapOf("reason" to if(en)"The configured app or shortcut is unavailable." else "Die eingerichtete App oder Verknüpfung ist nicht verfügbar."))
        if(UserActionStore.all(ctx.android).none { it==action })return error()
        val intent=when(action.type) {
            UserActionType.OPEN_APP -> ctx.android.packageManager.getLaunchIntentForPackage(action.target)
            UserActionType.OPEN_URL -> WebAddress.parse(action.target)?.let { Intent(Intent.ACTION_VIEW,it.toUri()) }
            UserActionType.APP_SHORTCUT -> runCatching { ShortcutAccess.sanitize(ctx.android,Intent.parseUri(action.target,Intent.URI_INTENT_SCHEME),action.packageName) }.getOrNull()
        } ?: return error()
        return try {
            withContext(Dispatchers.Main) { ctx.android.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            StructuredOutput(Situation.ACTION_SENT,mapOf("action" to action.name))
        } catch(_:Exception) { error() }
    }
}
