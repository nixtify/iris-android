package org.stypox.dicio.iris.ui

import androidx.compose.runtime.Composable
import org.dicio.skill.context.SkillContext
import org.dicio.skill.skill.SkillOutput

/** Stores the actual spoken sentence once, while preserving interactive skill cards. */
class SpokenOutput(val original: SkillOutput, private val spoken: String) : SkillOutput {
    override fun getSpeechOutput(ctx: SkillContext) = spoken
    override fun getInteractionPlan(ctx: SkillContext) = original.getInteractionPlan(ctx)
    @Composable override fun GraphicalOutput(ctx: SkillContext) { original.GraphicalOutput(ctx) }
}
