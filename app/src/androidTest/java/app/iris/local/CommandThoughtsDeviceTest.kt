package app.iris.local

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import com.anisync.android.presentation.home.CommandThoughts
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class CommandThoughtsDeviceTest {
    @get:Rule val compose = createComposeRule()
    @Test fun tappingAnIdeaSelectsItsActualCommand() {
        var command: String? = null
        val idea = CommandIdeas.suggest("", java.util.Locale.getDefault().language == "de").first()
        compose.setContent { MaterialTheme { CommandThoughts("", motion = false, onPick = { command = it }, onDismiss = {}) } }
        compose.onNodeWithText(idea.label).performClick()
        compose.runOnIdle { assertEquals(idea.command, command) }
    }
    @Test fun downwardSwipeDismissesTheClouds() {
        var dismissed = false
        val idea = CommandIdeas.suggest("", java.util.Locale.getDefault().language == "de").first()
        compose.setContent { MaterialTheme { CommandThoughts("", motion = false, onPick = {}, onDismiss = { dismissed = true }) } }
        compose.onNodeWithText(idea.label).performTouchInput { swipe(center, center + Offset(0f, 600f), durationMillis = 500) }
        compose.runOnIdle { assertTrue(dismissed) }
    }
}
