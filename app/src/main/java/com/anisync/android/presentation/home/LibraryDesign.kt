@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.anisync.android.presentation.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.iris.local.EntryKind
import com.anisync.android.R
import com.anisync.android.presentation.components.orion.orionTonal
import kotlin.math.roundToInt

/** The lengths the quick timer offers, in minutes. Anything else is set with the add button. */
private val QuickMinutes = listOf(1, 3, 5, 10, 15, 30, 60)

/** A timer in two touches: the slider picks one of the usual lengths, the button starts it. Moving the slider starts nothing. */
@Composable
internal fun TimerLaunchPad(modifier: Modifier = Modifier, onStart: (Int) -> Unit) {
    var index by rememberSaveable { mutableIntStateOf(QuickMinutes.indexOf(5)) }
    val minutes = QuickMinutes[index]
    val haptic = LocalHapticFeedback.current
    // The page's own accent, so the card belongs to the hero above it.
    val tone = orionTonal(heroLook(EntryKind.TIMER).first)
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = tone.first,
        contentColor = tone.second,
        modifier = modifier.fillMaxWidth().testTag("timer-launch-pad"),
    ) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.local_timer_minutes, minutes),
                    style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"),
                    maxLines = 1, modifier = Modifier.weight(1f),
                )
                FilledIconButton(
                    onClick = { onStart(minutes) },
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.size(IconButtonDefaults.mediumContainerSize()).testTag("timer-quick-start"),
                ) {
                    Icon(Icons.Outlined.PlayArrow, pluralStringResource(R.plurals.timer_start_duration, minutes, minutes), Modifier.size(IconButtonDefaults.mediumIconSize))
                }
            }
            Slider(
                value = index.toFloat(),
                onValueChange = {
                    val next = it.roundToInt().coerceIn(QuickMinutes.indices)
                    if (next != index) { index = next; haptic.performHapticFeedback(HapticFeedbackType.SegmentTick) }
                },
                valueRange = 0f..QuickMinutes.lastIndex.toFloat(),
                steps = QuickMinutes.size - 2,
                modifier = Modifier.fillMaxWidth().testTag("timer-duration-slider"),
            )
        }
    }
}
