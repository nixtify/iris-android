package app.iris.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.anisync.android.R
import com.anisync.android.data.AppIconManager
import com.anisync.android.data.AppSettings
import com.anisync.android.data.CacheInventory
import com.anisync.android.presentation.components.alert.ToastManager
import com.anisync.android.presentation.settings.FontSettingsScreen
import com.anisync.android.presentation.settings.SettingsViewModel
import com.anisync.android.presentation.util.LocalAppSettings
import com.anisync.android.ui.theme.AppTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The font page through a scroll: its pictures are compared before and after a change to the collapsing header. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w360dp-h560dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestFontPage {
    @get:Rule val compose = createComposeRule()

    private fun capture(name: String) {
        val dir = File(System.getProperty("iris.screenshotDir")!!); dir.mkdirs()
        File(dir, "$name.png").outputStream().use { compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun renderTheFontPageWhileItsHeaderCollapses() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val settings = AppSettings(context)
        val model = SettingsViewModel(settings, CacheInventory(context, coil3.ImageLoader(context)), AppIconManager(context), ToastManager(context), context)
        compose.setContent {
            CompositionLocalProvider(LocalAppSettings provides settings) {
                AppTheme(darkTheme = false, dynamicColor = false) { FontSettingsScreen(onBackClick = {}, viewModel = model) }
            }
        }
        compose.waitForIdle()
        capture("font-page-open")
        // The sample hangs under the header in its own height, and the page starts below it, also when another style makes it taller.
        val sample = compose.onNodeWithTag("font-preview")
        fun theSampleHasItsRoom() {
            val box = sample.getUnclippedBoundsInRoot()
            assertTrue("$box", (box.bottom - box.top).value >= 60f)
            val page = compose.onNodeWithText(context.getString(R.string.font_category_all)).getUnclippedBoundsInRoot().top
            assertTrue("The page starts at $page, the sample ends at ${box.bottom}", page > box.bottom)
        }
        theSampleHasItsRoom()
        val before = sample.getUnclippedBoundsInRoot().let { it.bottom - it.top }
        compose.onNodeWithText(context.getString(R.string.font_category_display)).performClick()
        compose.waitForIdle()
        theSampleHasItsRoom()
        assertTrue(sample.getUnclippedBoundsInRoot().let { it.bottom - it.top } != before)
        compose.onNodeWithText(context.getString(R.string.font_category_all)).performClick()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        fun touch(block: androidx.compose.ui.test.TouchInjectionScope.() -> Unit) = compose.onRoot().performTouchInput(block)
        val x = 8f
        touch { down(androidx.compose.ui.geometry.Offset(x, height * .8f)) }
        listOf(20, 60, 100, 160, 240).forEach { dp ->
            touch { moveTo(androidx.compose.ui.geometry.Offset(x, height * .8f - dp.dp.toPx())) }
            compose.mainClock.advanceTimeBy(64)
            capture("font-page-up-%03d".format(dp))
        }
        listOf(160, 100, 60, 20, -60).forEach { dp ->
            touch { moveTo(androidx.compose.ui.geometry.Offset(x, height * .8f - dp.dp.toPx())) }
            compose.mainClock.advanceTimeBy(64)
            capture("font-page-down-%03d".format(dp + 60))
        }
        // Let go with the header at a height in between, held still, and watch it settle.
        touch { moveTo(androidx.compose.ui.geometry.Offset(x, height * .8f)); }
        compose.mainClock.advanceTimeBy(64)
        touch { advanceEventTime(300); moveBy(androidx.compose.ui.geometry.Offset.Zero); up() }
        repeat(8) { compose.mainClock.advanceTimeBy(48); capture("font-page-settle-$it") }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        capture("font-page-settled")
    }
}
