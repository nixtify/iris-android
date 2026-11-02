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
import org.stypox.dicio.util.StringUtils

class ContactChooserName internal constructor(
    private val contacts: List<Pair<String, String>>,
    private val yesNoData: StandardRecognizerData<Sentences.UtilYesNo>,
) :
    // use a low specificity to prefer the index-based contact chooser
    Skill<Pair<String, String>?>(TelephoneInfo, Specificity.LOW) {

    override fun score(
        ctx: SkillContext,
        input: String
    ): Pair<Score, Pair<String, String>?> {
        // Iris: a tied name/number needs an explicit numbered selection.
        val ranked = contacts.mapNotNull { c -> org.stypox.dicio.iris.dialogue.ContactRanking.score(c.first, input)?.let { c to it } }
            .sortedBy { it.second }
        val best = ranked.firstOrNull()
        val bestContact = best?.takeIf { ranked.count { c -> c.second == it.second } == 1 }?.first

        return Pair(
            if (bestContact == null) AlwaysWorstScore else AlwaysBestScore,
            bestContact
        )
    }

    override suspend fun generateOutput(ctx: SkillContext, inputData: Pair<String, String>?): SkillOutput {
        return inputData?.let {
            ConfirmCallOutput(it.first, it.second, yesNoData)
        }
            // impossible situation
            ?: ConfirmedCallOutput(null)
    }
}
