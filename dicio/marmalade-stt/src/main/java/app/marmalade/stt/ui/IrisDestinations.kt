package app.marmalade.stt.ui

import androidx.compose.material.icons.automirrored.filled.ArrowBack
import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.marmalade.stt.R
import app.marmalade.stt.ui.onboarding.OnboardingScreen
import app.marmalade.stt.ui.screen.AboutScreen
import app.marmalade.stt.ui.screen.BenchmarkScreen
import app.marmalade.stt.ui.screen.DictateScreen
import app.marmalade.stt.ui.screen.DictionaryScreen
import app.marmalade.stt.ui.screen.EnginesScreen
import app.marmalade.stt.ui.screen.LicenseTextScreen
import app.marmalade.stt.ui.screen.LicensesScreen
import app.marmalade.stt.ui.screen.PrivacyPolicyScreen
import app.marmalade.stt.ui.screen.SettingsScreen
import app.marmalade.stt.ui.screen.SnippetsScreen
import app.marmalade.stt.ui.theme.accent
import app.marmalade.ui.components.MarmaladeNavigationBarLabel
import app.marmalade.ui.components.marmaladeNavigationBarItemColors
import app.marmalade.ui.theme.MarmaladeMotion
import app.marmalade.ui.theme.depth
import app.marmalade.ui.theme.riseIn
import app.marmalade.ui.theme.softShadow
import androidx.navigation.NavGraphBuilder

// Iris: reuse every original screen in the host graph; no Activity, AppRoot, or nested NavHost.
val IrisSttPages: List<String> = listOf(Routes.Dictate,Routes.Engines,Routes.Settings,Routes.Onboarding,Routes.CleanupDictionary,Routes.CleanupSnippets,Routes.Benchmark,Routes.About,Routes.Licenses,Routes.Privacy,Routes.LicenseText)
fun NavGraphBuilder.irisSttDestinations(
    navController: NavHostController,
    onSetupFinished: () -> Unit,
    onProgress: (Int, Int) -> Unit,
) {
            composable(Routes.Dictate) {
                DictateScreen(onBack = { navController.popBackStack() },onOpenEngines = { navController.navigate(Routes.Engines) { launchSingleTop = true } })
            }
            composable(Routes.Engines) {
                EnginesScreen(onBack = { navController.popBackStack() },onOpenLicense = { key -> navController.navigate(Routes.licenseText(key)) })
            }
            composable(Routes.Settings) {
                SettingsScreen(onBack = { navController.popBackStack() },
                    onNavigateToAbout = { navController.navigate(Routes.About) },
                    onNavigateToDictionary = { navController.navigate(Routes.CleanupDictionary) },
                    onNavigateToSnippets = { navController.navigate(Routes.CleanupSnippets) },
                    // Single top: a double tap would stack two guides (#74 review).
                    onOpenSetup = { navController.navigate(Routes.Onboarding) { launchSingleTop = true } },
                    onOpenBenchmark = { navController.navigate(Routes.Benchmark) },
                )
            }
            composable(Routes.Onboarding) {
                // Something below it (Settings) → a close button; first launch → none.
                val canClose = navController.previousBackStackEntry != null
                OnboardingScreen(
                    onFinished = { onSetupFinished() },
                    embedded = true, onProgress = onProgress,
                    onClose = if (canClose) ({ navController.popBackStack() }) else null,
                )
            }
            composable(Routes.CleanupDictionary) {
                DictionaryScreen(onBack = { navController.popBackStack() })
            }
            composable(Routes.CleanupSnippets) {
                SnippetsScreen(onBack = { navController.popBackStack() })
            }
            composable(Routes.Benchmark) {
                BenchmarkScreen(onBack = { navController.popBackStack() })
            }
            composable(Routes.About) {
                AboutScreen(
                    onBack = { navController.popBackStack() },
                    onNavigateToPrivacy = { navController.navigate(Routes.Privacy) },
                    onNavigateToLicenses = { navController.navigate(Routes.Licenses) },
                )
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
}

/** Iris: original tab pages become native detail pages in the shared settings graph. */
@Composable
fun IrisBackButton(onBack: (() -> Unit)?) {
    if (onBack != null) androidx.compose.material3.IconButton(onClick = onBack) {
        androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.AutoMirrored.Filled.ArrowBack, "Zurück / Back")
    }
}
