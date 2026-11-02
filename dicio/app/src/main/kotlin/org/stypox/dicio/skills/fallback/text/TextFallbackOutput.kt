package org.stypox.dicio.skills.fallback.text

import org.dicio.skill.context.SkillContext
import org.dicio.skill.skill.InteractionPlan
import org.stypox.dicio.R
import org.stypox.dicio.io.graphical.HeadlineSpeechSkillOutput
import org.stypox.dicio.util.getString

class TextFallbackOutput(
    val askToRepeat: Boolean
) : HeadlineSpeechSkillOutput {
    // Iris: final fallback includes localized, concrete examples; no generated answer.
    override fun getSpeechOutput(ctx: SkillContext): String =
        org.stypox.dicio.iris.agent.PersonaDefaults.pack(ctx.locale.language)
            .render(org.stypox.dicio.iris.agent.Situation.UNKNOWN, emptyMap())!!

    // this makes it so that the evaluator will open the microphone again, but the skill provided
    // will never actually match, so the previous batch of skills will be used instead
    override fun getInteractionPlan(ctx: SkillContext) =
        InteractionPlan.Continue(reopenMicrophone = askToRepeat)
}
