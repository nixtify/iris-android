package com.anisync.android.presentation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.ui.platform.LocalDensity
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
        val start: Any = androidx.compose.runtime.remember {
            if (settings.onboardingDone.value) com.anisync.android.presentation.navigation.Home
            else com.anisync.android.presentation.navigation.Onboarding
        }
        // The Lumo provider needs one live web page. It sits behind the app (every screen is opaque) and is only brought
        // to the front on the Proton sign-in screen. It exists only while Lumo is the chosen, enabled provider.
        val lumoOn by org.stypox.dicio.iris.lumo.LumoPreferences.enabled.collectAsStateWithLifecycle()
        val provider by org.stypox.dicio.iris.provider.IrisCloudPreferences.provider.collectAsStateWithLifecycle()
        val consent by org.stypox.dicio.iris.provider.IrisCloudPreferences.consentState.collectAsStateWithLifecycle()
        var toolbarHeight by remember { mutableIntStateOf(0) }
        val density=LocalDensity.current
        val route by navController.currentBackStackEntryAsState()
        val onSignIn = route?.destination?.route?.contains("LumoSignIn") == true
        androidx.compose.runtime.LaunchedEffect(Unit) {
            org.stypox.dicio.iris.lumo.LumoSession.configure {
                org.stypox.dicio.iris.lumo.LumoConfiguration(if (java.util.Locale.getDefault().language == "de") "de" else "en", org.stypox.dicio.iris.provider.CloudActionPolicy.capabilities)
            }
        }
        androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize()) {
            if (lumoOn && consent && provider == org.stypox.dicio.iris.provider.CloudProviderId.LUMO) {
                app.iris.lumo.LumoHost(showPage = onSignIn, modifier = (if(onSignIn) androidx.compose.ui.Modifier.padding(top=with(density){toolbarHeight.toDp()}).navigationBarsPadding().imePadding() else androidx.compose.ui.Modifier).fillMaxSize().zIndex(0f))
            }
            androidx.compose.runtime.CompositionLocalProvider(app.iris.lumo.LocalLumoToolbarHeight provides { toolbarHeight=it }) {
                IrisNavHost(navController = navController, startDestination = start, modifier = androidx.compose.ui.Modifier.zIndex(1f))
            }
        }
        TopToastHost(toastManager)
    }
}
