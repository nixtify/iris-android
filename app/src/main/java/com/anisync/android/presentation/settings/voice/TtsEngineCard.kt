package com.anisync.android.presentation.settings.voice

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.marmalade.tts.install.InstallState
import app.marmalade.tts.install.QualityGrade
import app.marmalade.tts.install.SpeedTier
import com.anisync.android.R
import com.anisync.android.presentation.settings.components.ModelCard
import com.anisync.android.presentation.settings.components.ModelCardInfo
import com.anisync.android.presentation.settings.components.ModelMeter
import com.anisync.android.presentation.settings.speech.languageName
import com.anisync.android.presentation.settings.speech.sizeText

/** One voice engine on the same model card as the speech models. */
@Composable
fun TtsEngineCard(
    row: VoiceEngineRow,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onRemove: () -> Unit,
    onDiscard: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val e = row.engine
    val s = row.install
    val installed = s is InstallState.Installed
    ModelCard(
        info = ModelCardInfo(
            name = e.displayName,
            summary = "",
            facts = listOf(sizeText(e.downloadSizeBytes), e.languageCodes.map { languageName(it) }.distinct().joinToString(", ")).joinToString(" · "),
            speed = ModelMeter(stringResource(app.marmalade.stt.R.string.engine_detail_speed), e.speedTier.meterFill, 4, speedWord(e.speedTier)),
            quality = ModelMeter(stringResource(app.marmalade.stt.R.string.engine_detail_quality), e.quality.meterFill, 4, qualityWord(e.quality)),
            recommended = e.isRecommended,
            inUse = false,
            installed = installed,
            progress = (s as? InstallState.Downloading)?.let { if (it.totalBytes > 0) it.bytesFetched.toFloat() / it.totalBytes else 0f },
            busy = row.downloading || s is InstallState.Extracting,
            error = (s as? InstallState.Failed)?.reason,
        ),
        onDownload = onDownload, onCancel = onCancel, onRemove = onRemove, onUse = null,
        downloadDescription = stringResource(R.string.speech_download), cancelDescription = stringResource(R.string.speech_cancel),
        removeDescription = stringResource(R.string.speech_remove), useDescription = stringResource(R.string.speech_use),
        modifier = modifier,
    )
}

@Composable
private fun speedWord(t: SpeedTier) = stringResource(
    when (t) {
        SpeedTier.FASTEST -> R.string.voice_speed_fastest
        SpeedTier.FAST -> R.string.voice_speed_fast
        SpeedTier.MODERATE -> R.string.voice_speed_moderate
        SpeedTier.HEAVY -> R.string.voice_speed_heavy
    }
)

@Composable
private fun qualityWord(q: QualityGrade) = stringResource(
    when (q) {
        QualityGrade.EXCELLENT -> R.string.voice_quality_excellent
        QualityGrade.GOOD -> R.string.voice_quality_good
        QualityGrade.BASIC -> R.string.voice_quality_basic
        else -> R.string.voice_quality_experimental
    }
)
