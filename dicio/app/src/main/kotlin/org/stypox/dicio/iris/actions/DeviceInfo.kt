package org.stypox.dicio.iris.actions

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import org.dicio.skill.context.SkillContext
import org.dicio.skill.skill.*

object DeviceInfo : SkillInfo("device") {
    override fun name(context: Context) = if(context.resources.configuration.locales[0].language=="en") "Device status" else "Gerätestatus"
    override fun sentenceExample(context: Context) = if(context.resources.configuration.locales[0].language=="en") "What is my battery level?" else "Wie viel Akku habe ich?"
    @Composable override fun icon() = rememberVectorPainter(Icons.Default.BatteryStd)
    override fun build(ctx: SkillContext): Skill<*> = object : Skill<ExtraCommand?>(this,Specificity.HIGH) {
        override fun score(ctx: SkillContext,input: String): Pair<Score,ExtraCommand?> {
            val c=ExtraCommandParser.parse(input,ctx.locale.language)?.takeIf { it.kind==ExtraKind.BATTERY }
            return (if(c==null)AlwaysWorstScore else AlwaysBestScore) to c
        }
        override suspend fun generateOutput(ctx: SkillContext,inputData: ExtraCommand?) = ExtraActions.execute(ctx,requireNotNull(inputData))
    }
}
