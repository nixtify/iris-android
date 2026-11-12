package com.anisync.android.data

import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.DrawableRes
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.anisync.android.BuildConfig
import com.anisync.android.R
import com.anisync.android.data.AppSettings.Companion.MAX_GRID_COLUMNS
import com.anisync.android.data.AppSettings.Companion.MIN_GRID_COLUMNS
import com.anisync.android.ui.theme.AppPaletteStyles
import com.anisync.android.ui.theme.FontAxisOverrides
import com.anisync.android.ui.theme.TypeCategory
import com.anisync.android.ui.theme.TypographyOverrides
import com.materialkolor.PaletteStyle
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.collections.List
import kotlin.collections.Set
import kotlin.collections.emptyList
import kotlin.collections.emptySet
import kotlin.collections.filter
import kotlin.collections.getOrElse
import kotlin.collections.joinToString
import kotlin.text.getOrElse
import kotlin.text.ifBlank
import kotlin.text.isNotEmpty
import kotlin.text.orEmpty
import kotlin.text.split

/**
 * Theme mode options for the app.
 */
enum class ThemeMode {
    LIGHT,
    DARK,
    SYSTEM
}

/** Maps a [ThemeMode] to the matching AppCompat night-mode constant. */
fun ThemeMode.toNightMode(): Int = when (this) {
    ThemeMode.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
    ThemeMode.DARK -> AppCompatDelegate.MODE_NIGHT_YES
    ThemeMode.SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
}

/**
 * Visual style of the bottom navigation bar.
 *
 *  - [ANCHORED]: bar pinned to the bottom edge with rounded top corners.
 *  - [FLOATING]: pill-shaped bar detached from the edges with margins.
 */
enum class NavBarStyle {
    ANCHORED,
    FLOATING
}

/**
 * Centralized app settings manager using SharedPreferences.
 * Provides reactive StateFlows for all settings to enable UI updates.
 */
@Singleton
class AppSettings @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // Coroutine scope for widget updates
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // Theme setting
    private val _themeMode = MutableStateFlow(
        ThemeMode.entries.getOrElse(prefs.getInt(KEY_THEME_MODE, ThemeMode.SYSTEM.ordinal)) { ThemeMode.SYSTEM }
    )
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    // AMOLED ("pure black") dark theme. Only takes effect while the dark theme is active; it forces
    // background/surface to true black to save power on OLED panels. Device-local; default off.
    private val _amoledEnabled = MutableStateFlow(prefs.getBoolean(KEY_AMOLED_ENABLED, false))
    val amoledEnabled: StateFlow<Boolean> = _amoledEnabled.asStateFlow()

    // Display size, multiplied into the density the whole app composes with. Device-local.
    private val _displaySize = MutableStateFlow(
        runCatching { DisplaySize.valueOf(prefs.getString(KEY_DISPLAY_SIZE, null) ?: DisplaySize.DEFAULT.name) }
            .getOrDefault(DisplaySize.DEFAULT)
    )
    val displaySize: StateFlow<DisplaySize> = _displaySize.asStateFlow()

    // Avatar shape setting
    private val _avatarShape = MutableStateFlow(readAvatarShape())
    val avatarShape: StateFlow<AvatarShape> = _avatarShape.asStateFlow()

    private fun readAvatarShape(): AvatarShape {
        val name = runCatching { prefs.getString(KEY_AVATAR_SHAPE, null) }.getOrNull()
        // Legacy: the 8-leaf clover used to be stored as "CLOVER"; map it forward.
        if (name == "CLOVER") return AvatarShape.CLOVER_8_LEAF
        return runCatching { AvatarShape.valueOf(name ?: AvatarShape.CLOVER_8_LEAF.name) }
            .getOrDefault(AvatarShape.CLOVER_8_LEAF)
    }

    // Avatar background enabled setting
    private val _avatarBackgroundEnabled = MutableStateFlow(prefs.getBoolean(KEY_AVATAR_BACKGROUND_ENABLED, true))
    val avatarBackgroundEnabled: StateFlow<Boolean> = _avatarBackgroundEnabled.asStateFlow()

    // Disable avatar shape for own profile setting
    private val _disableAvatarShapeProfile = MutableStateFlow(prefs.getBoolean(KEY_DISABLE_AVATAR_SHAPE_PROFILE, false))
    val disableAvatarShapeProfile: StateFlow<Boolean> = _disableAvatarShapeProfile.asStateFlow()

    // Haptic feedback setting
    private val _hapticEnabled = MutableStateFlow(prefs.getBoolean(KEY_HAPTIC_ENABLED, true))
    val hapticEnabled: StateFlow<Boolean> = _hapticEnabled.asStateFlow()

    // Navigation bar style (anchored rounded top vs floating pill)
    private val _navBarStyle = MutableStateFlow(readNavBarStyle())
    val navBarStyle: StateFlow<NavBarStyle> = _navBarStyle.asStateFlow()

    // Whether nav bar labels are shown
    /** Set once the first-run setup was finished or skipped to the end. */
    private val _onboardingDone = MutableStateFlow(prefs.getBoolean(KEY_ONBOARDING_DONE, false))
    val onboardingDone: StateFlow<Boolean> = _onboardingDone.asStateFlow()

    fun setOnboardingDone(done: Boolean) {
        _onboardingDone.value = done
        prefs.edit().putBoolean(KEY_ONBOARDING_DONE, done).apply()
    }

    private val _clarificationClouds = MutableStateFlow(prefs.getBoolean(KEY_CLARIFICATION_CLOUDS, true))
    val clarificationClouds: StateFlow<Boolean> = _clarificationClouds.asStateFlow()
    fun setClarificationClouds(enabled: Boolean) {
        _clarificationClouds.value = enabled
        prefs.edit().putBoolean(KEY_CLARIFICATION_CLOUDS, enabled).apply()
    }

    private val _micShortcuts = MutableStateFlow(
        prefs.getString("mic_shortcuts", "TIMER,REMINDER,LIST,NOTE").orEmpty().split(',').mapNotNull { name ->
            com.anisync.android.presentation.home.MicShortcut.entries.find { it.name == name }
        }.takeIf { it.size == 4 } ?: listOf(com.anisync.android.presentation.home.MicShortcut.TIMER, com.anisync.android.presentation.home.MicShortcut.REMINDER, com.anisync.android.presentation.home.MicShortcut.LIST, com.anisync.android.presentation.home.MicShortcut.NOTE))
    val micShortcuts = _micShortcuts.asStateFlow()
    fun setMicShortcut(index: Int, value: com.anisync.android.presentation.home.MicShortcut) {
        if (index !in 0..3) return
        _micShortcuts.value = _micShortcuts.value.toMutableList().apply { this[index] = value }
        prefs.edit().putString("mic_shortcuts", _micShortcuts.value.joinToString(",") { it.name }).apply()
    }

    private val _settingsGlow = MutableStateFlow(prefs.getFloat("settings_glow", .22f).coerceIn(0f, 1f))
    val settingsGlow: StateFlow<Float> = _settingsGlow.asStateFlow()
    fun setSettingsGlow(value: Float) {
        _settingsGlow.value = value.coerceIn(0f, 1f)
        prefs.edit().putFloat("settings_glow", _settingsGlow.value).apply()
    }

    private val _bouncyAnimations = MutableStateFlow(prefs.getBoolean(KEY_BOUNCY, true))
    val bouncyAnimations: StateFlow<Boolean> = _bouncyAnimations.asStateFlow()

    private val _navBarShowLabels = MutableStateFlow(prefs.getBoolean(KEY_NAV_BAR_LABELS, true))
    val navBarShowLabels: StateFlow<Boolean> = _navBarShowLabels.asStateFlow()

    // Nav bar corner radius (dp). Range constrained in UI; persisted as float.
    private val _navBarCornerRadius = MutableStateFlow(
        prefs.getFloat(KEY_NAV_BAR_CORNER_RADIUS, DEFAULT_NAV_BAR_CORNER_RADIUS)
    )
    val navBarCornerRadius: StateFlow<Float> = _navBarCornerRadius.asStateFlow()

    private fun readNavBarStyle(): NavBarStyle {
        val name = runCatching { prefs.getString(KEY_NAV_BAR_STYLE, null) }.getOrNull()
        return runCatching { NavBarStyle.valueOf(name ?: NavBarStyle.ANCHORED.name) }
            .getOrDefault(NavBarStyle.ANCHORED)
    }

    // ==========================================================================
    // THEME PALETTE SETTINGS
    // ==========================================================================

    // Selected palette ID (e.g., "dynamic", "pink", "blue", or "custom")
    private val _selectedPaletteId = MutableStateFlow(
        prefs.getString(KEY_SELECTED_PALETTE, "dynamic") ?: "dynamic"
    )
    val selectedPaletteId: StateFlow<String> = _selectedPaletteId.asStateFlow()

    // Custom seed color (when user picks their own color)
    // Use prefs.contains() instead of sentinel value to avoid collision with Color(0x00000000)
    private val _customSeedColor = MutableStateFlow<Color?>(
        if (prefs.contains(KEY_CUSTOM_SEED_COLOR)) Color(prefs.getInt(KEY_CUSTOM_SEED_COLOR, 0)) else null
    )
    val customSeedColor: StateFlow<Color?> = _customSeedColor.asStateFlow()

    // Palette style for color generation
    private val _paletteStyle = MutableStateFlow(
        AppPaletteStyles.getOrElse(prefs.getInt(KEY_PALETTE_STYLE, 0)) { PaletteStyle.TonalSpot }
    )
    val paletteStyle: StateFlow<PaletteStyle> = _paletteStyle.asStateFlow()

    // App locale setting for in-app language switching
    private val _appLocale = MutableStateFlow(
        AppLocale.entries.getOrElse(prefs.getInt(KEY_APP_LOCALE, AppLocale.SYSTEM.ordinal)) { AppLocale.SYSTEM }
    )
    val appLocale: StateFlow<AppLocale> = _appLocale.asStateFlow()

    private fun readCsv(key: String): List<String> =
        prefs.getString(key, "")?.split(",")?.filter { it.isNotEmpty() } ?: emptyList()

    // Poster-grid columns: automatic (adaptive to window width) vs a manual fixed count (2..8).
    // Surfaced via the Library view bottom sheet and applied app-wide via posterGridColumns().
    private val _gridColumnsAuto = MutableStateFlow(prefs.getBoolean(KEY_GRID_COLUMNS_AUTO, true))
    val gridColumnsAuto: StateFlow<Boolean> = _gridColumnsAuto.asStateFlow()

    private val _gridColumnCount = MutableStateFlow(
        prefs.getInt(KEY_GRID_COLUMN_COUNT, DEFAULT_GRID_COLUMNS)
            .coerceIn(MIN_GRID_COLUMNS, MAX_GRID_COLUMNS)
    )
    val gridColumnCount: StateFlow<Int> = _gridColumnCount.asStateFlow()

    // ==========================================================================
    // MEDIA UPLOAD SETTINGS — third-party host config for in-composer attach
    // ==========================================================================

    // ==========================================================================
    // FONT PLAYGROUND — live per-category variable-font axis overrides (developer screen)
    // ==========================================================================

    // The whole TypographyOverrides object is persisted as a single JSON string. With five
    // categories x five axes that is far less boilerplate than 25 typed preference keys, and
    // the structure can evolve without a migration as long as unknown keys are ignored.
    private val typographyJson = Json { ignoreUnknownKeys = true }
    private val _typographyOverrides = MutableStateFlow(readTypographyOverrides())
    val typographyOverrides: StateFlow<TypographyOverrides> = _typographyOverrides.asStateFlow()

    private fun readTypographyOverrides(): TypographyOverrides {
        val json = prefs.getString(KEY_TYPOGRAPHY_OVERRIDES, null) ?: return TypographyOverrides.None
        return runCatching { typographyJson.decodeFromString<TypographyOverrides>(json) }
            .getOrDefault(TypographyOverrides.None)
    }

    private fun persistTypographyOverrides(value: TypographyOverrides) {
        _typographyOverrides.value = value
        prefs.edit()
            .putString(KEY_TYPOGRAPHY_OVERRIDES, typographyJson.encodeToString(value))
            .apply()
    }

    /** Update one M3 role [category]'s axis overrides (used by the per-category sliders). */
    fun updateTypographyCategory(
        category: TypeCategory,
        transform: (FontAxisOverrides) -> FontAxisOverrides,
    ) {
        val current = _typographyOverrides.value
        persistTypographyOverrides(
            current.withCategory(category, transform(current.forCategory(category))),
        )
    }

    /** "All" shortcut — apply the same axis [transform] to every category at once. */
    fun updateTypographyAll(transform: (FontAxisOverrides) -> FontAxisOverrides) {
        val current = _typographyOverrides.value
        persistTypographyOverrides(
            TypographyOverrides(
                display = transform(current.display),
                headline = transform(current.headline),
                title = transform(current.title),
                body = transform(current.body),
                label = transform(current.label),
            ),
        )
    }

    /** Clears the playground — every category back to its per-role preset typography. */
    fun resetTypography() {
        _typographyOverrides.value = TypographyOverrides.None
        prefs.edit().remove(KEY_TYPOGRAPHY_OVERRIDES).apply()
    }

    // ==========================================================================
    // DEVELOPER TOOLS — unlock flag (lets release builds reach the dev screens)
    // ==========================================================================

    private val _devToolsUnlocked = MutableStateFlow(
        prefs.getBoolean(KEY_DEV_TOOLS_UNLOCKED, false)
    )
    val devToolsUnlocked: StateFlow<Boolean> = _devToolsUnlocked.asStateFlow()

    /** Permanently reveals the Developer Tools entry — triggered by the hidden tap gesture. */
    fun unlockDevTools() {
        _devToolsUnlocked.value = true
        prefs.edit().putBoolean(KEY_DEV_TOOLS_UNLOCKED, true).apply()
    }

    /**
     * Re-hides the Developer Tools entry. In debug builds the entry is still shown because
     * [SettingsScreen] also checks `BuildConfig.DEBUG`, so this only has a visible effect on
     * release builds where the gesture-unlock is the gate.
     */
    fun lockDevTools() {
        _devToolsUnlocked.value = false
        prefs.edit().putBoolean(KEY_DEV_TOOLS_UNLOCKED, false).apply()
    }

    // ==========================================================================
    // ONBOARDING — first-run flow
    // ==========================================================================

    private val _onboardingCompleted = MutableStateFlow(
        prefs.getBoolean(KEY_ONBOARDING_COMPLETED, false)
    )
    val onboardingCompleted: StateFlow<Boolean> = _onboardingCompleted.asStateFlow()

    /**
     * A developer-triggered replay of the first-run flow. Held in memory only: a replay is a review
     * aid, and persisting it would strand the user in onboarding if the process died mid-flow.
     */
    private val _onboardingReplay = MutableStateFlow(false)
    val onboardingReplay: StateFlow<Boolean> = _onboardingReplay.asStateFlow()

    /**
     * Whether the flow has ever been opened. Separate from [onboardingCompleted] because the
     * upgrade backfill keys off "an account exists", and a run that died part way through leaves
     * exactly that state — without this marker the next launch would skip the rest of the flow.
     */
    val onboardingStarted: Boolean get() = prefs.getBoolean(KEY_ONBOARDING_STARTED, false)

    fun markOnboardingStarted() {
        if (onboardingStarted) return
        prefs.edit().putBoolean(KEY_ONBOARDING_STARTED, true).apply()
    }

    /** Marks the first-run flow done, and ends a replay if one was running. */
    fun completeOnboarding() {
        _onboardingReplay.value = false
        _onboardingCompleted.value = true
        prefs.edit().putBoolean(KEY_ONBOARDING_COMPLETED, true).apply()
    }

    /** Shows the first-run flow again over the running app (Developer Tools). */
    fun replayOnboarding() {
        _onboardingReplay.value = true
    }

    // ==========================================================================
    // BACK TRAIL TIPS: three at most between them, and none once the trail is used
    // ==========================================================================

    // ==========================================================================
    // SUPPORT CARD — the tip nudge shown once after an update
    // ==========================================================================


    // Width share of the list pane in two-pane layouts, kept across launches.
    private val _paneListFraction = MutableStateFlow(
        prefs.getFloat(KEY_PANE_LIST_FRACTION, DEFAULT_PANE_LIST_FRACTION).coerceIn(0f, 1f)
    )
    val paneListFraction: StateFlow<Float> = _paneListFraction.asStateFlow()

    fun setPaneListFraction(fraction: Float) {
        val coerced = fraction.coerceIn(0f, 1f)
        _paneListFraction.value = coerced
        prefs.edit().putFloat(KEY_PANE_LIST_FRACTION, coerced).apply()
    }

    /**
     * Set the app theme mode. Main thread only: it re-syncs AppCompat's night mode (seeded at
     * process start in AniSyncApplication) — without this, SYSTEM keeps reading a stale uiMode
     * override after the user ever forced Light/Dark and stops following the system theme.
     */
    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        prefs.edit().putInt(KEY_THEME_MODE, mode.ordinal).apply()
        AppCompatDelegate.setDefaultNightMode(mode.toNightMode())
    }

    /** Enable or disable the AMOLED ("pure black") dark theme. */
    fun setAmoledEnabled(enabled: Boolean) {
        _amoledEnabled.value = enabled
        prefs.edit().putBoolean(KEY_AMOLED_ENABLED, enabled).apply()
    }

    fun setDisplaySize(size: DisplaySize) {
        _displaySize.value = size
        prefs.edit().putString(KEY_DISPLAY_SIZE, size.name).apply()
    }

    fun setAvatarShape(shape: AvatarShape) {
        _avatarShape.value = shape
        prefs.edit().putString(KEY_AVATAR_SHAPE, shape.name).apply()
    }

    fun setAvatarBackgroundEnabled(enabled: Boolean) {
        _avatarBackgroundEnabled.value = enabled
        prefs.edit().putBoolean(KEY_AVATAR_BACKGROUND_ENABLED, enabled).apply()
    }

    fun setDisableAvatarShapeProfile(disabled: Boolean) {
        _disableAvatarShapeProfile.value = disabled
        prefs.edit().putBoolean(KEY_DISABLE_AVATAR_SHAPE_PROFILE, disabled).apply()
    }

    /**
     * Enable or disable haptic feedback.
     */
    fun setHapticEnabled(enabled: Boolean) {
        _hapticEnabled.value = enabled
        prefs.edit().putBoolean(KEY_HAPTIC_ENABLED, enabled).apply()
    }


    fun setNavBarStyle(style: NavBarStyle) {
        _navBarStyle.value = style
        prefs.edit().putString(KEY_NAV_BAR_STYLE, style.name).apply()
    }

    fun setBouncyAnimations(enabled: Boolean) {
        _bouncyAnimations.value = enabled
        prefs.edit().putBoolean(KEY_BOUNCY, enabled).apply()
    }

    fun setNavBarShowLabels(show: Boolean) {
        _navBarShowLabels.value = show
        prefs.edit().putBoolean(KEY_NAV_BAR_LABELS, show).apply()
    }

    fun setNavBarCornerRadius(radius: Float) {
        val coerced = radius.coerceIn(MIN_NAV_BAR_CORNER_RADIUS, MAX_NAV_BAR_CORNER_RADIUS)
        _navBarCornerRadius.value = coerced
        prefs.edit().putFloat(KEY_NAV_BAR_CORNER_RADIUS, coerced).apply()
    }

    // ==========================================================================
    // THEME PALETTE SETTERS
    // ==========================================================================

    /**
     * Set the selected theme palette by ID.
     */
    fun setSelectedPalette(paletteId: String) {
        _selectedPaletteId.value = paletteId
        prefs.edit().putString(KEY_SELECTED_PALETTE, paletteId).apply()
    }

    /**
     * Set a custom seed color for theme generation.
     * Pass null to clear the custom color.
     */
    fun setCustomSeedColor(color: Color?) {
        _customSeedColor.value = color
        prefs.edit().apply {
            if (color != null) {
                putInt(KEY_CUSTOM_SEED_COLOR, color.toArgb())
            } else {
                remove(KEY_CUSTOM_SEED_COLOR)
            }
        }.apply()
        // Auto-reset palette if clearing custom color while "custom" is selected,
        // to prevent an orphaned state where no palette circle is highlighted
        if (color == null && _selectedPaletteId.value == "custom") {
            setSelectedPalette("dynamic")
        }
    }

    /**
     * Set the palette style for MaterialKolor color generation.
     */
    fun setPaletteStyle(style: PaletteStyle) {
        _paletteStyle.value = style
        prefs.edit().putInt(KEY_PALETTE_STYLE, AppPaletteStyles.indexOf(style)).apply()
    }

    /**
     * Set the app locale for in-app language switching.
     * The caller is responsible for applying the locale via AppCompatDelegate.
     */
    fun setAppLocale(locale: AppLocale) {
        _appLocale.value = locale
        prefs.edit().putInt(KEY_APP_LOCALE, locale.ordinal).apply()
    }

    private fun readStringList(key: String): List<String> {
        val raw = prefs.getString(key, null) ?: return emptyList()
        return try {
            Json.decodeFromString<List<String>>(raw)
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** Toggle automatic (width-adaptive) poster-grid columns. */
    fun setGridColumnsAuto(auto: Boolean) {
        _gridColumnsAuto.value = auto
        prefs.edit().putBoolean(KEY_GRID_COLUMNS_AUTO, auto).apply()
    }

    /** Set the manual poster-grid column count (coerced to [MIN_GRID_COLUMNS]..[MAX_GRID_COLUMNS]). */
    fun setGridColumnCount(count: Int) {
        val coerced = count.coerceIn(MIN_GRID_COLUMNS, MAX_GRID_COLUMNS)
        _gridColumnCount.value = coerced
        prefs.edit().putInt(KEY_GRID_COLUMN_COUNT, coerced).apply()
    }

companion object {
        /**
         * Reads the persisted [ThemeMode] straight from SharedPreferences (no Hilt/coroutines) and maps
         * it to the matching AppCompat night-mode constant. Applied at process start in
         * [com.anisync.android.AniSyncApplication] so the app's light/dark choice reaches the *resource
         * configuration* before the launch window is drawn — this is what makes the cold-start splash
         * and window background follow the in-app theme, not just the system setting (issue #84).
         */
        fun persistedNightMode(context: Context): Int {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val mode = ThemeMode.entries.getOrElse(
                prefs.getInt(KEY_THEME_MODE, ThemeMode.SYSTEM.ordinal)
            ) { ThemeMode.SYSTEM }
            return mode.toNightMode()
        }

        private const val PREFS_NAME = "anisync_settings"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_AMOLED_ENABLED = "amoled_enabled"
        private const val KEY_AVATAR_SHAPE = "avatar_shape"
        private const val KEY_DISPLAY_SIZE = "display_size"
        private const val KEY_HAPTIC_ENABLED = "haptic_enabled"
        private const val KEY_SCORE_ON_COMPLETE = "score_on_complete"
        private const val KEY_APP_LOCK_ENABLED = "app_lock_enabled"
        private const val KEY_NAV_BAR_STYLE = "nav_bar_style"
        private const val KEY_NAV_BAR_LABELS = "nav_bar_show_labels"
        private const val KEY_CLARIFICATION_CLOUDS = "clarification_clouds"
        private const val KEY_BOUNCY = "bouncy_animations"
        private const val KEY_ONBOARDING_DONE = "iris_onboarding_done"
        private const val KEY_NAV_BAR_CORNER_RADIUS = "nav_bar_corner_radius"
        private const val KEY_NAV_BAR_DOUBLE_TAP_SEARCH = "nav_bar_double_tap_search"
        private const val KEY_BACK_TRAIL = "back_trail"

        const val MIN_NAV_BAR_CORNER_RADIUS = 0f
        const val MAX_NAV_BAR_CORNER_RADIUS = 36f
        const val DEFAULT_NAV_BAR_CORNER_RADIUS = 28f

        // Font playground axis ranges + defaults (Google Sans Flex).
        const val MIN_FONT_WEIGHT = 100f
        const val MAX_FONT_WEIGHT = 1000f
        const val DEFAULT_FONT_WEIGHT = 400f
        const val MIN_FONT_WIDTH = 25f
        const val MAX_FONT_WIDTH = 151f
        const val DEFAULT_FONT_WIDTH = 100f
        const val MIN_FONT_OPSZ = 8f
        const val MAX_FONT_OPSZ = 144f
        const val DEFAULT_FONT_OPSZ = 24f
        const val MIN_FONT_SLANT = -10f
        const val MAX_FONT_SLANT = 0f
        const val DEFAULT_FONT_SLANT = 0f
        const val MIN_FONT_ROUNDNESS = 0f
        const val MAX_FONT_ROUNDNESS = 100f
        // AniSync ships fully rounded — see TypographyAxisConfig.
        const val DEFAULT_FONT_ROUNDNESS = 100f

        private const val KEY_TYPOGRAPHY_OVERRIDES = "typography_overrides"
        private const val KEY_DEV_TOOLS_UNLOCKED = "dev_tools_unlocked"
        private const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"
        private const val KEY_ONBOARDING_STARTED = "onboarding_started"
        private const val KEY_LAST_SEEN_VERSION_CODE = "last_seen_version_code"
        private const val KEY_BACK_TRAIL_TIPS_SHOWN = "back_trail_tips_shown"
        private const val KEY_BACK_TRAIL_FIRST_TIP = "back_trail_first_tip_shown"
        private const val KEY_BACK_TRAIL_OPENED = "back_trail_opened"
        private const val MAX_BACK_TRAIL_TIPS = 3

        private const val KEY_NOTIFICATIONS_ENABLED = "notifications_enabled"
        private const val KEY_TITLE_LANGUAGE = "title_language"
        private const val KEY_AVATAR_BACKGROUND_ENABLED = "avatar_background_enabled"
        private const val KEY_DISABLE_AVATAR_SHAPE_PROFILE = "disable_avatar_shape_profile"
        private const val KEY_RESPECT_PROFILE_COLORS = "respect_user_profile_colors"
        private const val KEY_MEDIA_ARTWORK_THEMING = "media_artwork_theming"
        private const val KEY_COVER_QUALITY = "cover_quality"
        private const val KEY_PREFERRED_STREAMING_SERVICE = "preferred_streaming_service"
        private const val KEY_SELECTED_PALETTE = "selected_palette"
        private const val KEY_CUSTOM_SEED_COLOR = "custom_seed_color"
        private const val KEY_PALETTE_STYLE = "palette_style"
        private const val KEY_APP_LOCALE = "app_locale"
        private const val KEY_AUTO_UPDATE_ENABLED = "auto_update_enabled"
        private const val KEY_ALLOW_PRERELEASE = "allow_prerelease"
        private const val KEY_ANIME_ADVANCED_SCORING = "anime_advanced_scoring"
        private const val KEY_MANGA_ADVANCED_SCORING = "manga_advanced_scoring"
        private const val KEY_ANIME_ADVANCED_SCORING_ENABLED = "anime_advanced_scoring_enabled"
        private const val KEY_MANGA_ADVANCED_SCORING_ENABLED = "manga_advanced_scoring_enabled"
        private const val KEY_ANIME_LIST_ORDER = "anime_list_order"
        private const val KEY_MANGA_LIST_ORDER = "manga_list_order"
        private const val KEY_HIDDEN_ANIME_LISTS = "hidden_anime_lists"
        private const val KEY_HIDDEN_MANGA_LISTS = "hidden_manga_lists"
        private const val KEY_USER_SCORE_FORMAT = "user_score_format"
        private const val KEY_SHOW_PRIVATE_ENTRIES = "show_private_entries"
        private const val KEY_SHOW_ADULT_CONTENT = "show_adult_content"
        private const val KEY_ADULT_IN_SEARCH = "adult_in_search"
        private const val KEY_ADULT_IN_QUICK_SEARCH = "adult_in_quick_search"
        private const val KEY_OTHERS_ADULT_ACTIVITY = "others_adult_activity"
        private const val KEY_STAFF_NAME_LANGUAGE = "staff_name_language"
        private const val KEY_DISCOVER_SEARCH_VIEW_MODE = "discover_search_view_mode"
        private const val KEY_LAST_SELECTED_ANIME_TAB = "last_selected_anime_tab"
        private const val KEY_LAST_SELECTED_MANGA_TAB = "last_selected_manga_tab"
        private const val KEY_FEED_SCOPE = "feed_scope"
        private const val KEY_FEED_FILTER = "feed_filter"
        private const val KEY_FEED_GROUP_LIST_UPDATES = "feed_group_list_updates"
        private const val KEY_FEED_MEDIA_TYPE_MANGA = "feed_media_type_manga"
        private const val KEY_LIBRARY_GRID_VIEW = "library_grid_view"
        private const val KEY_DISCOVER_ANIME_SECTIONS = "discover_anime_sections"
        private const val KEY_DISCOVER_MANGA_SECTIONS = "discover_manga_sections"
        private const val KEY_DISCOVER_ANIME_HIDDEN = "discover_anime_hidden_sections"
        private const val KEY_DISCOVER_MANGA_HIDDEN = "discover_manga_hidden_sections"
        private const val KEY_GRID_COLUMNS_AUTO = "grid_columns_auto"
        private const val KEY_GRID_COLUMN_COUNT = "grid_column_count"
        private const val KEY_SHOW_SCORE_ON_CARDS = "show_score_on_cards"
        const val MIN_GRID_COLUMNS = 2
        const val MAX_GRID_COLUMNS = 8
        const val DEFAULT_GRID_COLUMNS = 3
        private const val KEY_PANE_LIST_FRACTION = "pane_list_fraction"
        const val DEFAULT_PANE_LIST_FRACTION = 1f / 3f
        private const val KEY_PANE_EDITOR_FRACTION = "pane_editor_fraction"
        const val DEFAULT_PANE_EDITOR_FRACTION = 0.667f
        private const val KEY_PANE_CALENDAR_FRACTION = "pane_calendar_fraction"
        const val DEFAULT_PANE_CALENDAR_FRACTION = 0.42f
        private const val KEY_PANE_PROFILE_FRACTION = "pane_profile_fraction"
        const val DEFAULT_PANE_PROFILE_FRACTION = 0.32f
        private const val KEY_LIBRARY_SORT_OPTION = "library_sort_option"
        private const val KEY_LIBRARY_SORT_ASCENDING = "library_sort_ascending"
        private const val DEFAULT_LIBRARY_SORT = "AIRING_SOON"
        private const val KEY_LIBRARY_MEDIA_TYPE_MANGA = "library_media_type_manga"
        private const val KEY_DISCOVER_MEDIA_TYPE_MANGA = "discover_media_type_manga"
        private const val KEY_FORUM_FEED = "forum_feed"
        private const val KEY_FORUM_SECTIONS = "forum_sections"
        private const val KEY_FORUM_HIDDEN_SECTIONS = "forum_hidden_sections"
        private const val KEY_FORUM_CATEGORY_ID = "forum_category_id"
        private const val KEY_LAST_MAIN_TAB = "last_main_tab"
        private const val KEY_START_SCREEN = "start_screen"
        private const val KEY_MEDIA_HOST = "media_host"
        private const val KEY_LITTERBOX_DURATION = "litterbox_duration"
        private const val KEY_CUSTOM_HOST_URL = "custom_host_url"
        private const val KEY_CUSTOM_HOST_FIELD = "custom_host_field"
        private const val KEY_CUSTOM_HOST_AUTH = "custom_host_auth"
        private const val KEY_CUSTOM_HOST_JSON_PATH = "custom_host_json_path"
        private const val KEY_CATBOX_USERHASH = "catbox_userhash"
    }

}

/**
 * Preferred title language options.
 */
enum class TitleLanguage {
    ROMAJI,
    ENGLISH,
    NATIVE
}

/**
 * Staff & character name language options. Mirrors AniList's `UserStaffNameLanguage`
 * ([com.anisync.android.domain.AniListStaffNameLanguage]) but kept as a local enum so the
 * presentation layer doesn't depend on generated GraphQL types.
 */
enum class StaffNameLanguage {
    ROMAJI_WESTERN,
    ROMAJI,
    NATIVE
}

/**
 * App UI locale options for in-app language switching.
 * Each entry maps to a BCP 47 language tag.
 * [displayName] is shown in native script so users can always identify their language.
 * Persisted by ordinal — append new entries at the end, never reorder.
 */
enum class AppLocale(val tag: String, val displayName: String) {
    SYSTEM("", "System Default"),
    ENGLISH("en", "English"),
    GERMAN("de", "Deutsch"),
    ARABIC("ar", "العربية"),
    SPANISH("es", "Español"),
    PORTUGUESE_BR("pt-BR", "Português (Brasil)"),
    PORTUGUESE("pt", "Português"),
    FRENCH("fr", "Français"),
    PERSIAN("fa", "فارسی"),
    RUSSIAN("ru", "Русский"),
    TAMIL("ta", "தமிழ்"),
    INDONESIAN("id", "Bahasa Indonesia"),
    POLISH("pl", "Polski"),
    CHINESE_TRADITIONAL("zh-TW", "繁體中文")

}
