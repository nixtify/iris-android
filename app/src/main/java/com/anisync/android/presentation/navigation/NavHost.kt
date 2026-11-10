package com.anisync.android.presentation.navigation

import androidx.activity.BackEventCompat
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.anisync.android.presentation.home.HomeScreen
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

    // ---- Detail push/pop (parallax + scale) ---------------------------------
    // PixelPlayer-inspired motion. Names preserved (`sharedAxisZ*`) so existing
    // callsites stay; the bodies now produce parallax-slide + scale rather than
    // the prior pure Z-axis (scale-only) transition.

    fun sharedAxisZEnter(): EnterTransition {
        // Push: incoming screen slides in from the right edge.
        return slideInHorizontally(
            animationSpec = spatialSpec,
            initialOffsetX = { it }
        ) + fadeIn(animationSpec = effectsSpec)
    }

    fun sharedAxisZExit(): ExitTransition {
        // Push: outgoing screen drifts left a third of its width (parallax) and fades.
        return slideOutHorizontally(
            animationSpec = spatialSpec,
            targetOffsetX = { -it / 3 }
        ) + fadeOut(animationSpec = effectsSpec)
    }

    fun sharedAxisZPopEnter(): EnterTransition {
        // Pop: re-entering screen slides from the parallax position back to its
        // place, with a slight zoom-in for depth.
        return slideInHorizontally(
            animationSpec = spatialSpec,
            initialOffsetX = { -it / 3 }
        ) + scaleIn(
            animationSpec = scaleSpec,
            initialScale = 0.9f
        )
    }

    fun sharedAxisZPopExit(): ExitTransition {
        // Pop: outgoing detail slides off to the right and scales down for depth.
        return slideOutHorizontally(
            animationSpec = spatialSpec,
            targetOffsetX = { it }
        ) + scaleOut(
            animationSpec = scaleSpec,
            targetScale = 0.75f
        )
    }

    // ---- Predictive back on a detail (identical to AniSync) -------------------
    // The gesture scrubs this transition, so the page shrinks and drifts away from the edge the
    // swipe started on. It stays opaque for most of the drag and only fades once the pop commits.
    fun predictivePopExit(swipeEdge: Int): ExitTransition {
        val direction = if (swipeEdge == BackEventCompat.EDGE_RIGHT) -1 else 1
        return scaleOut(
            animationSpec = scaleSpec,
            targetScale = 0.9f
        ) + slideOutHorizontally(
            animationSpec = spatialSpec,
            targetOffsetX = { it * direction / 8 }
        ) + fadeOut(
            animationSpec = keyframes {
                durationMillis = 350
                1f at 250
            }
        )
    }

    SharedTransitionLayout(modifier = modifier) {
    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = Modifier,
        // A back gesture never reads a destination's own pop transitions, only these.
        predictivePopEnterTransition = { sharedAxisZPopEnter() },
        predictivePopExitTransition = { swipeEdge -> predictivePopExit(swipeEdge) },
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
                com.anisync.android.presentation.onboarding.OnboardingScreen(
                    onOpen = { target ->
                        when (target) {
                            com.anisync.android.presentation.onboarding.OnboardingTarget.SPEECH_MODELS -> navController.navigate(SettingsSpeechModels)
                            com.anisync.android.presentation.onboarding.OnboardingTarget.VOICE_ENGINES -> navController.navigate(SettingsVoiceEngines)
                            com.anisync.android.presentation.onboarding.OnboardingTarget.AI -> navController.navigate(SettingsAiProvider)
                        }
                    },
                    onFinished = { target ->
                        navController.navigate(Home) { popUpTo<Onboarding> { inclusive = true } }
                        when (target) {
                            com.anisync.android.presentation.onboarding.OnboardingTarget.SPEECH_MODELS -> navController.navigate(SettingsSpeechModels)
                            com.anisync.android.presentation.onboarding.OnboardingTarget.VOICE_ENGINES -> navController.navigate(SettingsVoiceEngines)
                            com.anisync.android.presentation.onboarding.OnboardingTarget.AI -> navController.navigate(SettingsAiProvider)
                            null -> Unit
                        }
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
                    onOpenSettings = { navController.navigate(Settings) },
                    onOpenSpeechSettings = { navController.navigate(SettingsSpeechRecognition) },
                )
            }
            composable<Settings>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) {
                SettingsListDetail(
                    navController = navController,
                    onBackClick = { navController.popBackStack() }
                )
            }
            composable<SettingsSpeechRecognition>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) {
                SpeechRecognitionScreen(onBackClick = { navController.popBackStack() }, onOpenModels = { navController.navigate(SettingsSpeechModels) }, onOpenBuiltIn = { navController.navigate(SettingsSpeechBuiltIn) })
            }
            composable<SettingsSpeechBuiltIn>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) {
                com.anisync.android.presentation.settings.speech.BuiltInSpeechScreen(onBackClick = { navController.popBackStack() }, onOpenModels = { navController.navigate(SettingsSpeechBuiltInModels) })
            }
            composable<SettingsSpeechBuiltInModels>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) {
                com.anisync.android.presentation.settings.speech.BuiltInModelsScreen(onBackClick = { navController.popBackStack() })
            }
            composable<SettingsVoiceOutput>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) {
                com.anisync.android.presentation.settings.voice.VoiceOutputScreen(
                    onBackClick = { navController.popBackStack() },
                    onOpenEngines = { navController.navigate(SettingsVoiceEngines) },
                )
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
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) {
                com.anisync.android.presentation.settings.ai.AiProviderScreen(
                    onBackClick = { navController.popBackStack() },
                    onOpenLumoSignIn = { navController.navigate(LumoSignIn) },
                )
            }
            composable<SettingsServices>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) {
                com.anisync.android.presentation.settings.services.ServicesScreen(
                    onBackClick = { navController.popBackStack() }
                )
            }
            composable<SettingsMemory>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) {
                com.anisync.android.presentation.settings.memory.MemoryScreen(
                    onBackClick = { navController.popBackStack() }
                )
            }
            composable<SettingsFavorites>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) {
                com.anisync.android.presentation.settings.favorites.FavoritesScreen(
                    onBackClick = { navController.popBackStack() }
                )
            }
            composable<SettingsGeneral>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) {
                GeneralScreen(
                    onBackClick = { navController.popBackStack() },
                    onNavigateToLanguage = { navController.navigate(SettingsLanguage) }
                )
            }
            composable<SettingsLookAndFeel>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) {
                LookAndFeelScreen(onBackClick = { navController.popBackStack() })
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
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) {
                StorageScreen(onBackClick = { navController.popBackStack() })
            }
            composable<SettingsAbout>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) {
                AboutScreen(
                    onBackClick = { navController.popBackStack() },
                    onNavigateToOpenSourceLicenses = { navController.navigate(SettingsOpenSourceLicenses) },
                    onNavigateToAcknowledgments = { navController.navigate(SettingsAcknowledgments) },
                    onNavigateToLinks = { navController.navigate(SettingsLinks) }
                )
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
