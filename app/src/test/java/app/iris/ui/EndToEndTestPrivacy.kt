package app.iris.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.host.FakeSchool
import app.iris.assistant.Assistant
import app.iris.assistant.Privacy
import app.iris.core.CoreBridge
import com.anisync.android.data.AppSettings
import java.time.LocalDate
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.stypox.dicio.iris.memory.ConversationLog
import org.stypox.dicio.iris.memory.SharedTurns

/** What a turn leaves behind: the log on the phone, which may be exported, and the recent turns an online AI may see. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class EndToEndTestPrivacy {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val school = FakeSchool(context)
    private lateinit var assistant: Assistant

    @Before fun setUp() {
        Locale.setDefault(Locale.GERMAN)
        CoreBridge.reset(); SharedTurns.clear(); ConversationLog.setEnabled(context, true); ConversationLog.clear(context)
        school.signIn()
        school.lessons(school.lesson(LocalDate.now().plusDays(1), 800, 845, "Mathematik"))
        assistant = Assistant(context, AppSettings(context), school.untis)
    }

    @After fun tearDown() { school.signOut(); ConversationLog.setEnabled(context, false); SharedTurns.clear(); CoreBridge.reset() }

    /** Every place that keeps a turn, as one text. */
    private fun kept() = ConversationLog.read(context).joinToString { it.user + it.reply + it.net } + SharedTurns.toJson()

    @Test fun repeatingAPersonalAnswerKeepsItOutOfTheLogToo() {
        val answer = assistant.say("Zeig mir meinen Stundenplan für morgen")
        assertTrue(answer.toString(), answer.toString().contains("Mathe"))
        val again = assistant.say("Sag das nochmal")
        assertTrue(again.text + assistant.lastLogNote(), again.text.contains("Mathe"))
        val third = assistant.say("Sag das nochmal")
        assertTrue(third.text, third.text.contains("Mathe"))
        assertFalse(kept(), kept().contains("Mathe"))
        assertEquals(listOf(Privacy.HIDDEN, Privacy.HIDDEN, Privacy.HIDDEN), SharedTurns.recent().map { it.reply })
    }

    @Test fun irissOwnRemindersAndNotesStayOutOfTheLog() {
        assistant.say("Notiere Zahlencode Fahrradschloss")
        assertTrue(assistant.say("Zeig meine Notizen").toString().contains("Fahrradschloss"))
        assistant.say("Sag das nochmal")
        assertFalse(kept(), kept().contains("Fahrradschloss"))
        // the clock has nothing to hide
        val time = assistant.say("Wie spät ist es")
        assertEquals(time.text, SharedTurns.recent().last().reply)
    }
}
