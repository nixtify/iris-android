package com.anisync.android.presentation.settings.ai

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import app.iris.agent.Thinking
import com.anisync.android.R
import com.anisync.android.presentation.settings.SettingsBlock
import com.anisync.android.presentation.settings.SettingsItem

/** How much the assistant's model thinks; nothing for one that cannot. Below it, why it is off when the model does not have the level set before. */
@Composable
internal fun ThinkingItem(state: AiProviderUiState, onClick: () -> Unit) {
    if (state.thinkingChoices.isEmpty()) return
    SettingsItem(icon = Icons.Outlined.Psychology, title = stringResource(R.string.ai_thinking), subtitle = thinkingName(state.thinking), onClick = onClick)
    if (state.lostLevel.isNotEmpty()) SettingsBlock {
        Text(stringResource(R.string.ai_thinking_lost, thinkingName(state.lostLevel)), Modifier.testTag("thinking-lost").semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A setting of [Thinking], or a level of Venice's as a person reads it. */
@Composable
internal fun thinkingName(value: String): String = when (value) {
    Thinking.AUTO -> stringResource(R.string.ai_thinking_auto)
    Thinking.ON -> stringResource(R.string.ai_thinking_on)
    Thinking.OFF, "none" -> stringResource(R.string.venice_reasoning_off)
    "minimal" -> stringResource(R.string.venice_effort_minimal)
    "low" -> stringResource(R.string.venice_effort_low)
    "medium" -> stringResource(R.string.venice_effort_medium)
    "high" -> stringResource(R.string.venice_effort_high)
    "xhigh" -> stringResource(R.string.venice_effort_xhigh)
    "max" -> stringResource(R.string.venice_effort_max)
    else -> value
}
