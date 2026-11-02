package org.stypox.dicio.skills.calculator

import net.objecthunter.exp4j.ExpressionBuilder
import org.dicio.numbers.unit.Number
import org.dicio.skill.context.SkillContext
import org.dicio.skill.skill.SkillInfo
import org.dicio.skill.skill.SkillOutput
import org.dicio.skill.standard.StandardRecognizerData
import org.dicio.skill.standard.StandardRecognizerSkill
import org.dicio.skill.standard.util.MatchHelper
import org.stypox.dicio.sentences.Sentences.Calculator
import org.stypox.dicio.sentences.Sentences.CalculatorOperators
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols

class CalculatorSkill(
    correspondingSkillInfo: SkillInfo,
    data: StandardRecognizerData<Calculator>,
    private val operatorRecognizerData: StandardRecognizerData<CalculatorOperators>,
) : StandardRecognizerSkill<Calculator>(correspondingSkillInfo, data) {

    private fun getOperation(
        ctx: SkillContext,
        operatorSection: StandardRecognizerData<CalculatorOperators>,
        text: String
    ): CalculatorOperators? {
        val helper = MatchHelper(ctx.parserFormatter, text)
        val (score, result) = operatorSection.score(helper, text)
        return if (score.scoreIn01Range() < 0.3) {
            null
        } else {
            result
        }
    }

    private fun numberToString(decimalFormat: DecimalFormat, number: Number): String {
        return if (number.isDecimal) {
            decimalFormat.format(number.decimalValue())
        } else {
            number.integerValue().toString()
        }
    }

    // Iris: a bounded explicit grammar replaces unknown-operator-as-addition guessing.
    override suspend fun generateOutput(ctx: SkillContext, inputData: Calculator): SkillOutput {
        val text = (inputData as? Calculator.Calculate)?.calculation.orEmpty()
        val result = org.stypox.dicio.iris.actions.SpokenCalculator.calculate(text, ctx.locale)
            ?: return CalculatorOutput(null, "", "")
        val spoken = (if (result.rounded) { if (ctx.locale.language == "en") "approximately " else "gerundet " } else "") + result.number
        return CalculatorOutput(result.number, spoken, result.expression + " =")
    }
}
