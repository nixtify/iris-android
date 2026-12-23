package app.iris.capabilities.calculator

import app.iris.assistant.ChatCard
import app.iris.assistant.StatusKind
import app.iris.capabilities.Capability
import app.iris.capabilities.HostArgs
import app.iris.capabilities.HostResult
import javax.inject.Inject
import org.json.JSONObject
import org.stypox.dicio.iris.actions.SpokenCalculator

/** Works out one expression. What is no calculation, or has no result (a division by zero), is `failed`. */
internal class CalculatorCompute @Inject constructor() : Capability {
    override val action = "calculator.compute"
    override val endsWithTurn = true

    override suspend fun run(args: HostArgs): HostResult {
        val answer = SpokenCalculator.calculate(args.required("expression"), args.locale) ?: return HostResult.Failed(HostResult.Code.FAILED)
        val read = answer.expression.trimEnd('.', ' ')
        return HostResult.Ok(JSONObject().put("expression", read).put("result", answer.number), listOf(ChatCard.Status(StatusKind.CALCULATION, answer.number, read)))
    }
}
