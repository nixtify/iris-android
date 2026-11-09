package app.iris.lumo

import androidx.compose.runtime.compositionLocalOf

/** Reports the actual native toolbar height, including system/font insets; no guessed WebView offset. */
val LocalLumoToolbarHeight = compositionLocalOf<(Int)->Unit> { {} }
