package org.stypox.dicio.iris.actions

import net.objecthunter.exp4j.ExpressionBuilder
import org.stypox.dicio.iris.nlu.Normalizer
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/** Explicit bounded arithmetic grammar. Unknown operators must never silently become addition. */
object SpokenCalculator {
    data class Result(val expression: String, val number: String, val rounded: Boolean)
    fun calculate(input: String, locale: Locale): Result? {
        if (input.length > 256) return null
        var t = input.lowercase(Locale.ROOT).trim().replace('−','-').replace('×','*').replace('÷','/').replace(',','.')
            .replace(Regex("^(?:was ist|wie viel ist|wieviel ist|berechne|rechne|calculate|what is|what's)\\s+"), "")
            .trim().trimEnd('?', '=')
        t = Regex("\\p{L}+").replace(t) { Normalizer.normalize(it.value) }
        t = t.replace(Regex("(\\d+)\\s+(?:komma|point)\\s+(\\d+)"), "$1.$2")
        val percent = Regex("^([+-]?\\d+(?:\\.\\d+)?)\\s*(?:prozent|percent|%)\\s+(?:von|of)\\s+([+-]?\\d+(?:\\.\\d+)?)$").matchEntire(t)
        if (percent != null) t = "(${percent.groupValues[1]}/100)*${percent.groupValues[2]}"
        val words = listOf("klammer auf" to "(", "klammer zu" to ")", "open parenthesis" to "(", "close parenthesis" to ")",
            "quadratwurzel aus" to "sqrt", "wurzel aus" to "sqrt", "square root of" to "sqrt", "geteilt durch" to "/", "divided by" to "/",
            "multipliziert mit" to "*", "multiplied by" to "*", "dividiert durch" to "/", "geteilt" to "/", "durch" to "/", "dividiert" to "/", "plus" to "+", "minus" to "-", "times" to "*", "mal" to "*", "hoch" to "^", "to the power of" to "^")
        words.forEach { (from,to) -> t=t.replace(Regex("(?<![\\p{L}])"+Regex.escape(from)+"(?![\\p{L}])"),to) }
        t = t.replace(Regex("sqrt\\s+(\\d+(?:\\.\\d+)?)"), "sqrt($1)").replace(Regex("\\s+"), "")
        if (t.isBlank() || t.length > 256 || !t.contains(Regex("[+*/^()-]|sqrt"))) return null
        if (t.replace("sqrt", "").any { it !in "0123456789.+-*/^()" }) return null
        if (Regex("\\d\\(").containsMatchIn(t)) return null // no implicit guessing of missing operators
        return try {
            val value=ExpressionBuilder(t).build().evaluate()
            if (!value.isFinite() || kotlin.math.abs(value) > 1e15) return null
            val format=DecimalFormat("0.########",DecimalFormatSymbols(locale)).also { it.isGroupingUsed=false }
            val text=format.format(value)
            val parsed=format.parse(text)?.toDouble() ?: return null
            Result(t,text,kotlin.math.abs(value-parsed)>1e-10)
        } catch (_: IllegalArgumentException) { null } catch (_: ArithmeticException) { null }
    }
}
