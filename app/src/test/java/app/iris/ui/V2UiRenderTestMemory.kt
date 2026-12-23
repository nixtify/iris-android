package app.iris.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import com.anisync.android.data.AppSettings
import com.anisync.android.presentation.settings.memory.MemoryScreen
import com.anisync.android.presentation.settings.memory.MemoryViewModel
import com.anisync.android.presentation.util.LocalAppSettings
import java.io.File
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.stypox.dicio.iris.memory.MemoryStore

/** The memory page as a person sees it, rendered for review. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h1200dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestMemory {
    @get:Rule val compose = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    @After fun tearDown() = MemoryStore.clear(context)

    @Test fun whatIrisRemembers() {
        MemoryStore.clear(context); MemoryStore.setUseMemory(context, true)
        MemoryStore.add(context, "Lieblingsfarbe ist Petrol")
        compose.setContent {
            val settings = remember { AppSettings(context) }
            CompositionLocalProvider(LocalAppSettings provides settings) {
                com.anisync.android.ui.theme.AppTheme(darkTheme = false, dynamicColor = false) { MemoryScreen(onBackClick = {}, viewModel = MemoryViewModel(context)) }
            }
        }
        compose.waitForIdle(); compose.mainClock.advanceTimeBy(4000); compose.waitForIdle()
        compose.onNodeWithText("Etwas Neues merkt sie sich nur mit einem Modell, das Werkzeuge benutzen kann. Hat sie im Gespräch schon etwas nachgesehen oder hat das Handy geantwortet, fragt sie dich vorher.", substring = true).assertExists()
        val dir = File(System.getProperty("iris.screenshotDir")); dir.mkdirs()
        File(dir, "memory.png").outputStream().use { compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
