package app.iris.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import app.iris.ui.SetupStage.Companion.KEY
import app.iris.ui.motion.MotionLevel
import com.anisync.android.R
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Every page of setup as it looks, light and dark, German and English; the way on is always in sight and nothing in it is cut off. */
abstract class SetupPictures(fontScale: Float) {
    @get:Rule(order = 0) val font = object : ExternalResource() {
        override fun before() = RuntimeEnvironment.setFontScale(fontScale)
        override fun after() = RuntimeEnvironment.setFontScale(1f)
    }
    @get:Rule(order = 1) val compose = createAndroidComposeRule<ComponentActivity>()
    internal lateinit var stage: SetupStage

    @Before fun setUp() { stage = SetupStage(compose).also { it.setUp() } }
    @After fun tearDown() = stage.tearDown()

    /** The buttons at the bottom: whole, big enough, and their text complete. */
    private fun wayOn(vararg buttons: Int) = buttons.forEach { id ->
        val button = compose.onAllNodes(hasText(stage.text(id)) and hasClickAction()).onFirst().assertIsDisplayed()
        val bounds = button.getUnclippedBoundsInRoot(); val screen = compose.onNode(isRoot()).getUnclippedBoundsInRoot()
        assertTrue("${stage.text(id)} at $bounds of $screen", bounds.top >= 0.dp && bounds.bottom <= screen.bottom && bounds.bottom - bounds.top >= 56.dp - 1.dp)
        val texts = mutableListOf<TextLayoutResult>()
        compose.onAllNodesWithText(stage.text(id), useUnmergedTree = true).onFirst().fetchSemanticsNode().config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(texts)
        assertFalse("${stage.text(id)} is cut off", texts.single().isLineEllipsized(0))
    }

    /** The page from the top, and what is below the fold, screen by screen. */
    private fun take(name: String, vararg buttons: Int) {
        wayOn(*buttons); stage.picture("setup-$name")
        for (screen in 1..9) {
            val before = stage.shot()
            val same = { val now = stage.shot(); now.sameAs(before).also { now.recycle(); before.recycle() } }
            compose.onNode(isRoot()).performTouchInput { swipeUp(startY = height * .7f, endY = height * .2f, durationMillis = 600) }
            stage.settle(); wayOn(*buttons)
            if (same()) break
            stage.picture("setup-$name-below$screen")
        }
    }

    protected fun pictures(name: String, dark: Boolean) {
        val next = R.string.onboarding_continue; val without = R.string.setup_ai_without
        stage.dark = dark; stage.addSpeech(); stage.open()
        take("$name-1-welcome", R.string.onb_welcome_cta)
        stage.tap(R.string.onb_welcome_cta); take("$name-2-ai", next, without)
        stage.tap(next); stage.picture("setup-$name-2-ai-key")
        compose.onNode(hasSetTextAction()).performTextReplacement(KEY); stage.settle(); stage.tap(R.string.ai_key_save)
        stage.picture("setup-$name-2-ai-question"); stage.tap(R.string.ai_consent_allow); stage.waitFor(R.string.setup_key_valid)
        take("$name-2-ai-on", next, without)
        stage.tap(next); take("$name-3-speech", next)
        stage.tap(next); take("$name-4-ring", next)
        stage.tap(next); take("$name-5-done", R.string.onb_done_cta)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestSetupPictures : SetupPictures(1f) {
    @Config(qualifiers = "de-rDE-w393dp-h850dp-xhdpi") @Test fun german() = pictures("de-light", dark = false)
    @Config(qualifiers = "en-rUS-w393dp-h850dp-xhdpi") @Test fun english() = pictures("en-dark", dark = true)

    /** One way through, frame by frame, with full motion. */
    @Config(qualifiers = "de-rDE-w393dp-h850dp-hdpi")
    @Test fun film() {
        stage.motion = MotionLevel.FULL; stage.addSpeech(); stage.open()
        var frame = 0
        compose.mainClock.autoAdvance = false
        fun roll(ms: Int) = repeat(ms / FRAME_MS) { compose.mainClock.advanceTimeBy(FRAME_MS.toLong()); stage.picture("setup-film-%04d".format(frame++)) }
        stage.quiet = { roll(1200) }
        roll(1600)
        stage.tap(R.string.onb_welcome_cta); stage.tap(R.string.onboarding_continue)
        compose.onNode(hasSetTextAction()).performTextReplacement(KEY); roll(600)
        stage.tap(R.string.ai_key_save); stage.tap(R.string.ai_consent_allow)
        compose.waitUntil(10_000) { stage.shows(R.string.setup_key_valid) }; roll(1200)
        stage.tap(R.string.onboarding_continue); stage.tap(R.string.onb_perm_mic)
        stage.tap(R.string.onboarding_continue); stage.tap(R.string.onb_perm_notifications); stage.makeAssistant(); stage.switchAppAndReturn()
        stage.tap(R.string.onboarding_continue); stage.tap(R.string.onb_done_cta)
    }

    private companion object { const val FRAME_MS = 66 }
}

/** The same at 320 dp with 160 % text. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestSetupPicturesLarge : SetupPictures(1.6f) {
    @Config(qualifiers = "de-rDE-w320dp-h640dp-xhdpi") @Test fun german() = pictures("de-dark-320-160", dark = true)
    @Config(qualifiers = "en-rUS-w320dp-h640dp-xhdpi") @Test fun english() = pictures("en-light-320-160", dark = false)
}
