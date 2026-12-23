package app.iris.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.assistant.Steps
import app.iris.skills.localized
import com.anisync.android.R
import java.io.File
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The words beside the ring while Iris works. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentStepsTest {
    private val german = ApplicationProvider.getApplicationContext<Application>().localized(Locale.GERMAN)

    @Test fun aStepIsCalledTheSameForTheModelAndForTheBrain() {
        for ((names, word) in mapOf(
            listOf("school.homework", "school_homework") to "Hausaufgaben",
            listOf("school.timetable", "school_timetable", "school.next_lesson") to "Stundenplan",
            listOf("task.show", "tasks_list") to "Aufgaben",
            listOf("weather.show", "weather") to "Wetter",
            listOf("navigation.start", "navigation") to "Route",
        )) names.forEach { assertEquals(it, word, Steps.of(it)?.let(german::getString)) }
        listOf("flashlight.set", "app.open", "unknown.action").forEach { assertNull(it, Steps.of(it)) }
    }

    /** One short noun: no sentence, no name of a service or provider, and nothing about waiting. */
    @Test fun everyWordIsShortAndNamesNoService() {
        val actions = File("../core/modules").listFiles()!!.filter { it.isDirectory }.flatMap { module ->
            Regex("^id = \"([a-z_]+\\.[a-z_]+)\"$", RegexOption.MULTILINE).findAll(File(module, "module.toml").readText()).map { it.groupValues[1] }
        }
        val words = actions.mapNotNull(Steps::of).toSet() + R.string.step_web
        assertTrue("${words.size}", words.size > 10)
        val never = Regex("(?i)server|lumo|venice|openrouter|untis|kiyori|denkt|wartet|wird|thinking|waiting|asking|…|\\.")
        for (locale in listOf(Locale.GERMAN, Locale.ENGLISH)) (words + R.string.step_working).forEach { id ->
            val word = ApplicationProvider.getApplicationContext<Application>().localized(locale).getString(id)
            assertFalse(word, never.containsMatchIn(word))
            assertTrue(word, word.length <= 20)
        }
    }
}
