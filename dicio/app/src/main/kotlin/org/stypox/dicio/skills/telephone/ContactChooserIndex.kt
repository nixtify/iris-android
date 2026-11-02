package org.stypox.dicio.skills.telephone

import org.dicio.skill.context.SkillContext
import org.dicio.skill.skill.AlwaysBestScore
import org.dicio.skill.skill.AlwaysWorstScore
import org.dicio.skill.skill.Score
import org.dicio.skill.skill.Skill
import org.dicio.skill.skill.SkillOutput
import org.dicio.skill.skill.Specificity

import org.dicio.skill.standard.StandardRecognizerData
import org.stypox.dicio.sentences.Sentences

class ContactChooserIndex internal constructor(
    private val contacts: List<Pair<String, String>>,
    private val yesNoData: StandardRecognizerData<Sentences.UtilYesNo>,
) : Skill<Int>(TelephoneInfo, Specificity.HIGH) {

    override fun score(
        ctx: SkillContext,
        input: String
    ): Pair<Score, Int> {
        // Iris: context-local ordinals; reject multi-choice/ambiguous replies instead of taking their first number.
        val index = if (ctx.locale.language in setOf("de", "en")) {
            org.stypox.dicio.iris.dialogue.DialogReply.ordinal(input)?.toLong() ?: 0
        } else ctx.parserFormatter?.extractNumber(input)?.preferOrdinal(true)?.integerOnly(true)?.parseFirstIfInteger() ?: 0
        return Pair(
            if (index <= 0 || index > contacts.size) AlwaysWorstScore else AlwaysBestScore,
            index.toInt()
        )
    }

    override suspend fun generateOutput(ctx: SkillContext, inputData: Int): SkillOutput {
        if (inputData > 0 && inputData <= contacts.size) {
            val contact = contacts[inputData - 1]
            return ConfirmCallOutput(contact.first, contact.second, yesNoData)
        } else {
            // impossible situation
            return ConfirmedCallOutput(null)
        }
    }
}
