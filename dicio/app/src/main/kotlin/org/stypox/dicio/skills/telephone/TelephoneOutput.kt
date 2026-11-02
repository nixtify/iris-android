package org.stypox.dicio.skills.telephone

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.dicio.skill.skill.Skill
import org.dicio.skill.context.SkillContext
import org.dicio.skill.skill.InteractionPlan
import org.dicio.skill.skill.SkillOutput
import org.dicio.skill.standard.StandardRecognizerData
import org.stypox.dicio.R
import org.stypox.dicio.io.graphical.Headline
import org.stypox.dicio.sentences.Sentences
import org.stypox.dicio.util.getString

class TelephoneOutput(
    private val contacts: List<Pair<String, List<String>>>,
    private val yesNoData: StandardRecognizerData<Sentences.UtilYesNo>,
) : SkillOutput {
    // Iris: one numbered list for voice, UI and selection, including multiple numbers per name.
    private val choices = contacts.flatMap { c -> c.second.map { c.first to it } }.distinct().take(10)
    override fun getSpeechOutput(ctx: SkillContext): String {
        if (choices.isEmpty()) return ctx.getString(R.string.skill_telephone_unknown_contact)
        val en = ctx.locale.language == "en"
        val list = choices.mapIndexed { i, c ->
            val suffix = if (choices.count { it.first == c.first } > 1)
                (if (en) ", ending " else ", Endziffern ") + c.second.filter { it.isDigit() }.takeLast(4).toCharArray().joinToString(" ") else ""
            "${i+1}: ${c.first}$suffix"
        }.joinToString(". ")
        return org.stypox.dicio.iris.agent.PersonaDefaults.pack(ctx.locale.language)
            .render(org.stypox.dicio.iris.agent.Situation.CONTACT_CHOICES, mapOf("choices" to list))!!
    }

    override fun getInteractionPlan(ctx: SkillContext): InteractionPlan {
        if (choices.isEmpty()) return InteractionPlan.FinishInteraction
        return InteractionPlan.StartSubInteraction(reopenMicrophone = true, nextSkills = listOf(
            ContactChooserName(choices, yesNoData), ContactChooserIndex(choices, yesNoData)))
    }

    @Composable
    override fun GraphicalOutput(ctx: SkillContext) {
        if (contacts.isEmpty()) {
            Headline(text = getSpeechOutput(ctx))
        } else {
            Column {
                for (i in choices.indices) {
                    if (i != 0) {
                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    Text(
                        text = "${i+1}. ${choices[i].first}",
                        style = MaterialTheme.typography.titleMedium,
                    )

                    for (number in listOf(choices[i].second)) {
                        Text(
                            text = number,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(start = 8.dp, top = 2.dp)
                        )
                    }
                }
            }
        }
    }
}
