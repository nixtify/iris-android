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

/** The words beside the ring while Iris works: the app's for what the phone does alone, the core's for what the model does. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentStepsTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    /** What the Brain's functions are to the core. */
    private val functions = mapOf(
        "school_homework" to "school.homework", "school_exams" to "school.exams", "school_messages" to "school.messages", "school_timetable" to "school",
        "weather" to "weather", "day_overview" to "day", "calendar_query" to "calendar", "tasks_list" to "task", "anime_airing" to "anime",
        "lyrics" to "lyrics", "song_recognize" to "song", "navigation" to "navigation",
    )

    /** The words of all of the core's modules. */
    private fun core(language: String): Map<String, String> = File("../core/modules").listFiles()!!.map { File(it, "lang/$language.toml") }.filter { it.exists() }.flatMap { file ->
        file.readLines().dropWhile { it != "[steps]" }.drop(1).takeWhile { !it.startsWith("[") }.mapNotNull { Regex("^\"?([a-z_.]+)\"? = \"(.+)\"$").find(it)?.destructured?.let { (id, word) -> id to word } }
    }.toMap()

    @Test fun aStepIsCalledTheSameForTheModelAndForTheBrain() {
        for (locale in listOf(Locale.GERMAN, Locale.ENGLISH)) {
            val core = core(locale.language)
            assertTrue("${core.size}", core.size > 30)
            assertEquals(functions.mapValues { core[it.value] }, functions.mapValues { Steps.of(it.key)?.let(context.localized(locale)::getString) })
        }
        listOf("flashlight_on", "open_app", "unknown").forEach { assertNull(it, Steps.of(it)) }
    }

    /** One short noun: no sentence, no name of a service or provider, and nothing about waiting. */
    @Test fun everyWordIsShortAndNamesNoService() {
        val never = Regex("(?i)server|lumo|venice|openrouter|untis|kiyori|genius|denkt|wartet|wird|thinking|waiting|asking|…|\\.")
        for (locale in listOf(Locale.GERMAN, Locale.ENGLISH)) {
            val own = (functions.keys.mapNotNull(Steps::of) + R.string.step_web + R.string.step_research + R.string.step_working).map(context.localized(locale)::getString)
            for (word in own + core(locale.language).values) { assertFalse(word, never.containsMatchIn(word)); assertTrue(word, word.length <= 20) }
        }
    }
}
