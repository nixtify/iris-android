package app.iris.ui.persona

import androidx.compose.animation.Crossfade
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.UnfoldMore
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.iris.agent.NoModel
import app.iris.persona.Address
import app.iris.persona.Persona
import app.iris.persona.PersonaLoss
import com.anisync.android.R
import com.anisync.android.presentation.components.SegmentedTabGroup
import com.anisync.android.presentation.settings.SettingsGroup
import com.anisync.android.presentation.settings.SettingsItem
import com.anisync.android.presentation.settings.SettingsScreenScaffold
import com.anisync.android.presentation.settings.SettingsSectionLabel
import com.anisync.android.presentation.settings.components.SettingsPickerSheet
import kotlinx.coroutines.launch

/**
 * Who speaks and how (docs/design/persona.md). The page is built from what the character brings along: no slider is known here by name,
 * so another character shows other sliders without new code.
 */
@Composable
fun PersonaScreen(onBackClick: () -> Unit, onOpenAi: () -> Unit, onOpenText: () -> Unit, modifier: Modifier = Modifier, viewModel: PersonaViewModel = hiltViewModel()) {
    val page by viewModel.state.collectAsStateWithLifecycle()
    // the way to the AI settings and back changes whether a character is heard
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onAction(PersonaAction.Refresh) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var choosing by rememberSaveable { mutableStateOf(false) }
    /** Whatever the user does next, "Undo" would now take that back as well. */
    fun act(action: PersonaAction) { snackbar.currentSnackbarData?.dismiss(); viewModel.onAction(action) }

    SettingsScreenScaffold(stringResource(R.string.persona_title), onBackClick, modifier, snackbar = snackbar) {
        when (val state = page) {
            PersonaPage.Loading -> {}
            PersonaPage.Unavailable -> PersonaNotice(Icons.Outlined.Info, stringResource(R.string.persona_unavailable))
            is PersonaUiState -> {
                val done = stringResource(R.string.persona_reset_done, state.persona.name)
                val undo = stringResource(R.string.local_undo)
                Notices(state, onOpenAi) { act(PersonaAction.LossSeen) }
                SettingsSectionLabel(stringResource(R.string.persona_section_character))
                SettingsGroup {
                    SettingsItem(state.persona.name, { choosing = true }, subtitle = stringResource(R.string.persona_built_in), leadingContent = { Initial(state.persona) },
                        trailingContent = { Icon(Icons.Outlined.UnfoldMore, stringResource(R.string.persona_switch), tint = MaterialTheme.colorScheme.onSurfaceVariant) })
                }
                Settings(state, ::act)
                Spacer(Modifier.height(8.dp))
                SettingsGroup {
                    SettingsItem(stringResource(R.string.persona_text), onOpenText, subtitle = stringResource(R.string.persona_text_desc), icon = Icons.Outlined.Description,
                        trailingContent = { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) })
                    val changed = changed(state)
                    SettingsItem(stringResource(R.string.persona_reset), icon = Icons.Outlined.RestartAlt, enabled = changed != null,
                        subtitle = changed ?: stringResource(R.string.persona_reset_nothing),
                        onClick = {
                            val before = state.setting
                            act(PersonaAction.Reset)
                            scope.launch { if (snackbar.showSnackbar(done, undo, duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) viewModel.onAction(PersonaAction.Restore(before)) }
                        })
                }
                SmallPrint(stringResource(R.string.persona_when))
                if (choosing) SettingsPickerSheet(
                    title = stringResource(R.string.persona_choose), items = state.personas.all, selected = state.persona,
                    itemLabel = { it.name }, itemSubtitle = { size(it) }, itemLeading = { Initial(it) },
                    onSelect = { choosing = false; act(PersonaAction.Choose(it)) }, onDismiss = { choosing = false },
                )
            }
        }
    }
}

/** What the user should know before the first slider: that nobody hears it now, or that an update took something away. */
@Composable
private fun Notices(state: PersonaUiState, onOpenAi: () -> Unit, onSeen: () -> Unit) {
    val silent = when (state.noModel) {
        null -> null
        NoModel.OFF -> R.string.persona_ai_off
        NoModel.SETUP -> R.string.persona_ai_setup
        NoModel.LUMO, NoModel.E2EE, NoModel.NO_TOOLS -> R.string.persona_ai_talks_only
    }
    if (silent != null) PersonaNotice(Icons.Outlined.CloudOff, stringResource(silent), stringResource(R.string.persona_ai_open), onOpenAi)
    if (state.lost.isNotEmpty()) PersonaNotice(Icons.Outlined.Info, state.lost.map { lossText(it, state.persona) }.joinToString("\n"), stringResource(android.R.string.ok), onSeen)
}

@Composable
private fun lossText(loss: PersonaLoss, now: Persona): String = when (loss.what) {
    PersonaLoss.What.CHARACTER -> stringResource(R.string.persona_lost_character, loss.name, now.name)
    PersonaLoss.What.DIAL -> stringResource(R.string.persona_lost_dial, loss.name)
    PersonaLoss.What.STEP -> stringResource(R.string.persona_lost_step, loss.name)
}

/** The sliders and the form of address; both belong to the character and fade over to the next one with it. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalAnimationApi::class)
@Composable
private fun Settings(state: PersonaUiState, act: (PersonaAction) -> Unit) =
    updateTransition(state, label = "character").Crossfade(animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(), contentKey = { it.persona.id }) { shown ->
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (shown.persona.dials.isNotEmpty()) {
                SettingsSectionLabel(stringResource(R.string.persona_section_dials))
                SettingsGroup {
                    shown.persona.dials.forEach { dial ->
                        DialItem(dial.label, dial.steps.map { DialStep(it.label, it.about, it.example) }, shown.step(dial), { act(PersonaAction.Turn(dial, it)) })
                    }
                }
            }
            SettingsSectionLabel(stringResource(R.string.persona_section_address))
            SegmentedTabGroup(Address.entries, shown.address, { act(PersonaAction.Speak(it)) }, { addressName(it) }, fillEqually = true)
        }
    }

@Composable
private fun addressName(address: Address): String = stringResource(when (address) { Address.INFORMAL -> R.string.persona_informal; Address.FORMAL -> R.string.persona_formal })

/** The first letter of the name in a shape; pictures of a character are not shown. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Initial(persona: Persona) = Box(
    Modifier.size(40.dp).background(MaterialTheme.colorScheme.primaryContainer, MaterialShapes.Cookie9Sided.toShape()).clearAndSetSemantics {},
    contentAlignment = Alignment.Center,
) { Text(persona.name.take(1), style = MaterialTheme.typography.titleMediumEmphasized, color = MaterialTheme.colorScheme.onPrimaryContainer) }

@Composable
private fun size(persona: Persona): String =
    if (persona.dials.isEmpty()) stringResource(R.string.persona_no_dials) else pluralStringResource(R.plurals.persona_dials, persona.dials.size, persona.dials.size)

/** What "Reset" would change: up to two things by name, more as a number, null when nothing would. */
@Composable
private fun changed(state: PersonaUiState): String? {
    val names = state.turned.map { it.label } + listOfNotNull(stringResource(R.string.persona_section_address).takeIf { state.addressChanged })
    return when (names.size) {
        0 -> null
        1 -> stringResource(R.string.persona_reset_one, names[0])
        2 -> stringResource(R.string.persona_reset_two, names[0], names[1])
        else -> stringResource(R.string.persona_reset_many, names.size)
    }
}
