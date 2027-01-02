package com.anisync.android.presentation

import androidx.compose.runtime.Composable
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.anisync.android.presentation.components.alert.ToastManager
import androidx.navigation.compose.rememberNavController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.zIndex
import androidx.compose.runtime.getValue
import com.anisync.android.presentation.components.alert.ProvideToastManager
import com.anisync.android.presentation.components.alert.TopToastHost
import com.anisync.android.presentation.navigation.IrisNavHost

/** Root container: one nav graph with Home (the assistant) and Settings. */
@Composable
fun MainScreen(toastManager: ToastManager = hiltViewModel<ToastViewModel>().toastManager) {
    val navController = rememberNavController()
    androidx.compose.runtime.DisposableEffect(navController) {
        val listener = androidx.navigation.NavController.OnDestinationChangedListener { _, destination, _ ->
            app.iris.log.IrisLog.d("Nav", "-> ${destination.route}")
        }
        navController.addOnDestinationChangedListener(listener)
        onDispose { navController.removeOnDestinationChangedListener(listener) }
    }
    ProvideToastManager(toastManager) {
        // First start goes through setup; after that the app opens on Home.
        val settings = com.anisync.android.presentation.util.LocalAppSettings.current
        val start: Any = androidx.compose.runtime.remember { com.anisync.android.presentation.navigation.firstScreen(settings) }
        // The Lumo provider needs one live web page. It sits behind the app (every screen is opaque) and is only brought
        // to the front on the Proton sign-in screen. It exists only while Lumo is the chosen, enabled provider.
        // Both preference stores hold their saved values only once they are initialised. Without this the provider read as the
        // default (OpenRouter) until some screen touched it, so Lumo's web page was not created and the first question failed.
        val appContext = androidx.compose.ui.platform.LocalContext.current
        androidx.compose.runtime.remember(appContext) {
            org.stypox.dicio.iris.lumo.LumoPreferences.initialize(appContext)
            org.stypox.dicio.iris.provider.IrisCloudPreferences.initialize(appContext)
        }
        val lumoOn by org.stypox.dicio.iris.lumo.LumoPreferences.enabled.collectAsStateWithLifecycle()
        val provider by org.stypox.dicio.iris.provider.IrisCloudPreferences.provider.collectAsStateWithLifecycle()
        val research by org.stypox.dicio.iris.provider.IrisCloudPreferences.research.collectAsStateWithLifecycle()
        val route by navController.currentBackStackEntryAsState()
        val onSignIn = route?.destination?.route?.contains("LumoSignIn") == true
        // Settings pages (except the AI one) need no live web page: it is paused there and wakes for the next question.
        val screen = route?.destination?.route?.substringAfterLast('.').orEmpty()
        val webIdle = screen.startsWith("Settings") && screen != "SettingsAiProvider"
        androidx.compose.runtime.LaunchedEffect(webIdle) { org.stypox.dicio.iris.lumo.LumoSession.setIdle(webIdle) }
        androidx.compose.runtime.LaunchedEffect(Unit) {
            org.stypox.dicio.iris.lumo.LumoSession.configure {
                org.stypox.dicio.iris.lumo.LumoConfiguration(if (java.util.Locale.getDefault().language == "de") "de" else "en")
            }
        }
        // A library tab asked for from outside (the assistant window's shortcuts). Setup comes first on a fresh install.
        val pendingLibrary by com.anisync.android.MainActivity.pendingLibrary.collectAsStateWithLifecycle()
        androidx.compose.runtime.LaunchedEffect(pendingLibrary) {
            val kind = pendingLibrary ?: return@LaunchedEffect
            com.anisync.android.MainActivity.pendingLibrary.value = null
            if (settings.onboardingDone.value) navController.navigate(com.anisync.android.presentation.navigation.LocalLibrary(kind.name)) {
                popUpTo<com.anisync.android.presentation.navigation.Home>()
            }
        }
        // And for the chat, from the notification about what Iris did meanwhile.
        val pendingChat by com.anisync.android.MainActivity.pendingChat.collectAsStateWithLifecycle()
        androidx.compose.runtime.LaunchedEffect(pendingChat) {
            if (!pendingChat) return@LaunchedEffect
            com.anisync.android.MainActivity.pendingChat.value = false
            if (settings.onboardingDone.value) navController.popBackStack<com.anisync.android.presentation.navigation.Home>(inclusive = false)
        }
        // The same for the settings of the online AI, after an answer that failed for something to fix there.
        val pendingAiSettings by com.anisync.android.MainActivity.pendingAiSettings.collectAsStateWithLifecycle()
        androidx.compose.runtime.LaunchedEffect(pendingAiSettings) {
            if (!pendingAiSettings) return@LaunchedEffect
            com.anisync.android.MainActivity.pendingAiSettings.value = false
            if (settings.onboardingDone.value) navController.navigate(com.anisync.android.presentation.navigation.SettingsAiProvider) {
                popUpTo<com.anisync.android.presentation.navigation.Home>()
            }
        }
        androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize()) {
            if (lumoOn && (provider == org.stypox.dicio.iris.provider.CloudProviderId.LUMO || research == org.stypox.dicio.iris.provider.CloudProviderId.LUMO)) {
                app.iris.lumo.LumoHost(showPage = onSignIn, modifier = androidx.compose.ui.Modifier.fillMaxSize().zIndex(0f))
            }
            IrisNavHost(navController = navController, startDestination = start, modifier = androidx.compose.ui.Modifier.zIndex(1f))
        }
        TopToastHost(toastManager)
    }
}
