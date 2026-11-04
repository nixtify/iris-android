package com.anisync.android.presentation.settings

import android.content.Context
import android.widget.Toast
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anisync.android.R
import com.anisync.android.data.AppIconManager
import com.anisync.android.data.AppLocale
import com.anisync.android.data.AppSettings
import com.anisync.android.data.CacheInventory
import com.anisync.android.data.CoverQuality
import com.anisync.android.data.NavBarStyle
import android.os.SystemClock
import com.anisync.android.presentation.components.alert.ToastManager
import com.anisync.android.presentation.components.alert.ToastType
import com.anisync.android.presentation.security.AppLockAuthenticator.isAppLockSupported
import com.anisync.android.ui.theme.FontAxisOverrides
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

private data class ThemePaletteState(
    val paletteId: String,
    val customColor: androidx.compose.ui.graphics.Color?,
    val style: com.materialkolor.PaletteStyle,
    val disableAvatarShapeProfile: Boolean
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val appSettings: AppSettings,
    private val cacheInventory: CacheInventory,
    private val appIconManager: AppIconManager,
    private val toastManager: ToastManager,
    @ApplicationContext private val context: Context
) : ViewModel() {

    val appIcon = appIconManager.current

    private val _cacheSize = MutableStateFlow("0 B")
    private val _isCacheCleared = MutableStateFlow(false)
    private val _isCacheLoading = MutableStateFlow(false)
    private val _isCacheClearing = MutableStateFlow(false)

    init {
        refreshCacheSize()
    }

    private val coreUiState: Flow<SettingsUiState> = combine(
        combine(
            appSettings.themeMode,
            appSettings.hapticEnabled,
            appSettings.appLocale,
            appSettings.avatarShape,
            appSettings.avatarBackgroundEnabled
        ) { theme, haptic, locale, avatarShape, bgEnabled ->
            SettingsUiState(
                themeMode = theme,
                hapticEnabled = haptic,
                appLocale = locale,
                avatarShape = avatarShape,
                avatarBackgroundEnabled = bgEnabled
            )
        },
        combine(
            appSettings.selectedPaletteId,
            appSettings.customSeedColor,
            appSettings.paletteStyle,
            appSettings.disableAvatarShapeProfile
        ) { paletteId, customColor, style, disableProfile ->
            ThemePaletteState(paletteId, customColor, style, disableProfile)
        },
        combine(
            appSettings.navBarStyle,
            appSettings.navBarShowLabels,
            appSettings.navBarCornerRadius
        ) { navStyle, navLabels, navRadius -> Triple(navStyle, navLabels, navRadius) },
        combine(
            _cacheSize,
            _isCacheCleared,
            _isCacheLoading,
            _isCacheClearing
        ) { size, cleared, loading, clearing -> listOf(size, cleared, loading, clearing) }
    ) { lookAndFeel, themePalette, nav, storage ->
        lookAndFeel.copy(
            selectedPaletteId = themePalette.paletteId,
            customSeedColor = themePalette.customColor,
            paletteStyle = themePalette.style,
            disableAvatarShapeProfile = themePalette.disableAvatarShapeProfile,
            navBarStyle = nav.first,
            navBarShowLabels = nav.second,
            navBarCornerRadius = nav.third,
            cacheSize = storage[0] as String,
            isCacheCleared = storage[1] as Boolean,
            isCacheLoading = storage[2] as Boolean,
            isCacheClearing = storage[3] as Boolean,
            isLoaded = true
        )
    }

    // Per-category font playground overrides. Its own flow because the main combine above is
    // already at the 5-argument limit of the typed combine() overload.
    private val fontPlaygroundFlow: Flow<FontPlaygroundUiState> =
        appSettings.typographyOverrides.map { FontPlaygroundUiState(it) }

    val uiState: StateFlow<SettingsUiState> = combine(
        coreUiState,
        fontPlaygroundFlow,
        appSettings.amoledEnabled,
        appSettings.appLockEnabled,
        appSettings.displaySize,
    ) { core, fontPlayground, amoled, appLock, displaySize ->
        core.copy(
            fontPlayground = fontPlayground,
            amoledEnabled = amoled,
            appLockEnabled = appLock,
            displaySize = displaySize
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        // The combine lands a frame or more after the first composition. Seeded with what Look and
        // feel draws, so that page does not build every swatch for the defaults and then again.
        initialValue = SettingsUiState(
            themeMode = appSettings.themeMode.value,
            amoledEnabled = appSettings.amoledEnabled.value,
            displaySize = appSettings.displaySize.value,
            navBarStyle = appSettings.navBarStyle.value,
            navBarShowLabels = appSettings.navBarShowLabels.value,
            navBarCornerRadius = appSettings.navBarCornerRadius.value,
            avatarShape = appSettings.avatarShape.value,
            avatarBackgroundEnabled = appSettings.avatarBackgroundEnabled.value,
            selectedPaletteId = appSettings.selectedPaletteId.value,
            customSeedColor = appSettings.customSeedColor.value,
            paletteStyle = appSettings.paletteStyle.value
        )
    )

    fun onAction(action: SettingsAction) {
        when (action) {
            is SettingsAction.SetThemeMode -> appSettings.setThemeMode(action.mode)
            is SettingsAction.SetAmoledEnabled -> appSettings.setAmoledEnabled(action.enabled)
            is SettingsAction.SetDisplaySize -> appSettings.setDisplaySize(action.size)
            is SettingsAction.SetHapticEnabled -> appSettings.setHapticEnabled(action.enabled)
            is SettingsAction.SetAppLockEnabled -> setAppLockEnabled(action.enabled)
            is SettingsAction.SetNavBarStyle -> appSettings.setNavBarStyle(action.style)
            is SettingsAction.SetAppIcon -> appIconManager.setIcon(action.icon)
            is SettingsAction.SetNavBarShowLabels -> appSettings.setNavBarShowLabels(action.show)
            is SettingsAction.SetNavBarCornerRadius -> appSettings.setNavBarCornerRadius(action.radius)
            is SettingsAction.SetAvatarShape -> appSettings.setAvatarShape(action.shape)
            is SettingsAction.SetAvatarBackgroundEnabled -> appSettings.setAvatarBackgroundEnabled(action.enabled)
            is SettingsAction.SetDisableAvatarShapeProfile -> appSettings.setDisableAvatarShapeProfile(action.disabled)
            is SettingsAction.SetAppLocale -> setAppLocale(action.locale)
            is SettingsAction.SetSelectedPalette -> appSettings.setSelectedPalette(action.paletteId)
            is SettingsAction.SetCustomSeedColor -> appSettings.setCustomSeedColor(action.color)
            is SettingsAction.SetPaletteStyle -> appSettings.setPaletteStyle(action.style)

            SettingsAction.RefreshCacheSize -> refreshCacheSize()
            SettingsAction.ClearCache -> clearCache()
            SettingsAction.ResetCacheCleared -> _isCacheCleared.value = false

            is SettingsAction.SetFontAxis -> appSettings.updateTypographyCategory(action.category) {
                it.withAxis(action.axis, action.value)
            }
            is SettingsAction.SetFontAxisAll -> appSettings.updateTypographyAll {
                it.withAxis(action.axis, action.value)
            }
            SettingsAction.ResetFontAxes -> appSettings.resetTypography()
        }
    }




    private fun setAppLocale(locale: AppLocale) {
        appSettings.setAppLocale(locale)
        val localeList = if (locale == AppLocale.SYSTEM) {
            LocaleListCompat.getEmptyLocaleList()
        } else {
            LocaleListCompat.forLanguageTags(locale.tag)
        }
        AppCompatDelegate.setApplicationLocales(localeList)
    }

    /**
     * Turns the app lock on/off. Refuses to enable it when the device has no usable screen lock —
     * without one there'd be no way to authenticate, which would lock the user out of their own app.
     */
    private fun setAppLockEnabled(enabled: Boolean) {
        if (enabled && !context.isAppLockSupported()) {
            Toast.makeText(context, R.string.app_lock_unavailable, Toast.LENGTH_LONG).show()
            return
        }
        appSettings.setAppLockEnabled(enabled)
    }


    private fun refreshCacheSize() {
        viewModelScope.launch {
            _isCacheLoading.value = true
            _cacheSize.value = calculateCacheSizeAsync()
            _isCacheLoading.value = false
        }
    }

    private fun clearCache() {
        viewModelScope.launch {
            _isCacheClearing.value = true
            try {
                cacheInventory.clearAll()
                _cacheSize.value = formatFileSize(cacheInventory.totalBytes())
                _isCacheCleared.value = true
                toastManager.showToast(ToastType.SUCCESS, R.string.settings_cache_cleared)
            } catch (e: Exception) {
                // Silently fail - cache might be in use
            } finally {
                _isCacheClearing.value = false
            }
        }
    }

    private suspend fun calculateCacheSizeAsync(): String =
        formatFileSize(cacheInventory.totalBytes())

    private fun formatFileSize(bytes: Long): String {
        return when {
            bytes < 1024 -> "$bytes B"
            bytes < 1024 * 1024 -> "${bytes / 1024} KB"
            bytes < 1024 * 1024 * 1024 -> "${bytes / (1024 * 1024)} MB"
            else -> String.format("%.1f GB", bytes / (1024.0 * 1024.0 * 1024.0))
        }
    }

}

/** Sets a single variable-font axis on a [FontAxisOverrides], keyed by [FontPlaygroundAxis]. */
private fun FontAxisOverrides.withAxis(axis: FontPlaygroundAxis, value: Float): FontAxisOverrides =
    when (axis) {
        FontPlaygroundAxis.WEIGHT -> copy(weight = value)
        FontPlaygroundAxis.WIDTH -> copy(width = value)
        FontPlaygroundAxis.OPTICAL_SIZE -> copy(opticalSize = value)
        FontPlaygroundAxis.SLANT -> copy(slant = value)
        FontPlaygroundAxis.ROUNDNESS -> copy(roundness = value)
    }
