package com.anisync.android.presentation.settings.speech

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import app.marmalade.stt.R as Stt
import app.marmalade.stt.install.EngineLanguages
import app.marmalade.stt.install.EngineQuality
import app.marmalade.stt.install.InstallState
import com.anisync.android.R
import com.anisync.android.presentation.settings.components.ModelCard
import com.anisync.android.presentation.settings.components.ModelCardInfo
import com.anisync.android.presentation.settings.components.ModelMeter
import java.util.Locale

/** One speech model on the shared model card (Marmalade STT's ratings, Iris's theme). */
@Composable
fun SttEngineCard(
    row: SttEngineRow,
    ratingLanguage: String,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onUse: () -> Unit,
    onRemove: () -> Unit,
    onDiscard: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val e = row.engine
    val s = row.install
    val rating = EngineQuality.rating(e, ratingLanguage)
    val speed = row.speedTier?.let { ModelMeter(stringResource(Stt.string.engine_detail_speed), it.meterFill, 5, stringResource(speedWordRes(it))) }
    val quality = rating?.let { ModelMeter(stringResource(Stt.string.engine_detail_quality), it.stars, 5, stringResource(qualityWord(it.stars))) }
    val langs = EngineLanguages.of(e)
    val langText = if (langs.size == 1) languageName(langs.single()) else pluralStringResource(Stt.plurals.engine_languages_count, langs.size, langs.size)
    val installed = s is InstallState.Installed
    ModelCard(
        info = ModelCardInfo(
            name = e.displayName,
            summary = stringResource(e.description),
            facts = listOf(sizeText(e.sizeBytes), e.licenseId, langText).joinToString(" · "),
            speed = speed, quality = quality,
            recommended = row.recommended,
            inUse = row.selected && installed,
            installed = installed,
            progress = (s as? InstallState.Downloading)?.let { if (it.totalBytes > 0) it.bytesDone.toFloat() / it.totalBytes else 0f },
            busy = row.downloading,
            error = when (s) {
                is InstallState.Failed -> s.reason
                is InstallState.Corrupt -> stringResource(R.string.speech_state_corrupt)
                else -> null
            },
        ),
        onDownload = onDownload, onCancel = onCancel, onRemove = onRemove, onUse = onUse,
        downloadDescription = stringResource(R.string.speech_download), cancelDescription = stringResource(R.string.speech_cancel),
        removeDescription = stringResource(R.string.speech_remove), useDescription = stringResource(R.string.speech_use),
        modifier = modifier,
    )
}

internal fun sizeText(bytes: Long): String =
    if (bytes >= 1_000_000_000L) String.format(Locale.US, "%.1f GB", bytes / 1e9) else "${(bytes / 1_000_000L).coerceAtLeast(1)} MB"
