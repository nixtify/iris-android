package org.stypox.dicio.iris.actions

import org.dicio.skill.context.SkillContext
import org.stypox.dicio.io.graphical.HeadlineSpeechSkillOutput
import org.stypox.dicio.iris.agent.PersonaDefaults
import org.stypox.dicio.iris.agent.Situation
import org.stypox.dicio.iris.IrisAssistant

/** The adapter supplies facts; only PersonaPack constructs user-facing sentences. */
open class StructuredOutput(val situation: Situation, val slots: Map<String,String> = emptyMap()) : HeadlineSpeechSkillOutput {
    override fun getSpeechOutput(ctx: SkillContext): String = IrisAssistant(ctx.android).activePack()?.render(situation,slots)
        ?: PersonaDefaults.pack(ctx.locale.language).render(situation,slots)!!
}
