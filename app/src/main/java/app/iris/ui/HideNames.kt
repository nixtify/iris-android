package app.iris.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.PersonOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.app.ActivityCompat
import com.anisync.android.R
import com.anisync.android.presentation.settings.SettingsGroup
import com.anisync.android.presentation.settings.SettingsItem
import com.anisync.android.presentation.settings.SettingsSectionLabel
import com.anisync.android.presentation.settings.SwitchSettingsItem
import com.anisync.android.presentation.settings.ai.AiProviderUiState
import com.anisync.android.presentation.settings.ai.AiProviderViewModel
import com.anisync.android.presentation.settings.ai.Note

/**
 * Whether the model reads placeholders in place of names, and what still goes out as it is. Turning it on asks for the contacts, because
 * without them Iris does not know the names; as long as they are missing, a row says so.
 */
@Composable
internal fun HideNames(state: AiProviderUiState, viewModel: AiProviderViewModel) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    fun mayExplain() = activity != null && ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.READ_CONTACTS)
    // only the row leads on to Android's settings; the switch alone never leaves the page
    var fromRow by remember { mutableStateOf(false) }
    var explained by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        viewModel.resume()
        // Android answered by itself, without a question: it no longer asks for this app, and only the settings are left
        if (!granted && fromRow && !explained && !mayExplain())
            runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
    fun request(row: Boolean) { fromRow = row; explained = mayExplain(); ask.launch(Manifest.permission.READ_CONTACTS) }

    SettingsSectionLabel(stringResource(R.string.ai_section_privacy))
    SettingsGroup {
        SwitchSettingsItem(
            icon = Icons.Outlined.PersonOff, title = stringResource(R.string.ai_hide_names), subtitle = stringResource(R.string.ai_hide_names_desc),
            checked = state.hideNames,
            onCheckedChange = { on -> viewModel.setHideNames(on); if (on && !state.contactsReadable) request(row = false) },
        )
        if (state.hideNames && !state.contactsReadable)
            SettingsItem(icon = Icons.Outlined.Contacts, title = stringResource(R.string.ai_hide_names_no_contacts), subtitle = stringResource(R.string.ai_hide_names_no_contacts_desc), onClick = { request(row = true) })
    }
    Note(stringResource(R.string.ai_hide_names_limits))
}
