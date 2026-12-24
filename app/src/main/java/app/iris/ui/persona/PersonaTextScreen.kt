package app.iris.ui.persona

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.iris.ui.serviceName
import com.anisync.android.R
import com.anisync.android.presentation.settings.SettingsBlock
import com.anisync.android.presentation.settings.SettingsGroup
import com.anisync.android.presentation.settings.SettingsScreenScaffold
import com.anisync.android.presentation.settings.settingsLook

/** What of the character goes to the model, part by part and in the order in which it is sent. For reading and copying, not for changing. */
@Composable
fun PersonaTextScreen(onBackClick: () -> Unit, modifier: Modifier = Modifier, viewModel: PersonaViewModel = hiltViewModel()) {
    val page by viewModel.state.collectAsStateWithLifecycle()
    val state = page as? PersonaUiState
    SettingsScreenScaffold(
        stringResource(R.string.persona_text), onBackClick, modifier, partOf = settingsLook("persona"),
        description = if (state == null || state.noModel != null) stringResource(R.string.persona_text_desc) else stringResource(R.string.persona_text_to, serviceName(state.provider)),
    ) {
        if (page == PersonaPage.Unavailable) PersonaNotice(Icons.Outlined.Info, stringResource(R.string.persona_unavailable))
        if (state != null) {
            SelectionContainer {
                SettingsGroup {
                    Part(state.persona.name, state.persona.text)
                    state.persona.dials.forEach { dial ->
                        val step = dial.steps[state.step(dial)]
                        // a step without a text sends nothing
                        if (step.text.isNotEmpty()) Part(stringResource(R.string.persona_text_step, dial.label, step.label), step.text)
                    }
                    Part(stringResource(R.string.persona_section_address), state.personas.addresses.getValue(state.address))
                }
            }
            SmallPrint(stringResource(R.string.persona_text_rules, state.persona.tokensMax))
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Part(title: String, text: String) = SettingsBlock(contentPadding = PaddingValues(16.dp)) {
    Text(title, style = MaterialTheme.typography.titleSmallEmphasized, color = MaterialTheme.colorScheme.primary)
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
}
