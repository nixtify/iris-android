package com.anisync.android.presentation.navigation

import androidx.activity.BackEventCompat
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.animation.core.animateDp
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import androidx.navigation.toRoute
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import app.iris.ui.persona.PersonaScreen
import app.iris.ui.persona.PersonaTextScreen
import com.anisync.android.presentation.home.HomeScreen
import com.anisync.android.presentation.onboarding.OnboardingScreen
import com.anisync.android.presentation.onboarding.OnboardingTarget
import com.anisync.android.presentation.settings.AboutScreen
import com.anisync.android.presentation.settings.AcknowledgmentsScreen
import com.anisync.android.presentation.settings.speech.SpeechRecognitionScreen
import com.anisync.android.presentation.settings.GeneralScreen
import com.anisync.android.presentation.settings.LanguageScreen
import com.anisync.android.presentation.settings.LinksScreen
import com.anisync.android.presentation.settings.LookAndFeelScreen
import com.anisync.android.presentation.settings.OpenSourceLicensesScreen
import com.anisync.android.presentation.settings.SettingsListDetail
import com.anisync.android.presentation.settings.StorageScreen

/**
 * Navigation graph. The screen transitions (shared-axis push/pop, parallax and scale) are the ones
 * AniSync uses (GPL-3.0); only the destinations are Iris's own.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun IrisNavHost(
    navController: NavHostController,
    modifier: Modifier = Modifier,
    startDestination: Any = Home,
) {
    // =============================================================================
    // MATERIAL 3 MOTION SPECS (Memoized)
    // =============================================================================
    val motionScheme = MaterialTheme.motionScheme

    // Default specs — used for the deliberate detail push/pop motion.
    val spatialSpec = remember(motionScheme) { motionScheme.defaultSpatialSpec<IntOffset>() }
    val scaleSpec = remember(motionScheme) { motionScheme.defaultSpatialSpec<Float>() }
    val effectsSpec = remember(motionScheme) { motionScheme.defaultEffectsSpec<Float>() }

    // Fast specs — used for tab-to-tab switching to keep the bottom bar feeling snappy.
    val fastSpatialSpec = remember(motionScheme) { motionScheme.fastSpatialSpec<IntOffset>() }
    val fastEffectsSpec = remember(motionScheme) { motionScheme.fastEffectsSpec<Float>() }

    // Tab slide offset (small, since the X-axis is for sibling tabs not full pushes).
    val sharedAxisOffsetFraction = 0.20f

    // =============================================================================
    // TRANSITION HELPERS
    // =============================================================================

    // ---- Tab transitions (X-axis, fast) -------------------------------------
    fun sharedAxisXEnter(forward: Boolean): EnterTransition {
        val offsetMultiplier = if (forward) 1 else -1
        return slideInHorizontally(
            animationSpec = fastSpatialSpec,
            initialOffsetX = { (it * sharedAxisOffsetFraction * offsetMultiplier).toInt() }
        ) + fadeIn(animationSpec = fastEffectsSpec)
    }

    fun sharedAxisXExit(forward: Boolean): ExitTransition {
        val offsetMultiplier = if (forward) -1 else 1
        return slideOutHorizontally(
            animationSpec = fastSpatialSpec,
            targetOffsetX = { (it * sharedAxisOffsetFraction * offsetMultiplier).toInt() }
        ) + fadeOut(animationSpec = fastEffectsSpec)
    }

    // ---- Windows (Orion Store Root.kt Overlays, copied) ------------------------
    // A page opens with fade + scaleIn(.92); the page below stays where it is. Closing fades and scales out to .94.
    // Nothing moves while a back gesture is dragged (the gesture only commits), exactly as in Orion.
    val windowFx = remember(motionScheme) { motionScheme.fastEffectsSpec<Float>() }

    fun sharedAxisZEnter(): EnterTransition = fadeIn(windowFx) + scaleIn(scaleSpec, 0.92f)
    fun sharedAxisZExit(): ExitTransition = ExitTransition.None
    fun sharedAxisZPopEnter(): EnterTransition = EnterTransition.None
    fun sharedAxisZPopExit(): ExitTransition = fadeOut(windowFx) + scaleOut(targetScale = 0.94f)

    // The settings overlay of Orion slides in a third of the width from the right with a fade; its pages cross-fade.
    fun NavBackStackEntry.isHome() = destination.hasRoute<Home>()
    val settingsEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition =
        { if (initialState.isHome()) slideInHorizontally { it / 3 } + fadeIn() else fadeIn(effectsSpec) }
    val settingsExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = { fadeOut(effectsSpec) }
    val settingsPopEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = { fadeIn(effectsSpec) }
    val settingsPopExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition =
        { if (targetState.isHome()) slideOutHorizontally { it / 3 } + fadeOut() else fadeOut(effectsSpec) }

    SharedTransitionLayout(modifier = modifier) {
    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = Modifier,
    ) {
            composable<LumoSignIn>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) {
                com.anisync.android.presentation.settings.ai.LumoSignInScreen(onBackClick = { navController.popBackStack() })
            }
            composable<Onboarding>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
            ) {
                OnboardingScreen(
                    onOpen = { target ->
                        navController.navigate(
                            when (target) {
                                OnboardingTarget.AI -> SettingsAiProvider
                                OnboardingTarget.LUMO_SIGN_IN -> LumoSignIn
                                OnboardingTarget.SPEECH -> SettingsSpeechRecognition
                                OnboardingTarget.VOICE -> SettingsVoiceOutput
                                OnboardingTarget.SERVICES -> SettingsServices
                            }
                        )
                    },
                    // opened from the settings it goes back there, at the first start on to the conversation
                    onFinished = {
                        if (navController.previousBackStackEntry != null) navController.popBackStack()
                        else navController.navigate(Home) { popUpTo<Onboarding> { inclusive = true } }
                    },
                )
            }
            composable<Home>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) {
                HomeScreen(
                    onOpenLibrary = { navController.navigate(LocalLibrary(it.name)) },
                    onOpenSettings = { navController.navigate(Settings) },
                    onOpenSpeechSettings = { navController.navigate(SettingsSpeechRecognition) },
                    onOpenAiSettings = { navController.navigate(SettingsAiProvider) },
                    onOpenTopics = { navController.navigate(TopicPages) },
                    onReadAgain = app.iris.ui.today.readTodayAgain(),
                )
            }
            composable<TopicPages>(
                enterTransition = settingsEnter, exitTransition = settingsExit,
                popEnterTransition = settingsPopEnter, popExitTransition = settingsPopExit
            ) {
                app.iris.ui.topics.TopicsScreen(onBack = { navController.popBackStack() }, onChat = { navController.popBackStack<Home>(inclusive = false) })
            }
            composable<LocalLibrary>(
                // Opens and closes exactly like the settings: a third of the width in from the right with a fade, and back out.
                enterTransition = settingsEnter, exitTransition = settingsExit,
                popEnterTransition = settingsPopEnter, popExitTransition = settingsPopExit
            ) { entry ->
                val route = entry.toRoute<LocalLibrary>()
                val kind = app.iris.local.EntryKind.entries.find { it.name == route.kind } ?: app.iris.local.EntryKind.REMINDER
                com.anisync.android.presentation.home.LocalLibraryScreen(kind, { navController.popBackStack() })
            }
            composable<Settings>(
                // The hub tile grows into its page and shrinks back (Orion's settings); the rest only cross-fades.
                enterTransition = settingsEnter, exitTransition = settingsExit,
                popEnterTransition = settingsPopEnter, popExitTransition = settingsPopExit
            ) {
                com.anisync.android.presentation.components.orion.OrionSharedScreen(this@SharedTransitionLayout, this) {
                SettingsListDetail(
                    navController = navController,
                    onBackClick = { navController.popBackStack() }
                )
                }
            }
            composable<SettingsSpeechRecognition>(
                // The hub tile grows into its page and shrinks back (Orion's settings); the rest only cross-fades.
                enterTransition = settingsEnter, exitTransition = settingsExit,
                popEnterTransition = settingsPopEnter, popExitTransition = settingsPopExit
            ) {
                com.anisync.android.presentation.components.orion.OrionSharedScreen(this@SharedTransitionLayout, this) {
                SpeechRecognitionScreen(onBackClick = { navController.popBackStack() }, onOpenModels = { navController.navigate(SettingsSpeechModels) })
                }
            }
            composable<SettingsVoiceOutput>(
                // The hub tile grows into its page and shrinks back (Orion's settings); the rest only cross-fades.
                enterTransition = settingsEnter, exitTransition = settingsExit,
                popEnterTransition = settingsPopEnter, popExitTransition = settingsPopExit
            ) {
                com.anisync.android.presentation.components.orion.OrionSharedScreen(this@SharedTransitionLayout, this) {
                com.anisync.android.presentation.settings.voice.VoiceOutputScreen(
                    onBackClick = { navController.popBackStack() },
                    onOpenEngines = { navController.navigate(SettingsVoiceEngines) },
                )
                }
            }
            composable<SettingsSpeechModels>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) {
                com.anisync.android.presentation.settings.speech.SpeechModelsScreen(onBackClick = { navController.popBackStack() })
            }
            composable<SettingsVoiceEngines>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) {
                com.anisync.android.presentation.settings.voice.VoiceEnginesScreen(onBackClick = { navController.popBackStack() })
            }
            composable<SettingsAiProvider>(
                // The hub tile grows into its page and shrinks back (Orion's settings); the rest only cross-fades.
                enterTransition = settingsEnter, exitTransition = settingsExit,
                popEnterTransition = settingsPopEnter, popExitTransition = settingsPopExit
            ) {
                com.anisync.android.presentation.components.orion.OrionSharedScreen(this@SharedTransitionLayout, this) {
                com.anisync.android.presentation.settings.ai.AiProviderScreen(
                    onBackClick = { navController.popBackStack() },
                    onOpenLumoSignIn = { navController.navigate(LumoSignIn) },
                    onOpenMemory = { navController.navigate(SettingsMemory) },
                )
                }
            }
            composable<SettingsServices>(
                // The hub tile grows into its page and shrinks back (Orion's settings); the rest only cross-fades.
                enterTransition = settingsEnter, exitTransition = settingsExit,
                popEnterTransition = settingsPopEnter, popExitTransition = settingsPopExit
            ) {
                com.anisync.android.presentation.components.orion.OrionSharedScreen(this@SharedTransitionLayout, this) {
                com.anisync.android.presentation.settings.services.ServicesScreen(
                    onBackClick = { navController.popBackStack() }
                )
                }
            }
            composable<SettingsPersona>(
                // The hub tile grows into its page and shrinks back (Orion's settings); the rest only cross-fades.
                enterTransition = settingsEnter, exitTransition = settingsExit,
                popEnterTransition = settingsPopEnter, popExitTransition = settingsPopExit
            ) {
                com.anisync.android.presentation.components.orion.OrionSharedScreen(this@SharedTransitionLayout, this) {
                PersonaScreen(
                    onBackClick = { navController.popBackStack() },
                    onOpenAi = { navController.navigate(SettingsAiProvider) },
                    onOpenText = { navController.navigate(SettingsPersonaText) },
                )
                }
            }
            composable<SettingsPersonaText>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) {
                PersonaTextScreen(onBackClick = { navController.popBackStack() })
            }
            composable<SettingsMemory>(
                // The hub tile grows into its page and shrinks back (Orion's settings); the rest only cross-fades.
                enterTransition = settingsEnter, exitTransition = settingsExit,
                popEnterTransition = settingsPopEnter, popExitTransition = settingsPopExit
            ) {
                com.anisync.android.presentation.components.orion.OrionSharedScreen(this@SharedTransitionLayout, this) {
                com.anisync.android.presentation.settings.memory.MemoryScreen(
                    onBackClick = { navController.popBackStack() }
                )
                }
            }
            composable<SettingsFavorites>(
                // The hub tile grows into its page and shrinks back (Orion's settings); the rest only cross-fades.
                enterTransition = settingsEnter, exitTransition = settingsExit,
                popEnterTransition = settingsPopEnter, popExitTransition = settingsPopExit
            ) {
                com.anisync.android.presentation.components.orion.OrionSharedScreen(this@SharedTransitionLayout, this) {
                com.anisync.android.presentation.settings.favorites.FavoritesScreen(
                    onBackClick = { navController.popBackStack() }
                )
                }
            }
            composable<SettingsGeneral>(
                // The hub tile grows into its page and shrinks back (Orion's settings); the rest only cross-fades.
                enterTransition = settingsEnter, exitTransition = settingsExit,
                popEnterTransition = settingsPopEnter, popExitTransition = settingsPopExit
            ) {
                com.anisync.android.presentation.components.orion.OrionSharedScreen(this@SharedTransitionLayout, this) {
                GeneralScreen(
                    onBackClick = { navController.popBackStack() },
                    onNavigateToLanguage = { navController.navigate(SettingsLanguage) },
                    onOpenSetup = { navController.navigate(Onboarding) },
                )
                }
            }
            composable<SettingsLookAndFeel>(
                // The hub tile grows into its page and shrinks back (Orion's settings); the rest only cross-fades.
                enterTransition = settingsEnter, exitTransition = settingsExit,
                popEnterTransition = settingsPopEnter, popExitTransition = settingsPopExit
            ) {
                com.anisync.android.presentation.components.orion.OrionSharedScreen(this@SharedTransitionLayout, this) {
                LookAndFeelScreen(onBackClick = { navController.popBackStack() })
                }
            }
            composable<SettingsLanguage>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) {
                LanguageScreen(onBackClick = { navController.popBackStack() })
            }
            composable<SettingsStorage>(
                // The hub tile grows into its page and shrinks back (Orion's settings); the rest only cross-fades.
                enterTransition = settingsEnter, exitTransition = settingsExit,
                popEnterTransition = settingsPopEnter, popExitTransition = settingsPopExit
            ) {
                com.anisync.android.presentation.components.orion.OrionSharedScreen(this@SharedTransitionLayout, this) {
                StorageScreen(onBackClick = { navController.popBackStack() })
                }
            }
            composable<SettingsAbout>(
                // The hub tile grows into its page and shrinks back (Orion's settings); the rest only cross-fades.
                enterTransition = settingsEnter, exitTransition = settingsExit,
                popEnterTransition = settingsPopEnter, popExitTransition = settingsPopExit
            ) {
                com.anisync.android.presentation.components.orion.OrionSharedScreen(this@SharedTransitionLayout, this) {
                AboutScreen(
                    onBackClick = { navController.popBackStack() },
                    onNavigateToOpenSourceLicenses = { navController.navigate(SettingsOpenSourceLicenses) },
                    onNavigateToAcknowledgments = { navController.navigate(SettingsAcknowledgments) },
                    onNavigateToLinks = { navController.navigate(SettingsLinks) }
                )
                }
            }
            composable<SettingsOpenSourceLicenses>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) {
                OpenSourceLicensesScreen(onBackClick = { navController.popBackStack() })
            }
            composable<SettingsAcknowledgments>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) {
                AcknowledgmentsScreen(onBackClick = { navController.popBackStack() })
            }
            composable<SettingsLinks>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) {
                LinksScreen(onBackClick = { navController.popBackStack() })
            }
    }
    }
}
