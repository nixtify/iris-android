package app.marmalade.tts.ui

import androidx.compose.material.icons.automirrored.filled.ArrowBack
import android.net.Uri
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.annotation.StringRes
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.marmalade.tts.BuildConfig
import app.marmalade.tts.R
import app.marmalade.tts.service.SpeakDispatcher
import app.marmalade.tts.ui.onboarding.OnboardingScreen
import app.marmalade.tts.ui.reader.ReaderScreen
import app.marmalade.tts.ui.reader.ReaderViewModel
import app.marmalade.tts.ui.screen.AdvancedSettingsScreen
import app.marmalade.tts.ui.screen.AliasScreen
import app.marmalade.tts.ui.screen.BenchmarkScreen
import app.marmalade.tts.ui.screen.EffectEditorScreen
import app.marmalade.tts.ui.screen.EffectEditorViewModel
import app.marmalade.tts.ui.screen.EffectsScreen
import app.marmalade.tts.ui.screen.EngineDetailScreen
import app.marmalade.tts.ui.screen.EnginesScreen
import app.marmalade.tts.ui.screen.LicenseTextScreen
import app.marmalade.tts.ui.screen.LicensesScreen
import app.marmalade.tts.ui.screen.PrivacyPolicyScreen
import app.marmalade.tts.ui.screen.SettingsScreen
import app.marmalade.tts.ui.screen.SpeakScreen
import app.marmalade.tts.ui.screen.VoicePickerScreen
import app.marmalade.tts.ui.theme.MarmaladeMotion
import app.marmalade.tts.ui.theme.MarmaladeToast
import app.marmalade.tts.ui.theme.MarmaladeToastInk
import app.marmalade.tts.ui.theme.ThemePreset
import app.marmalade.tts.ui.theme.depth
import app.marmalade.tts.ui.theme.riseIn
import app.marmalade.tts.ui.theme.softShadow
import app.marmalade.tts.ui.whatsnew.WhatsNewDialog
import androidx.navigation.NavGraphBuilder

// Iris: reuse every original screen in the host graph; no Activity, AppRoot, or nested NavHost.
val IrisTtsPages: List<String> = listOf(Routes.Speak,Routes.Engines,Routes.Settings,Routes.AdvancedSettings,Routes.Aliases,Routes.Effects,Routes.Benchmark,Routes.Licenses,Routes.Privacy,Routes.Voices,Routes.EffectEditor,Routes.LicenseText,Routes.EngineDetail, Routes.ReaderPattern, "tts/setup")
fun NavGraphBuilder.irisTtsDestinations(
    navController: NavHostController,
    onSetupFinished: () -> Unit,
    onProgress: (Int, Int) -> Unit,
) {
            composable(Routes.Speak) {
                SpeakScreen(onBack = { navController.popBackStack() },
                    // Voices is a detail route (off the bottom nav), so
                    // navigate() into it and let back pop to Speak.
                    onNavigateToVoices = { navController.navigate(Routes.Voices) },
                    onNavigateToEngines = { navController.navigate(Routes.Engines) { launchSingleTop = true } },
                    onNavigateToAliases = { navController.navigate(Routes.Aliases) { launchSingleTop = true } },
                )
            }
            composable(
                route = "${Routes.Voices}?engine={engine}",
                arguments = listOf(
                    navArgument("engine") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                ),
            ) {
                VoicePickerScreen(
                    onBack = { navController.popBackStack() },
                    onVoiceSelected = { navController.popBackStack() },
                )
            }
            composable(Routes.Engines) {
                EnginesScreen(onBack = { navController.popBackStack() },
                    onEngineSettings = { engine ->
                        navController.navigate(Routes.engineDetail(engine.name))
                    },
                )
            }
            composable(Routes.Settings) {
                SettingsScreen(onBack = { navController.popBackStack() },
                    allowKeepalive = false,
                    onNavigateToLicenses = { navController.navigate(Routes.Licenses) },
                    onNavigateToPrivacy = { navController.navigate(Routes.Privacy) },
                    onNavigateToAdvanced = { navController.navigate(Routes.AdvancedSettings) },
                )
            }
            composable(Routes.AdvancedSettings) {
                AdvancedSettingsScreen(
                    onBack = { navController.popBackStack() },
                    onNavigateToBenchmark = if (BuildConfig.DEBUG) {
                        { navController.navigate(Routes.Benchmark) }
                    } else {
                        null
                    },
                )
            }
            composable(Routes.Aliases) {
                // v0.1.18 promoted Aliases to a top-level tab. onBack goes
                // back to Speak (the canonical "home" tab) rather than
                // popping the back stack — there's no detail-route ancestor
                // anymore.
                AliasScreen(onBack = { navController.popBackStack() })
            }
            composable(Routes.Effects) {
                EffectsScreen(
                    onBack = { navController.popBackStack() },
                    onCreate = { navController.navigate(Routes.effectEditorCreate()) },
                    onEdit = { id -> navController.navigate(Routes.effectEditorEdit(id)) },
                    onDuplicate = { id -> navController.navigate(Routes.effectEditorDuplicate(id)) },
                )
            }
            composable(
                route = "${Routes.EffectEditor}?editId={editId}&dupeId={dupeId}",
                arguments = listOf(
                    navArgument(EffectEditorViewModel.ARG_EDIT_ID) {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                    navArgument(EffectEditorViewModel.ARG_DUPE_ID) {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                ),
            ) {
                EffectEditorScreen(onBack = { navController.popBackStack() })
            }
            composable(
                route = Routes.ReaderPattern,
                arguments = listOf(
                    navArgument(ReaderViewModel.ARG_URL) { type = NavType.StringType },
                    navArgument(ReaderViewModel.ARG_TEXT) {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                ),
            ) {
                ReaderScreen(onBack = { navController.popBackStack() })
            }
            composable(Routes.Benchmark) {
                BenchmarkScreen(onBack = { navController.popBackStack() })
            }
            composable(Routes.Licenses) {
                LicensesScreen(
                    onBack = { navController.popBackStack() },
                    onViewComponentText = { key -> navController.navigate(Routes.licenseText(key)) },
                )
            }
            composable(Routes.Privacy) {
                PrivacyPolicyScreen(onBack = { navController.popBackStack() })
            }
            composable(
                route = "${Routes.LicenseText}/{key}",
                arguments = listOf(navArgument("key") { type = NavType.StringType }),
            ) { entry ->
                val key = entry.arguments?.getString("key") ?: return@composable
                LicenseTextScreen(componentKey = key, onBack = { navController.popBackStack() })
            }
            composable(
                route = "${Routes.EngineDetail}/{name}",
                arguments = listOf(navArgument("name") { type = NavType.StringType }),
            ) { entry ->
                val name = entry.arguments?.getString("name") ?: return@composable
                EngineDetailScreen(
                    engineName = name,
                    onBack = { navController.popBackStack() },
                    onShowVoices = { navController.navigate(Routes.voicesFor(name)) },
                )
            }
            composable("tts/setup") {
                OnboardingScreen(onComplete = onSetupFinished, onProgress = onProgress)
            }

}

/** Iris: original tab pages become native detail pages in the shared settings graph. */
@Composable
fun IrisBackButton(onBack: (() -> Unit)?) {
    if (onBack != null) androidx.compose.material3.IconButton(onClick = onBack) {
        androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.AutoMirrored.Filled.ArrowBack, "Zurück / Back")
    }
}
