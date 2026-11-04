package com.anisync.android.presentation

import androidx.compose.runtime.Composable
import androidx.navigation.compose.rememberNavController
import com.anisync.android.presentation.components.alert.ProvideToastManager
import com.anisync.android.presentation.components.alert.TopToastHost
import com.anisync.android.presentation.navigation.IrisNavHost

/** Root container: one nav graph with Home (the assistant) and Settings. */
@Composable
fun MainScreen() {
    val navController = rememberNavController()
    ProvideToastManager {
        IrisNavHost(navController = navController)
        TopToastHost()
    }
}
