package com.anisync.android.presentation.settings.favorites

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.iris.undo.UndoBar
import com.anisync.android.R
import com.anisync.android.presentation.settings.components.IrisDialog
import com.anisync.android.presentation.settings.components.IrisTextField
import com.anisync.android.presentation.settings.SettingsGroup
import com.anisync.android.presentation.settings.SettingsItem
import com.anisync.android.presentation.settings.SettingsScreenScaffold
import com.anisync.android.presentation.settings.SettingsSectionLabel
import org.stypox.dicio.iris.shortcuts.UserActionType

/** Favorites: say a phrase, Iris opens your app or website. Add, see and remove them here. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavoritesScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: FavoritesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var sheet by rememberSaveable { mutableStateOf(false) }

    val bar = remember { SnackbarHostState() }
    UndoBar(state.deleted, bar, viewModel::undo, viewModel::undoIsOver)

    SettingsScreenScaffold(title = stringResource(R.string.fav_title), onBackClick = onBackClick, modifier = modifier, bar = bar) {
        SettingsSectionLabel(stringResource(R.string.fav_section))
        SettingsGroup {
            if (state.actions.isEmpty()) {
                SettingsItem(
                    icon = Icons.Outlined.Star,
                    title = stringResource(R.string.fav_empty),
                    subtitle = stringResource(R.string.fav_empty_desc),
                    onClick = {}, enabled = false,
                )
            }
            state.actions.forEach { a ->
                com.anisync.android.presentation.settings.components.SwipeToDelete(a.id, onDelete = { viewModel.remove(a.id) }) { SettingsItem(
                    icon = if (a.type == UserActionType.OPEN_URL) Icons.Outlined.Language else Icons.Outlined.Apps,
                    title = a.name,
                    subtitle = "“" + a.aliases.first() + "” · " + a.target,
                    onClick = {},
                    trailingContent = { IconButton(onClick = { viewModel.remove(a.id) }) { Icon(Icons.Outlined.Delete, stringResource(R.string.memory_delete_entry, a.name)) } },
                ) }
            }
            SettingsItem(
                icon = Icons.Outlined.Add,
                title = stringResource(R.string.fav_add),
                onClick = { viewModel.clearError(); sheet = true },
            )
        }
    }

    if (sheet) {
        var name by rememberSaveable { mutableStateOf("") }
        var phrase by rememberSaveable { mutableStateOf("") }
        var isUrl by rememberSaveable { mutableStateOf(false) }
        var url by rememberSaveable { mutableStateOf("") }
        var pkg by rememberSaveable { mutableStateOf("") }
        var confirm by rememberSaveable { mutableStateOf(true) }
        IrisDialog(
            title = stringResource(R.string.fav_add),
            confirmLabel = stringResource(R.string.voice_profile_save),
            cancelLabel = stringResource(android.R.string.cancel),
            confirmEnabled = name.isNotBlank() && phrase.isNotBlank() && (if (isUrl) url.isNotBlank() else pkg.isNotBlank()),
            onConfirm = {
                val ok = if (isUrl) viewModel.addUrl(name, phrase, url, confirm) else viewModel.addApp(name, phrase, pkg, confirm)
                if (ok) sheet = false
            },
            onDismiss = { sheet = false },
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !isUrl, onClick = { isUrl = false }, label = { Text(stringResource(R.string.fav_type_app)) })
                FilterChip(selected = isUrl, onClick = { isUrl = true }, label = { Text(stringResource(R.string.fav_type_url)) })
            }
            if (isUrl) IrisTextField(url, { url = it }, stringResource(R.string.fav_url))
            else AppPickerField(state.apps, pkg, stringResource(R.string.fav_pick_app), { label, p -> pkg = p; if (name.isBlank()) name = label })
            IrisTextField(name, { name = it.take(80) }, stringResource(R.string.fav_name))
            IrisTextField(phrase, { phrase = it.take(120) }, stringResource(R.string.fav_phrase))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.fav_confirm), modifier = Modifier.weight(1f))
                Switch(checked = confirm, onCheckedChange = { confirm = it })
            }
            if (state.saveFailed) Text(stringResource(R.string.fav_error), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
    }
}
