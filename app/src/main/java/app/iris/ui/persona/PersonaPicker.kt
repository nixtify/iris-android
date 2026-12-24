package app.iris.ui.persona

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.iris.persona.ImportedPersonas
import app.iris.persona.Persona
import com.anisync.android.R
import com.anisync.android.presentation.settings.RadioSettingsItem
import com.anisync.android.presentation.settings.SettingsGroup
import com.anisync.android.presentation.settings.SettingsItem
import com.anisync.android.presentation.settings.components.IrisDialog
import com.anisync.android.presentation.settings.components.SettingsSheet
import com.anisync.android.presentation.settings.components.SwipeToDelete
import kotlinx.coroutines.launch

/** An imported character the user may delete: its id and its name. */
private data class Imported(val id: String, val name: String)

/** Who can speak, the imported ones to delete by a swipe, and the way to bring another one along. */
@Composable
internal fun PersonaPicker(
    state: PersonaUiState, onChoose: (Persona) -> Unit, onDelete: (String) -> Unit, onImport: (PersonaImportAction) -> Unit, onCopyTemplate: () -> Unit, onDismiss: () -> Unit,
) {
    var asked by remember { mutableStateOf<Imported?>(null) }
    // a swiped row is gone for good, so a no brings it back as a new one
    var kept by remember { mutableIntStateOf(0) }
    var importing by remember { mutableStateOf(false) }

    if (importing) return ImportSheet(onImport) { importing = false }
    SettingsSheet(stringResource(R.string.persona_choose), onDismiss) {
        SettingsGroup(Modifier.padding(horizontal = 16.dp).selectableGroup()) {
            state.personas.all.forEach { persona ->
                val imported = Imported(persona.id, persona.name).takeIf { persona.imported }
                Deletable(imported, kept, { asked = it }) {
                    RadioSettingsItem(persona.name, persona == state.persona, { onChoose(persona) }, it, subtitle = personaSize(persona), leadingContent = { Initial(persona.name) })
                }
            }
            state.personas.broken.forEach { broken ->
                Deletable(Imported(broken.stored.id, broken.stored.name), kept, { asked = it }) {
                    RadioSettingsItem(broken.stored.name, false, {}, it, subtitle = stringResource(R.string.persona_broken), enabled = false, leadingContent = { Initial(broken.stored.name) })
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        SettingsGroup(Modifier.padding(horizontal = 16.dp)) {
            val count = state.personas.all.count { it.imported } + state.personas.broken.size
            SettingsItem(
                stringResource(R.string.persona_import), { importing = true }, icon = Icons.Outlined.FileDownload,
                subtitle = if (count < ImportedPersonas.MAX) stringResource(R.string.persona_import_desc) else stringResource(R.string.persona_import_count, count, ImportedPersonas.MAX),
            )
            SettingsItem(stringResource(R.string.persona_template), onCopyTemplate, subtitle = stringResource(R.string.persona_template_desc), icon = Icons.Outlined.ContentCopy)
        }
    }
    asked?.let { character ->
        val speaks = character.id == state.persona.id || character.id == state.broken?.stored?.id
        IrisDialog(
            title = stringResource(R.string.persona_delete_title, character.name), confirmLabel = stringResource(R.string.persona_delete), cancelLabel = stringResource(R.string.persona_import_cancel),
            confirmEnabled = true, onConfirm = { asked = null; onDelete(character.id) }, onDismiss = { asked = null; kept++ },
        ) {
            Text(if (speaks) stringResource(R.string.persona_delete_speaks, state.personas.standard.name) else stringResource(R.string.persona_delete_desc), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** [row] to swipe away when it is an [imported] one; TalkBack has an action for it instead. */
@Composable
private fun Deletable(imported: Imported?, kept: Int, onAsk: (Imported) -> Unit, row: @Composable (Modifier) -> Unit) {
    if (imported == null) return row(Modifier)
    val delete = CustomAccessibilityAction(stringResource(R.string.persona_delete)) { onAsk(imported); true }
    SwipeToDelete(imported.id to kept, { onAsk(imported) }) { row(Modifier.semantics { customActions = listOf(delete) }) }
}

/** Where the text of a character comes from: a file or the clipboard. Never the network. */
@Composable
private fun ImportSheet(onImport: (PersonaImportAction) -> Unit, onDismiss: () -> Unit) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    // the files have no type of their own that Android would know
    val file = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { chosen -> if (chosen != null) onImport(PersonaImportAction.Open(chosen)) }
    SettingsSheet(stringResource(R.string.persona_import_title), onDismiss) {
        SettingsGroup(Modifier.padding(horizontal = 16.dp)) {
            SettingsItem(stringResource(R.string.persona_import_file), { file.launch(arrayOf("*/*")) }, subtitle = stringResource(R.string.persona_import_file_desc), icon = Icons.Outlined.Description)
            SettingsItem(stringResource(R.string.persona_import_paste), {
                scope.launch { onImport(PersonaImportAction.Paste(clipboard.getClipEntry()?.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString())) }
            }, subtitle = stringResource(R.string.persona_import_paste_desc), icon = Icons.Outlined.ContentPaste)
        }
    }
}

/** The first letter of the name in a shape; pictures of a character are not shown. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun Initial(name: String) = Box(
    Modifier.size(40.dp).background(MaterialTheme.colorScheme.primaryContainer, MaterialShapes.Cookie9Sided.toShape()).clearAndSetSemantics {},
    contentAlignment = Alignment.Center,
) { Text(name.take(1), style = MaterialTheme.typography.titleMediumEmphasized, color = MaterialTheme.colorScheme.onPrimaryContainer) }

@Composable
private fun personaSize(persona: Persona): String = when {
    persona.dials.isEmpty() -> stringResource(if (persona.imported) R.string.persona_no_dials_imported else R.string.persona_no_dials)
    else -> pluralStringResource(if (persona.imported) R.plurals.persona_dials_imported else R.plurals.persona_dials, persona.dials.size, persona.dials.size)
}
