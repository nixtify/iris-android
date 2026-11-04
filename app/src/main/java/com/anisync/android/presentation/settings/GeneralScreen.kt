package com.anisync.android.presentation.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.anisync.android.R
import com.anisync.android.data.AppLocale
import com.anisync.android.data.WhatsNewItem
import com.anisync.android.presentation.components.LocalWhatsNew
import com.anisync.android.presentation.components.WhatsNewPill
import com.anisync.android.presentation.components.rememberActiveWhatsNew
import com.anisync.android.presentation.settings.components.InfoNotice
import com.anisync.android.data.StartScreen
import com.anisync.android.data.StreamingService
import com.anisync.android.presentation.components.AppModalBottomSheet
import com.anisync.android.presentation.settings.components.SettingsPickerSheet
import com.anisync.android.presentation.util.LocalAppSettings

/**
 * Settings that change how the app behaves rather than how it looks: where it opens, the lock,
 * tab gestures, haptics, language, and which streaming service links point to.
 */
@Composable
fun GeneralScreen(
    onBackClick: () -> Unit,
    onNavigateToLanguage: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    SettingsScreenScaffold(
        title = stringResource(R.string.settings_general),
        onBackClick = onBackClick,
        modifier = modifier
    ) {
        SettingsSectionLabel(stringResource(R.string.settings_section_security))
        SettingsGroup {
            // The toggle is refused in the ViewModel when no screen lock is set up.
            SwitchSettingsItem(
                icon = Icons.Default.Lock,
                title = stringResource(R.string.settings_app_lock),
                subtitle = stringResource(R.string.settings_app_lock_desc),
                checked = uiState.appLockEnabled,
                onCheckedChange = { viewModel.onAction(SettingsAction.SetAppLockEnabled(it)) }
            )
        }

        SettingsSectionLabel(stringResource(R.string.settings_section_tabs_touch))
        SettingsGroup {
            SwitchSettingsItem(
                icon = Icons.Default.Vibration,
                title = stringResource(R.string.setting_haptic_feedback),
                checked = uiState.hapticEnabled,
                onCheckedChange = { viewModel.onAction(SettingsAction.SetHapticEnabled(it)) }
            )
        }

        SettingsSectionLabel(stringResource(R.string.settings_section_language))
        SettingsGroup {
            SelectionSettingsItem(
                icon = Icons.Default.Translate,
                title = stringResource(R.string.settings_app_language),
                currentValue = if (uiState.appLocale == AppLocale.SYSTEM) {
                    stringResource(R.string.language_system_default)
                } else {
                    uiState.appLocale.displayName
                },
                onClick = onNavigateToLanguage,
                showArrow = true
            )
        }

    }
}

