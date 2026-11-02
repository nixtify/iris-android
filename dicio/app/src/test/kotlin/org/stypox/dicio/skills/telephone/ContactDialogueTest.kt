package org.stypox.dicio.skills.telephone

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import org.dicio.skill.context.SkillContext
import org.dicio.skill.skill.InteractionPlan
import org.dicio.skill.skill.Specificity
import org.stypox.dicio.MockSkill
import org.stypox.dicio.MockSkillContext
import org.stypox.dicio.eval.SkillRanker
import org.stypox.dicio.sentences.Sentences
import java.util.Locale

class ContactDialogueTest : StringSpec({
    val ctx=object : SkillContext by MockSkillContext { override val locale=Locale.GERMAN }
    "real contact chooser survives a failed answer and resolves the first entry" {
        val yesNo=Sentences.UtilYesNo["de"]!!
        val chooser=ContactChooserIndex(listOf("Anna" to "1234","Anna Müller" to "5678"),yesNo)
        val ranker=SkillRanker(emptyList(),MockSkill(Specificity.LOW,0f))
        ranker.addBatchToTop(listOf(chooser))
        ranker.getBest(ctx,"das weiß ich gerade nicht") shouldBe null
        ranker.getFallbackSkill(ctx,"das weiß ich gerade nicht")
        ranker.hasAnyBatches() shouldBe true
        val selected=ranker.getBest(ctx,"den ersten")!!
        selected.inputData shouldBe 1
        val confirm=selected.generateOutput(ctx) as ConfirmCallOutput
        val next=(confirm.getInteractionPlan(ctx) as InteractionPlan.ReplaceSubInteraction).nextSkills.single()
        next.score(ctx,"Y-A").second shouldBe true
        next.score(ctx,"yeah").first.scoreIn01Range() shouldBe 1f
        next.score(ctx,"ja aber nicht anrufen").first.scoreIn01Range() shouldBe 0f
        // A negative response runs the real handler without ever accessing Android/calling a number.
        val no=next as org.stypox.dicio.util.RecognizeYesNoSkill
        (no.generateOutput(ctx,false) is ConfirmedCallOutput) shouldBe true
    }
    "ambiguous contact numbers and out-of-range choices cannot win the batch" {
        val chooser=ContactChooserIndex(listOf("Anna" to "1234","Anna Müller" to "5678"),Sentences.UtilYesNo["de"]!!)
        listOf("eins zwei drei","den dritten","den ersten oder zweiten","-1").forEach {
            chooser.score(ctx,it).first.scoreIn01Range() shouldBe 0f
        }
    }
    "duplicate names with distinct phone numbers require a number selection" {
        val chooser=ContactChooserName(listOf("Anna" to "1234","Anna" to "5678"),Sentences.UtilYesNo["de"]!!)
        chooser.score(ctx,"Anna").first.scoreIn01Range() shouldBe 0f
    }
})
