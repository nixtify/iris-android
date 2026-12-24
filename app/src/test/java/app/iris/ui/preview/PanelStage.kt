package app.iris.ui.preview

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.AgentResult
import app.iris.ui.ConversationList
import app.iris.ui.motion.LocalMotionLevel
import app.iris.ui.motion.MotionLevel
import com.anisync.android.data.AppSettings
import com.anisync.android.data.NavBarStyle
import com.anisync.android.presentation.home.FloatingComposer
import com.anisync.android.presentation.home.FloatingControls
import com.anisync.android.presentation.home.FloatingMicButton
import com.anisync.android.presentation.home.Line
import com.anisync.android.presentation.home.Speaker
import com.anisync.android.presentation.util.LocalAppSettings
import com.anisync.android.ui.theme.AppTheme
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import org.json.JSONObject

/** The panel between a chat and the real input bar, as on the start screen: 64 dp of top bar, and a keyboard that takes 240 dp. */
internal class PanelStage(private val compose: ComposeContentTestRule) {
    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    var asked by mutableStateOf<PanelQuestion?>(null)
    var dark by mutableStateOf(false)
    var amoled by mutableStateOf(false)
    var fontScale by mutableFloatStateOf(1f)
    var keyboard by mutableStateOf(false)
    val taps = mutableListOf<String>()
    private val lines = mutableStateListOf<Line>()

    fun show(level: MotionLevel = MotionLevel.FULL) {
        val settings = AppSettings(context)
        val at = LocalDate.of(2026, 12, 23).atTime(14, 5).atZone(ZoneId.systemDefault()).toInstant()
        listOf(Speaker.USER to "Wie spät ist es?", Speaker.IRIS to "Es ist kurz nach zwei.", Speaker.USER to "Schreib Sam, dass ich später komme.", Speaker.IRIS to "Soll ich das so an Sam senden?")
            .forEachIndexed { i, (who, text) -> lines += Line(i.toLong(), who, text, at = at) }
        compose.setContent {
            CompositionLocalProvider(LocalAppSettings provides settings, LocalMotionLevel provides level, LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                AppTheme(darkTheme = dark, dynamicColor = false, amoled = amoled) {
                    val colors = MaterialTheme.colorScheme
                    BoxWithConstraints(Modifier.fillMaxSize().background(colors.background).testTag("screen")) {
                        val inset = if (keyboard) 240.dp else 0.dp
                        val high = maxHeight
                        var panel by androidx.compose.runtime.remember { mutableStateOf(0) }
                        val below = with(LocalDensity.current) { panel.toDp() }
                        Box(Modifier.padding(top = 64.dp)) { ConversationList(lines, PaddingValues(16.dp, 16.dp, 16.dp, below + 100.dp + inset), {}, {}, Modifier.fillMaxSize()) }
                        Text("Heute", Modifier.fillMaxWidth().height(64.dp).background(colors.background).padding(20.dp), color = colors.onSurface)
                        Column(Modifier.align(Alignment.BottomCenter)) {
                            PreviewPanelSlot(asked, high - 64.dp - 80.dp - inset, keyboard, { taps += "yes $it" }, { taps += "no $it" }, Modifier.onSizeChanged { panel = it.height }.padding(horizontal = 16.dp).padding(bottom = 8.dp))
                            FloatingControls(
                                style = NavBarStyle.FLOATING, cornerRadius = 28f, bottomInset = inset,
                                composer = { m -> FloatingComposer(text = "", onTextChange = {}, onSend = {}, style = NavBarStyle.FLOATING, cornerRadius = 28f, modifier = m.testTag("composer")) },
                                mic = { m -> FloatingMicButton(false, {}, m) },
                            )
                        }
                    }
                }
            }
        }
        settle()
    }

    fun settle() { compose.waitForIdle(); compose.mainClock.advanceTimeBy(2_000); compose.waitForIdle() }
    fun change(what: () -> Unit) { compose.runOnUiThread(what); settle() }
    fun screen(): Bitmap = compose.onNodeWithTag("screen").captureToImage().asAndroidBitmap()
    fun capture(name: String) {
        val file = File(System.getProperty("iris.screenshotDir")!!, "panel-$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { screen().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    companion object {
        const val MESSAGE = "Ich komme heute etwa 20 Minuten später."
        private val asked = LocalDate.now().atTime(14, 10).atZone(ZoneId.systemDefault()).toInstant()

        fun reply(message: String = MESSAGE, id: String = "q1") = AgentResult.Question(
            id, "notification.reply", JSONObject().put("message", message).put("from", "Sam").put("app", "Messenger"), yesText = "Ja, an Sam senden", risk = "send", openedAt = asked,
        )
        val states = linkedMapOf(
            "asked" to PanelQuestion(reply()),
            "waiting" to PanelQuestion(reply().copy(asked = false)),
            "named" to PanelQuestion(reply().copy(needsNamed = true)),
            "confirmed" to PanelQuestion(reply().copy(asked = false, confirmed = true)),
            "expired" to PanelQuestion(reply().copy(asked = false), expired = true),
        )
    }
}
