package com.anisync.android.presentation.settings.speech

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.marmalade.stt.R as Stt
import app.marmalade.stt.install.EngineLanguages
import app.marmalade.stt.install.EngineQuality
import app.marmalade.stt.install.QualityRating
import app.marmalade.stt.install.SpeedTier
import app.marmalade.stt.install.SttEngineDescriptor
import java.text.Collator
import java.util.Locale

// The SPEED / QUALITY / LANGUAGES spec block of Marmalade STT's engine card, kept as it is (same three axes, same
// five-segment traffic-light meters, same words), drawn with Iris's theme. The labels and the rating come from
// Marmalade's own engine data ([EngineQuality], [SpeedTier]); only the drawing is Iris's.

/** SPEED, QUALITY and LANGUAGES of [engine] for a user who speaks [language]; [speedTier] is this phone's. */
@Composable
fun EngineSpecBlock(
    engine: SttEngineDescriptor,
    speedTier: SpeedTier?,
    language: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SpecRow(stringResource(Stt.string.engine_detail_speed)) {
            if (speedTier == null) SpecText(stringResource(Stt.string.engine_speed_unmeasured))
            else {
                val phrase = stringResource(speedMeterRes(speedTier))
                Meter(fill = speedTier.meterFill, segments = SEGMENTS, modifier = Modifier.semantics { contentDescription = phrase })
                SpecCaption(stringResource(speedWordRes(speedTier)))
            }
        }
        SpecRow(stringResource(Stt.string.engine_detail_quality)) {
            val rating = EngineQuality.rating(engine, language)
            if (rating == null) SpecText(stringResource(Stt.string.engine_quality_not_rated))
            else {
                val spoken = qualityText(rating, language)
                Column(Modifier.clearAndSetSemantics { contentDescription = spoken }) {
                    Meter(fill = rating.stars, segments = SEGMENTS)
                    SpecCaption(stringResource(qualityWord(rating.stars)))
                    rating.language.takeIf { it != EngineLanguages.normalize(language) }?.let {
                        SpecCaption(stringResource(Stt.string.engine_quality_tested_in, languageNameInText(it)))
                    }
                }
            }
        }
        SpecRow(stringResource(Stt.string.engine_detail_languages)) { LanguagesValue(EngineLanguages.of(engine)) }
    }
}

@Composable
private fun SpecRow(label: String, value: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label.uppercase(androidx.compose.ui.platform.LocalConfiguration.current.locales[0]), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        value()
    }
}

@Composable
private fun SpecText(text: String) =
    Text(text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)

@Composable
private fun SpecCaption(text: String) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun LanguagesValue(codes: Set<String>) {
    val displayLocale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    if (codes.size == 1) { SpecText(languageName(codes.single(), displayLocale)); return }
    var open by rememberSaveable { mutableStateOf(false) }
    val spoken = pluralStringResource(Stt.plurals.engine_languages_count, codes.size, codes.size)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clearAndSetSemantics { contentDescription = spoken }
            .clickable { open = true },
    ) {
        Text(
            stringResource(Stt.string.engine_languages_see_all, codes.size),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
    }
    if (open) {
        val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(stringResource(Stt.string.engine_detail_languages)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    codes.map { languageName(it, locale) }.sortedWith(Collator.getInstance(locale)).forEach {
                        Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 4.dp))
                    }
                }
            },
            confirmButton = { TextButton(onClick = { open = false }) { Text(stringResource(Stt.string.engine_dialog_close)) } },
        )
    }
}

/** Five segments, lit ones in the traffic-light colour of how full the meter is, the rest outlined. */
@Composable
internal fun Meter(fill: Int, segments: Int, modifier: Modifier = Modifier) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val on = bandColor(fill, segments, dark)
    val off = if (dark) Color(0xFFA8A29E) else Color(0xFF78716C)
    val shape = RoundedCornerShape(2.dp)
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        repeat(segments) { i ->
            Box(
                Modifier.size(width = 6.dp, height = 12.dp)
                    .then(if (i < fill) Modifier.background(on, shape) else Modifier.border(1.dp, off, shape)),
            )
        }
    }
}

private fun Color.luminance(): Float = 0.2126f * red + 0.7152f * green + 0.0722f * blue

private fun bandColor(fill: Int, segments: Int, dark: Boolean): Color = when {
    fill >= segments -> if (dark) Color(0xFF4ADE80) else Color(0xFF15803D)
    fill * 5 >= segments * 3 -> if (dark) Color(0xFFA3E635) else Color(0xFF4D7C0F)
    fill * 5 >= segments * 2 -> if (dark) Color(0xFFFBBF24) else Color(0xFFB45309)
    else -> if (dark) Color(0xFFEF4444) else Color(0xFFDC2626)
}

@StringRes
internal fun qualityWord(stars: Int): Int = when (stars) {
    5 -> Stt.string.engine_quality_best
    4 -> Stt.string.engine_quality_great
    3 -> Stt.string.engine_quality_good
    2 -> Stt.string.engine_quality_fair
    else -> Stt.string.engine_quality_basic
}

@Composable
private fun qualityText(rating: QualityRating, userLanguage: String): String {
    val word = stringResource(qualityWord(rating.stars))
    val other = rating.language.takeIf { it != EngineLanguages.normalize(userLanguage) }
    return other?.let { stringResource(Stt.string.engine_quality_in_language, word, languageNameInText(it)) } ?: word
}

@StringRes
private fun speedMeterRes(tier: SpeedTier): Int = when (tier) {
    SpeedTier.FASTEST -> Stt.string.engine_speed_tier_fastest
    SpeedTier.VERY_FAST -> Stt.string.engine_speed_tier_very_fast
    SpeedTier.FAST -> Stt.string.engine_speed_tier_fast
    SpeedTier.MODERATE -> Stt.string.engine_speed_tier_moderate
    SpeedTier.SLOW -> Stt.string.engine_speed_word_slow
}

@StringRes
internal fun speedWordRes(tier: SpeedTier): Int = when (tier) {
    SpeedTier.FASTEST -> Stt.string.engine_speed_word_fastest
    SpeedTier.VERY_FAST -> Stt.string.engine_speed_word_very_fast
    SpeedTier.FAST -> Stt.string.engine_speed_word_fast
    SpeedTier.MODERATE -> Stt.string.engine_speed_word_moderate
    SpeedTier.SLOW -> Stt.string.engine_speed_word_slow
}

fun languageNameInText(code: String, locale: Locale = Locale.getDefault()): String =
    Locale.forLanguageTag(code).getDisplayLanguage(locale).ifEmpty { code }

fun languageName(code: String, locale: Locale = Locale.getDefault()): String =
    languageNameInText(code, locale).replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }

private const val SEGMENTS = 5
