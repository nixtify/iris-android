package com.anisync.android.presentation.settings

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.anisync.android.R
import com.anisync.android.presentation.navigation.DetailPanePlaceholder
import com.anisync.android.presentation.navigation.SettingsAbout
import com.anisync.android.presentation.navigation.SettingsSpeechRecognition
import com.anisync.android.presentation.navigation.SettingsVoiceOutput
import com.anisync.android.presentation.navigation.SettingsVoiceStyle
import com.anisync.android.presentation.navigation.SettingsVoiceProfiles
import com.anisync.android.presentation.navigation.SettingsVoiceSounds
import com.anisync.android.presentation.navigation.SettingsVoiceEngines
import com.anisync.android.presentation.navigation.SettingsAiProvider
import com.anisync.android.presentation.navigation.SettingsServices
import com.anisync.android.presentation.navigation.SettingsMemory
import com.anisync.android.presentation.navigation.SettingsFavorites
import com.anisync.android.presentation.navigation.SettingsAcknowledgments
import com.anisync.android.presentation.navigation.SettingsGeneral
import com.anisync.android.presentation.navigation.SettingsLanguage
import com.anisync.android.presentation.navigation.SettingsLinks
import com.anisync.android.presentation.navigation.SettingsLookAndFeel
import com.anisync.android.presentation.navigation.SettingsOpenSourceLicenses
import com.anisync.android.presentation.navigation.SettingsStorage
import com.anisync.android.presentation.navigation.TwoPaneListDetailScaffold
import com.anisync.android.presentation.util.LocalAdaptiveInfo
import com.anisync.android.presentation.util.LocalPaneIsRoot

/**
 * The Settings hub. Compact/medium widths show the plain [SettingsScreen] and push each chosen
 * category's subscreen full screen (unchanged behaviour). Expanded widths use the shared two-pane
 * [TwoPaneListDetailScaffold] — the category list as the permanent list pane, the chosen category's
 * subscreen in the on-demand resizable detail pane (closable ✕ / back).
 *
 * Settings is the textbook Material 3 list-detail / supporting-pane surface. A category has no detail
 * of its own beyond its existing subscreen, so the detail pane is a self-contained [NavHost] keyed by
 * a [SettingsCategory]; drilling deeper within a category (General → Language, About →
 * licenses/acknowledgements/links, Developer Tools → font playground) stays in-pane, while logging out
 * escalates to the app [navController].
 *
 * Settings is a pushed route with no navigation rail, so the two-pane gutter is symmetric (not the
 * rail-flush default).
 */
@Composable
fun SettingsListDetail(
    navController: NavHostController,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!LocalAdaptiveInfo.current.supportsTwoPane) {
        SettingsScreen(
            onCategorySelected = { navController.navigate(it.toPaneRoute()) },
            onBackClick = onBackClick,
            modifier = modifier,
        )
        return
    }

    TwoPaneListDetailScaffold(
        modifier = modifier,
        selectionSaver = SettingsCategorySaver,
        gutterPadding = PaddingValues(16.dp),
        placeholderPane = {
            DetailPanePlaceholder(
                icon = Icons.Outlined.Settings,
                text = stringResource(R.string.pane_placeholder_settings),
            )
        },
        listPane = { selectedCategory, onSelect ->
            SettingsScreen(
                onCategorySelected = onSelect,
                onBackClick = onBackClick,
                selectedCategory = selectedCategory,
            )
        },
        detailPane = { category, onClose ->
            SettingsDetailPane(category = category, navController = navController, onClose = onClose)
        },
    )
}

/** A Settings category that opens its own subscreen in the detail pane (App Links stays a dialog). */
enum class SettingsCategory {
    SpeechRecognition,
    VoiceOutput,
    AiProvider,
    Services,
    Memory,
    Favorites,
    General,
    LookAndFeel,
    Storage,
    About,
}

private fun SettingsCategory.toPaneRoute(): Any = when (this) {
    SettingsCategory.SpeechRecognition -> SettingsSpeechRecognition
    SettingsCategory.VoiceOutput -> SettingsVoiceOutput
    SettingsCategory.AiProvider -> SettingsAiProvider
    SettingsCategory.Services -> SettingsServices
    SettingsCategory.Memory -> SettingsMemory
    SettingsCategory.Favorites -> SettingsFavorites
    SettingsCategory.General -> SettingsGeneral
    SettingsCategory.LookAndFeel -> SettingsLookAndFeel
    SettingsCategory.Storage -> SettingsStorage
    SettingsCategory.About -> SettingsAbout
}

// Persists the open category across configuration changes (stored by enum name).
private val SettingsCategorySaver = Saver<SettingsCategory?, String>(
    save = { it?.name ?: "" },
    restore = { if (it.isEmpty()) null else SettingsCategory.valueOf(it) },
)

/**
 * Hosts the selected [category]'s subscreen inside the detail pane. A nested [NavHost] gives each
 * subscreen a route-scoped entry (so its ViewModel is fresh) and lets in-category drill-downs push
 * within the pane; selecting another category navigates with a cleared back stack. System back steps
 * through the pane's own stack first, then closes the pane.
 */
@Composable
private fun SettingsDetailPane(
    category: SettingsCategory,
    navController: NavHostController,
    onClose: () -> Unit,
) {
    val paneNav = rememberNavController()
    val popOrClose: () -> Unit = { if (!paneNav.popBackStack()) onClose() }

    // Material 3: the root category subscreen shows the pane's trailing close (✕), a drilled-into
    // subscreen (Look & Feel → Theme, About → Licenses …) keeps its leading back arrow. Provided via
    // LocalPaneIsRoot, which the shared CollapsingTopBarScaffold reads — no per-subscreen parameter.
    val currentPaneEntry by paneNav.currentBackStackEntryAsState()
    val paneIsRoot = currentPaneEntry == null || paneNav.previousBackStackEntry == null

    BackHandler(enabled = true) { popOrClose() }

    var isFirstSelection by remember { mutableStateOf(true) }
    LaunchedEffect(category) {
        if (isFirstSelection) {
            isFirstSelection = false
        } else {
            paneNav.navigate(category.toPaneRoute()) { popUpTo(0) { inclusive = true } }
        }
    }

    CompositionLocalProvider(LocalPaneIsRoot provides paneIsRoot) {
    NavHost(
        navController = paneNav,
        startDestination = remember { category.toPaneRoute() },
        enterTransition = {
            slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.Start) + fadeIn()
        },
        exitTransition = {
            slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.Start) + fadeOut()
        },
        popEnterTransition = {
            slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.End) + fadeIn()
        },
        popExitTransition = {
            slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.End) + fadeOut()
        },
    ) {
        composable<SettingsSpeechRecognition> {
            com.anisync.android.presentation.settings.speech.SpeechRecognitionScreen(onBackClick = popOrClose, onOpenModels = { paneNav.navigate(com.anisync.android.presentation.navigation.SettingsSpeechModels) })
        }
        composable<SettingsVoiceOutput> {
            com.anisync.android.presentation.settings.voice.VoiceOutputScreen(
                onBackClick = popOrClose,
                onOpenStyle = { paneNav.navigate(SettingsVoiceStyle) },
                onOpenProfiles = { paneNav.navigate(SettingsVoiceProfiles) },
                onOpenSounds = { paneNav.navigate(SettingsVoiceSounds) },
                onOpenEngines = { paneNav.navigate(SettingsVoiceEngines) },
            )
        }
        composable<SettingsVoiceStyle> { com.anisync.android.presentation.settings.voice.VoiceStyleScreen(onBackClick = popOrClose) }
        composable<SettingsVoiceProfiles> { com.anisync.android.presentation.settings.voice.VoiceProfilesScreen(onBackClick = popOrClose) }
        composable<SettingsVoiceSounds> { com.anisync.android.presentation.settings.voice.VoiceSoundsScreen(onBackClick = popOrClose) }
        composable<com.anisync.android.presentation.navigation.SettingsSpeechModels> { com.anisync.android.presentation.settings.speech.SpeechModelsScreen(onBackClick = popOrClose) }
        composable<SettingsVoiceEngines> { com.anisync.android.presentation.settings.voice.VoiceEnginesScreen(onBackClick = popOrClose) }
        composable<SettingsAiProvider> {
            com.anisync.android.presentation.settings.ai.AiProviderScreen(
                onBackClick = popOrClose,
                onOpenLumoSignIn = { navController.navigate(com.anisync.android.presentation.navigation.LumoSignIn) },
            )
        }
        composable<SettingsServices> {
            com.anisync.android.presentation.settings.services.ServicesScreen(onBackClick = popOrClose)
        }
        composable<SettingsMemory> {
            com.anisync.android.presentation.settings.memory.MemoryScreen(onBackClick = popOrClose)
        }
        composable<SettingsFavorites> {
            com.anisync.android.presentation.settings.favorites.FavoritesScreen(onBackClick = popOrClose)
        }
        composable<SettingsGeneral> {
            GeneralScreen(
                onBackClick = popOrClose,
                onNavigateToLanguage = { paneNav.navigate(SettingsLanguage) },
            )
        }
        composable<SettingsLookAndFeel> {
            LookAndFeelScreen(
                onBackClick = popOrClose,
            )
        }
        composable<SettingsLanguage> { LanguageScreen(onBackClick = popOrClose) }
        composable<SettingsStorage> { StorageScreen(onBackClick = popOrClose) }
        composable<SettingsAbout> {
            AboutScreen(
                onBackClick = popOrClose,
                onNavigateToOpenSourceLicenses = { paneNav.navigate(SettingsOpenSourceLicenses) },
                onNavigateToAcknowledgments = { paneNav.navigate(SettingsAcknowledgments) },
                onNavigateToLinks = { paneNav.navigate(SettingsLinks) },
            )
        }
        composable<SettingsOpenSourceLicenses> { OpenSourceLicensesScreen(onBackClick = popOrClose) }
        composable<SettingsAcknowledgments> { AcknowledgmentsScreen(onBackClick = popOrClose) }
        composable<SettingsLinks> { LinksScreen(onBackClick = popOrClose) }
    }
    }
}
