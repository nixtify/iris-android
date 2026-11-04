package com.anisync.android.presentation

import androidx.compose.runtime.Composable
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.anisync.android.presentation.components.alert.ToastManager
import androidx.navigation.compose.rememberNavController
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
        IrisNavHost(navController = navController)
        TopToastHost(toastManager)
    }
}
