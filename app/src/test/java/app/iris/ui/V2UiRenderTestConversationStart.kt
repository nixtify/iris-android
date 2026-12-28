package app.iris.ui

import android.Manifest
import android.app.Application
import android.graphics.Bitmap
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import app.iris.ui.conversation.rememberConversationStart
import com.anisync.android.data.AppSettings
import com.anisync.android.data.NavBarStyle
import com.anisync.android.presentation.home.FloatingComposer
import com.anisync.android.presentation.util.LocalAppSettings
import com.anisync.android.ui.theme.AppTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/** The button that starts a conversation: what it says the first time, and that a second tap on Send does not press it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w320dp-h640dp-xhdpi", fontScale = 1.6f)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestConversationStart {
    @get:Rule val compose = createComposeRule()
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private var started = 0

    private fun show(content: @androidx.compose.runtime.Composable () -> Unit) {
        shadowOf(context).grantPermissions(Manifest.permission.RECORD_AUDIO)
        val settings = AppSettings(context)
        compose.setContent { CompositionLocalProvider(LocalAppSettings provides settings) { AppTheme(darkTheme = false, dynamicColor = false) { content() } } }
    }

    @Test fun theFirstTimeSheSaysWhoGetsWhatIsSpoken() {
        context.getSharedPreferences("iris-conversation", 0).edit().clear().apply()
        show { val start = rememberConversationStart({ started++ }); Button(onClick = start) { Text("los") } }
        compose.onNodeWithText("los").performClick()
        compose.onNodeWithText("deine Spracherkennung", substring = true).assertExists()
        assertEquals("not before it is agreed to", 0, started)
        val file = File(System.getProperty("iris.screenshotDir")!!, "conversation-first-start.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { compose.onNode(isDialog()).captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
        compose.onNodeWithText("Starten").performClick()
        compose.onNodeWithText("los").performClick()
        compose.waitForIdle()
        assertEquals("told once", 2, started)
    }

    @Test fun aSecondTapOnSendStartsNothing() {
        var text by mutableStateOf("Hallo")
        show { FloatingComposer(text = text, onTextChange = {}, onSend = { text = "" }, style = NavBarStyle.FLOATING, cornerRadius = 28f, onStartConversation = { started++ }) }
        compose.onNodeWithContentDescription(context.getString(com.anisync.android.R.string.home_send)).performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Gespräch starten").performClick()
        assertEquals(0, started)
        ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS)
        compose.onNodeWithContentDescription("Gespräch starten").performClick()
        compose.waitForIdle()
        assertEquals(1, started)
    }
}
