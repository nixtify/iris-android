package app.iris.ui

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.test.core.app.ApplicationProvider
import com.anisync.android.data.AppSettings
import com.anisync.android.presentation.util.LocalAppSettings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.anisync.android.presentation.home.FloatingComposer
import com.anisync.android.presentation.home.FloatingControls
import com.anisync.android.data.NavBarStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The input bar and the microphone: one line is centred on the microphone (as before), and when the bar gets a second line its
 * lower edge stays where it was and the whole growth goes upward (not half up, half down).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h800dp-xhdpi")
class V2UiRenderTestComposerAlignment {
    @get:Rule val compose = createComposeRule()
    private var composerBounds = androidx.compose.ui.geometry.Rect.Zero
    private var micBounds = androidx.compose.ui.geometry.Rect.Zero
    private var text by mutableStateOf("Hallo")

    private fun start(style: NavBarStyle) {
        compose.setContent {
            val settings = remember { AppSettings(ApplicationProvider.getApplicationContext<Application>()) }
            CompositionLocalProvider(LocalAppSettings provides settings) {
              com.anisync.android.ui.theme.AppTheme(darkTheme = false, dynamicColor = false) {
                Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.BottomCenter) {
                FloatingControls(
                    style = style, cornerRadius = 28f, bottomInset = 0.dp,
                    composer = { m ->
                        FloatingComposer(text = text, onTextChange = { text = it }, onSend = {}, style = style, cornerRadius = 28f,
                            modifier = m.onGloballyPositioned { composerBounds = it.boundsInRoot() })
                    },
                    mic = { m -> Box(m.size(68.dp).onGloballyPositioned { micBounds = it.boundsInRoot() }) },
                )
                }
              }
            }
        }
        compose.waitForIdle()
    }

    private fun check(style: NavBarStyle) {
        start(style)
        val onePx = 1f
        // One line: centred on the microphone, as before.
        assertEquals(micBounds.center.y, composerBounds.center.y, onePx * 2)
        val bottomOneLine = composerBounds.bottom; val topOneLine = composerBounds.top; val micBottom = micBounds.bottom
        compose.runOnUiThread { text = "Hallo\nzweite Zeile" }
        compose.waitForIdle()
        // Two lines: the lower edge does not move; the bar grew upward.
        assertEquals(bottomOneLine, composerBounds.bottom, onePx)
        assertTrue("the top edge must move up", composerBounds.top < topOneLine - 10f)
        // The microphone stays where it was.
        assertEquals(micBottom, micBounds.bottom, onePx)
    }

    @Test fun floatingBar() = check(NavBarStyle.FLOATING)
    @Test fun anchoredBar() = check(NavBarStyle.ANCHORED)
}
