package app.iris.ui

import android.app.Application
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.anisync.android.data.AppSettings
import com.anisync.android.presentation.components.CollapsingTopBarScaffold
import com.anisync.android.presentation.util.LocalAppSettings
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The pinned Iris header: the title stands on the same line as the action icons, whatever its text. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h800dp-xhdpi")
class V2UiRenderTestHeaderAlignment {
    @get:Rule val compose = createComposeRule()

    private fun check(title: String) {
        compose.setContent {
            val settings = remember { AppSettings(ApplicationProvider.getApplicationContext<Application>()) }
            CompositionLocalProvider(LocalAppSettings provides settings) {
                com.anisync.android.ui.theme.AppTheme(darkTheme = false, dynamicColor = false) {
                    CollapsingTopBarScaffold(title = title, onBackClick = null, scrollableState = rememberLazyListState(), pinnedTitle = true, actions = {
                        IconButton(onClick = {}, modifier = Modifier.testTag("action")) { Icon(Icons.Outlined.Settings, null) }
                    }) { }
                }
            }
        }
        compose.waitForIdle()
        val text = compose.onNodeWithText(title).getUnclippedBoundsInRoot()
        val icon = compose.onNodeWithTag("action").getUnclippedBoundsInRoot()
        assertEquals("title centre vs icon centre (dp)", (icon.top + icon.bottom).value / 2, (text.top + text.bottom).value / 2, 0.5f)
    }

    @Test fun shortTitle() = check("Iris")
    @Test fun longTitle() = check("Iris V2 Beta")
}
