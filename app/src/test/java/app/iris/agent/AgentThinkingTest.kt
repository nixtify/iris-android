package app.iris.agent

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.stypox.dicio.iris.provider.IrisCloudPreferences
import org.stypox.dicio.iris.provider.VeniceModel
import org.stypox.dicio.iris.provider.VenicePrivacy

/** The one setting for thinking and the three kinds of models: with levels, only on and off, and none at all. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentThinkingTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private fun model(id: String, thinks: Boolean, vararg levels: String) = VeniceModel(id, "Beispiel", VenicePrivacy.PRIVATE, thinks, levels.toList())
    private val levels = model("levels-model", true, "none", "high", "low")
    private val onOff = model("onoff-model", true)
    private val plain = model("plain-model", false)

    @Before fun setUp() = forget()
    @After fun tearDown() = forget()
    private fun forget() = IrisCloudPreferences.forget(context, "thinking", "thinking-lost", "venice-model", "venice-default-listed")
    private fun use(model: VeniceModel) = IrisCloudPreferences.setVeniceModel(context, model)
    private fun state() = Thinking.chosen(context) to Thinking.lost(context)

    @Test fun theChoicesComeFromTheCatalog() {
        assertEquals("no model yet", emptyList<String>(), Thinking.choices(context))
        use(levels); assertEquals(listOf("auto", "off", "high", "low"), Thinking.choices(context))
        use(onOff); assertEquals(listOf("auto", "off", "on"), Thinking.choices(context))
        use(plain); assertEquals(emptyList<String>(), Thinking.choices(context))
        use(VeniceModel("e2ee-example-model", "Beispiel", reasoning = true)); assertEquals(emptyList<String>(), Thinking.choices(context))
        assertEquals("off until the person says otherwise", "off" to "", state())
    }

    @Test fun onlyWhatIsOnOfferCanBeChosen() {
        use(levels)
        Thinking.choose(context, "high"); assertEquals("high" to "", state())
        assertThrows(IllegalArgumentException::class.java) { Thinking.choose(context, "max") }
        assertThrows(IllegalArgumentException::class.java) { Thinking.choose(context, "on") }
        assertEquals("high" to "", state())
    }

    @Test fun aLevelTheNewModelDoesNotHaveIsOffAtOnceAndNamed() {
        use(levels); Thinking.choose(context, "high")
        use(onOff); assertEquals("off" to "high", state())
        // choosing again settles it
        Thinking.choose(context, "on"); assertEquals("on" to "", state())
        // what every model knows stays, also "on", which this one would not be offered anew
        use(levels); assertEquals("on" to "", state())
        assertEquals(listOf("auto", "off", "on", "high", "low"), Thinking.choices(context))
        Thinking.choose(context, "auto"); use(plain); use(onOff); assertEquals("auto" to "", state())
    }

    /** There the page has no setting to say so in, and the core is told nothing about thinking. */
    @Test fun aModelThatCannotThinkLeavesTheLevelAlone() {
        for (between in listOf(plain, VeniceModel("e2ee-example-model", "Beispiel", reasoning = true))) {
            use(levels); Thinking.choose(context, "low"); use(between)
            assertEquals("low" to "", state())
            assertEquals("nothing is sent", "", Thinking.forText(context, hard = true))
            use(levels); assertEquals("low" to "", state())
            use(between); use(onOff); assertEquals("the next one that can think does not have it", "off" to "low", state())
        }
    }

    @Test fun backAtAModelThatHasTheLevelNothingIsLost() {
        use(levels); Thinking.choose(context, "low"); use(onOff)
        assertEquals("off" to "low", state())
        use(levels)
        assertEquals("it stays off, but there is nothing to explain", "off" to "", state())
    }

    /** The core answers for the level a turn began with. */
    @Test fun aLateAnswerDoesNotUndoANewerChoice() {
        use(levels); Thinking.choose(context, "low")
        Thinking.turnOff(context, "high"); assertEquals("low" to "", state())
        Thinking.turnOff(context, "low"); assertEquals("off" to "low", state())
    }

    @Test fun aLevelThatLeavesTheCatalogIsLostToo() {
        use(levels); Thinking.choose(context, "low")
        DefaultModel.learn(context, listOf(model("levels-model", true, "high", "low", "max")))
        assertEquals("low" to "", state())
        DefaultModel.learn(context, listOf(model("levels-model", true, "high")))
        assertEquals("off" to "low", state())
    }

    /** What the core is asked outside a conversation: "" is the model's own way. */
    @Test fun aPlainRequestFollowsTheSameSetting() {
        fun text(setting: String) = IrisCloudPreferences.setThinking(context, setting, "").let { listOf(false, true).map { hard -> Thinking.forText(context, hard) } }
        use(levels)
        assertEquals(listOf("off", "off"), text("off"))
        assertEquals("the lowest, whatever the order", listOf("off", "low"), text("auto"))
        assertEquals(listOf("high", "high"), text("high"))
        assertEquals(listOf("", ""), text("on"))
        assertEquals(listOf("off", "off"), text("max"))
        use(onOff)
        assertEquals(listOf("off", ""), text("auto"))
        use(plain)
        for (setting in listOf("off", "auto", "on")) assertEquals(listOf("", ""), text(setting))
    }

    /** The research model has its own setting, also when it is the same model. */
    @Test fun theResearchModelKeepsItsOwn() {
        use(levels)
        IrisCloudPreferences.setResearchReasoning(context, levels.id, "high")
        Thinking.choose(context, "low")
        assertEquals("high", IrisCloudPreferences.researchReasoning(context, levels.id))
        assertEquals("low", Thinking.chosen(context))
        assertEquals(listOf("", "off", "high", "low"), IrisCloudPreferences.researchReasoningChoices(context, levels.id))
        IrisCloudPreferences.forget(context, "venice-reasoning-${levels.id}")
    }
}
