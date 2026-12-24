package app.iris.agent

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What an update makes of the settings of version 1.3 and before. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentSettingsMigrationTest {
    private val store = ApplicationProvider.getApplicationContext<Application>().getSharedPreferences("migration-test", Context.MODE_PRIVATE)

    @Before fun setUp() { store.edit().clear().commit() }

    private fun mode() = store.getString("ai-mode", null)

    @Test fun everyStepOfTheSliderBecomesItsMode() {
        for ((level, mode) in mapOf(1 to "balanced", 2 to "balanced", 3 to "ai_first", 4 to "mostly_ai")) {
            store.edit().clear().putInt("ai-level", level).putBoolean("cloud-first", true).commit()
            AiSettingsMigration.run(store)
            assertEquals("step $level", mode, mode())
            assertFalse(store.contains("ai-level") || store.contains("cloud-first"))
        }
    }

    /** No mode is written, so whoever never moved the slider has the default, "Only AI". */
    @Test fun whoNeverMovedTheSliderGetsTheDefault() {
        store.edit().putString("provider", "VENICE").putBoolean("or-consent", true).commit()
        AiSettingsMigration.run(store)
        assertNull(mode())
    }

    @Test fun aSecondStartChangesNothing() {
        store.edit().putInt("ai-level", 2).commit()
        AiSettingsMigration.run(store)
        // the user chooses another one, and an old value turns up again (a restored backup)
        store.edit().putString("ai-mode", "only_ai").putInt("ai-level", 4).commit()
        val before = store.all.toMap()
        AiSettingsMigration.run(store)
        assertEquals(before, store.all)
        assertEquals("only_ai", mode())
    }

    /** Whoever approved the encrypted model's runtime decided for it, although they never opened the list of models. */
    @Test fun anApprovedEncryptedModelStays() {
        AiSettingsMigration.run(store)
        assertFalse(store.contains("venice-model"))
        store.edit().clear().putString("venice-trust-e2ee-gemma-4-26b-a4b-uncensored-p", "a".repeat(64)).commit()
        AiSettingsMigration.run(store)
        assertEquals("e2ee-gemma-4-26b-a4b-uncensored-p", store.getString("venice-model", null))
    }

    @Test fun aModelTheUserPickedStays() {
        store.edit().putString("venice-model", "example-model").putString("venice-trust-e2ee-gemma-4-26b-a4b-uncensored-p", "a".repeat(64)).commit()
        AiSettingsMigration.run(store)
        assertEquals("example-model", store.getString("venice-model", null))
    }

    /** What version 1 left behind at Venice: a value per model. Null: whatever was never set. */
    private fun thinkingFrom(old: String?, model: String? = "example-model", efforts: String = "low,high"): String? {
        store.edit().clear().putInt("settings-version", 1).putString("venice-model", model).putBoolean("venice-thinks-example-model", true)
            .putString("venice-efforts-example-model", efforts).putString("venice-reasoning-example-model", old).commit()
        AiSettingsMigration.run(store)
        return store.getString("thinking", null)
    }

    @Test fun howMuchTheModelThoughtStays() {
        assertEquals("off", thinkingFrom("off"))
        assertEquals("the model's own way", "on", thinkingFrom(""))
        assertEquals("high", thinkingFrom("high"))
        assertEquals("a level the model does not have", "off", thinkingFrom("max"))
        assertEquals("off", thinkingFrom("high", efforts = ""))
        assertNull("never set: the default, off", thinkingFrom(null))
        assertNull("another model's value says nothing about this one", thinkingFrom("high", model = "other-model"))
    }

    @Test fun theDefaultModelsValueCountsWhenNoneWasPicked() {
        store.edit().putInt("settings-version", 1).putString("venice-reasoning-qwen-4-35b-a3b", "").commit()
        AiSettingsMigration.run(store)
        assertEquals("on", store.getString("thinking", null))
    }

    @Test fun aSecondStartLeavesTheNewSettingAlone() {
        thinkingFrom("high")
        store.edit().putString("thinking", "auto").commit()
        val before = store.all.toMap()
        AiSettingsMigration.run(store)
        assertEquals(before, store.all)
        assertEquals("a research model of its own still finds its value", "high", store.getString("venice-reasoning-example-model", null))
    }

    /** Version 1 is not run again: a mode chosen since stays, and so does the model. */
    @Test fun fromVersionOneOnlyTheNewStepRuns() {
        store.edit().putInt("settings-version", 1).putString("ai-mode", "only_ai").putInt("ai-level", 4).commit()
        AiSettingsMigration.run(store)
        assertEquals("only_ai", mode())
        assertEquals(AiSettingsMigration.VERSION, store.getInt("settings-version", 0))
    }
}
