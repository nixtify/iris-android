package com.anisync.android.presentation.settings

import androidx.compose.ui.graphics.Color
import com.anisync.android.data.AppIcon
import com.anisync.android.data.AppLocale
import com.anisync.android.data.AvatarShape
import com.anisync.android.data.CoverQuality
import com.anisync.android.data.DisplaySize
import com.anisync.android.data.NavBarStyle
import com.anisync.android.data.StartScreen
import com.anisync.android.data.StreamingService
import com.anisync.android.data.ThemeMode
import com.anisync.android.data.TitleLanguage
import com.anisync.android.ui.theme.TypeCategory
import com.anisync.android.ui.theme.TypographyOverrides
import com.materialkolor.PaletteStyle

sealed interface SettingsAction {
    data class SetThemeMode(val mode: ThemeMode) : SettingsAction
    data class SetAmoledEnabled(val enabled: Boolean) : SettingsAction
    data class SetDisplaySize(val size: DisplaySize) : SettingsAction
    data class SetHapticEnabled(val enabled: Boolean) : SettingsAction
    data class SetAppLockEnabled(val enabled: Boolean) : SettingsAction
    data class SetNavBarStyle(val style: NavBarStyle) : SettingsAction
    data class SetAppIcon(val icon: AppIcon) : SettingsAction
    data class SetNavBarShowLabels(val show: Boolean) : SettingsAction
    data class SetNavBarDoubleTapSearch(val enabled: Boolean) : SettingsAction
    data class SetNavBarCornerRadius(val radius: Float) : SettingsAction
    data class SetAvatarShape(val shape: AvatarShape) : SettingsAction
    data class SetAvatarBackgroundEnabled(val enabled: Boolean) : SettingsAction
    data class SetDisableAvatarShapeProfile(val disabled: Boolean) : SettingsAction
    data class SetAppLocale(val locale: AppLocale) : SettingsAction
    data class SetSelectedPalette(val paletteId: String) : SettingsAction
    data class SetCustomSeedColor(val color: Color?) : SettingsAction
    data class SetPaletteStyle(val style: PaletteStyle) : SettingsAction

    // Update operations (delegated to UpdateManager via ViewModel)
    
    data object RefreshCacheSize : SettingsAction
    data object ClearCache : SettingsAction
    data object ResetCacheCleared : SettingsAction

    /** Pins the request budget the gate believes it has, or null to use the real one. */

    // Font playground (developer screen) — live per-category variable-font axis controls.
    data class SetFontAxis(
        val category: TypeCategory,
        val axis: FontPlaygroundAxis,
        val value: Float,
    ) : SettingsAction

    /** "All" shortcut — write one axis value into every category at once. */
    data class SetFontAxisAll(val axis: FontPlaygroundAxis, val value: Float) : SettingsAction

    data object ResetFontAxes : SettingsAction
}

/** The five Google Sans Flex axes exposed by the developer font playground. */
enum class FontPlaygroundAxis {
    WEIGHT,
    WIDTH,
    OPTICAL_SIZE,
    SLANT,
    ROUNDNESS,
}

/**
 * UI state for the developer font playground: the per-category axis overrides. The selected
 * category is screen-local UI state, so it is not held here.
 */
data class FontPlaygroundUiState(
    val overrides: TypographyOverrides = TypographyOverrides.None,
)

data class SettingsUiState(
    val isLoaded: Boolean = false,

    // Look & Feel
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val amoledEnabled: Boolean = false,
    val displaySize: DisplaySize = DisplaySize.DEFAULT,
    val titleLanguage: TitleLanguage = TitleLanguage.ROMAJI,
    val coverQuality: CoverQuality = CoverQuality.LARGE,
    val hapticEnabled: Boolean = true,
    val scoreOnComplete: Boolean = true,
    val appLockEnabled: Boolean = false,
    val navBarStyle: NavBarStyle = NavBarStyle.ANCHORED,
    val navBarShowLabels: Boolean = true,
    val navBarDoubleTapSearch: Boolean = true,
    val navBarCornerRadius: Float = 28f,
    val avatarShape: AvatarShape = AvatarShape.CLOVER_8_LEAF,
    val avatarBackgroundEnabled: Boolean = true,
    val disableAvatarShapeProfile: Boolean = false,
    val respectUserProfileColors: Boolean = false,
    val mediaArtworkTheming: Boolean = true,
    val showAdultContent: Boolean = false,
    val preferredStreamingService: StreamingService = StreamingService.CRUNCHYROLL,
    
    // Language
    val appLocale: AppLocale = AppLocale.SYSTEM,
    
    // Theme Palette
    val selectedPaletteId: String = "default",
    val customSeedColor: Color? = null,
    val paletteStyle: PaletteStyle = PaletteStyle.TonalSpot,
    
    // Notifications

    // Storage
    val cacheSize: String = "0 B",
    val isCacheCleared: Boolean = false,
    val isCacheLoading: Boolean = false,
    val isCacheClearing: Boolean = false,
    
    // Profile
    
    // Updates

    // Font playground (developer screen)
    val fontPlayground: FontPlaygroundUiState = FontPlaygroundUiState()
)
