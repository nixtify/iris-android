package app.iris.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.iris.agent.AgentSettings.Mode
import app.iris.agent.AiMode
import com.anisync.android.R
import com.anisync.android.presentation.settings.RadioSettingsItem

/** Who answers: the four modes, one of them chosen, each with a sentence on what happens. */
@Composable
fun AiModeChoice(chosen: Mode, onChoose: (Mode) -> Unit, modifier: Modifier = Modifier, containerColor: Color = MaterialTheme.colorScheme.surfaceContainer) {
    Column(modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        AiMode.choices.forEach { mode ->
            val name = modeText(mode)
            RadioSettingsItem(
                title = stringResource(name.title), subtitle = stringResource(name.sentence), selected = mode == chosen, onClick = { onChoose(mode) },
                modifier = Modifier.semantics { role = Role.RadioButton; selected = mode == chosen }, containerColor = containerColor,
            )
        }
    }
}

/** The mode as the question before anything goes online names it; the four appear when the user wants another one. */
@Composable
internal fun AiModeInQuestion(mode: Mode, onChoose: (Mode) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    if (open) return AiModeChoice(mode, onChoose, Modifier.clip(MaterialTheme.shapes.extraLarge), MaterialTheme.colorScheme.surfaceContainerHighest)
    val name = modeText(mode)
    Column {
        Text(stringResource(R.string.ai_consent_mode, stringResource(name.title), stringResource(name.sentence)), style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = { open = true }) { Text(stringResource(R.string.ai_consent_mode_change)) }
    }
}

private class ModeText(val title: Int, val sentence: Int)

private fun modeText(mode: Mode): ModeText = when (mode) {
    Mode.MOSTLY_AI -> ModeText(R.string.ai_mode_mostly_ai, R.string.ai_mode_mostly_ai_desc)
    Mode.AI_FIRST -> ModeText(R.string.ai_mode_ai_first, R.string.ai_mode_ai_first_desc)
    Mode.BALANCED -> ModeText(R.string.ai_mode_balanced, R.string.ai_mode_balanced_desc)
    // the switched-off online AI is no mode to choose
    Mode.ONLY_AI, Mode.LOCAL -> ModeText(R.string.ai_mode_only_ai, R.string.ai_mode_only_ai_desc)
}
