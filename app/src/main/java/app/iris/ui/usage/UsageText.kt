package app.iris.ui.usage

import androidx.annotation.PluralsRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import app.iris.usage.Sums
import com.anisync.android.R
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

@Composable
private fun locale(): Locale = LocalConfiguration.current.locales[0]

/** [n] with the separators of the language. */
@Composable
internal fun number(n: Long): String = NumberFormat.getIntegerInstance(locale()).format(n)

@Composable
internal fun counted(@PluralsRes words: Int, n: Int): String = pluralStringResource(words, n, number(n.toLong()))

/** The tokens in both directions; unknown when nobody named any. */
@Composable
internal fun tokens(sums: Sums): String =
    if (sums.tokens == 0L && sums.noTokens > 0) stringResource(R.string.usage_tokens_unknown) else stringResource(R.string.usage_tokens, number(sums.tokens))

@Composable
internal fun cost(sums: Sums): String {
    val amount = sums.cost ?: return stringResource(R.string.usage_cost_unknown)
    val locale = locale()
    return if (amount > 0 && amount < CENT) stringResource(R.string.usage_cost_under, dollars(CENT, locale)) else dollars(amount, locale)
}

/** That the cost, or a part of it, comes from the provider's price list; null when the provider named all of it. */
@Composable
internal fun listPrice(sums: Sums): String? = when {
    sums.listed <= 0 -> null
    sums.named > 0 -> stringResource(R.string.usage_cost_list_partly)
    else -> stringResource(R.string.usage_cost_list)
}

private const val CENT = 0.01

internal fun dollars(amount: Double, locale: Locale): String = NumberFormat.getCurrencyInstance(locale).apply {
    currency = Currency.getInstance("USD"); minimumFractionDigits = 2; maximumFractionDigits = 2; roundingMode = RoundingMode.HALF_UP
}.format(amount)

/** A name with its value at the other end; the value goes below where both do not fit. */
@Composable
internal fun NameAndValue(name: String, value: String?, style: TextStyle = MaterialTheme.typography.bodyLarge) =
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(name, Modifier.padding(end = 12.dp), style = style)
        value?.let { Text(it, style = style.copy(fontFeatureSettings = "tnum")) }
    }

@Composable
internal fun Quiet(text: String) = Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
