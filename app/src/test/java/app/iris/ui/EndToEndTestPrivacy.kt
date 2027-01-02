package app.iris.ui

import android.Manifest
import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.FakeModel
import app.iris.agent.host.FakeCalendar
import app.iris.agent.host.FakeSchool
import app.iris.assistant.Assistant
import app.iris.assistant.Privacy
import app.iris.capabilities.HiltTestApp
import app.iris.core.CoreBridge
import app.iris.history.KeptHistory
import com.anisync.android.data.AppSettings
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.stypox.dicio.iris.memory.ConversationLog
import org.stypox.dicio.iris.memory.SharedTurns
import java.time.LocalDate
import java.util.Locale

/** What a turn leaves behind: the log on the phone, which may be exported, and the recent turns an online AI may see. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HiltTestApp::class)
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
    private fun kept() = ConversationLog.read(context).joinToString { it.user + it.reply + it.net } + SharedTurns.recent()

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

    /** The core opens the first search, the phone's own assistant the second; the answer names what is searched for. */
    @Test fun whatIsSearchedForStaysOutOfTheLog() {
        val answers = listOf("Suche im Internet nach Rückenschmerzen Ursachen", "Google mal Scheidungsanwalt Musterstadt").map { assistant.say(it).text }
        assertTrue("$answers", answers[0].contains("Rückenschmerzen") && answers[1].contains("Scheidungsanwalt"))
        assertFalse(kept(), Regex("Rückenschmerzen|Scheidungsanwalt", RegexOption.IGNORE_CASE).containsMatchIn(kept()))
        assertEquals(List(2) { Privacy.HIDDEN to Privacy.HIDDEN }, SharedTurns.recent().map { it.user to it.reply })
    }

    /** The model repeats in its own words what a tool told it, so the tools it called decide what is kept. */
    @Test fun whatTheModelLookedUpStaysOutOfTheLog() {
        val tomorrow = LocalDate.now().plusDays(1)
        val model = FakeModel(context)
        try {
            model.connect(); assistant = Assistant(context)
            FakeCalendar({}, FakeCalendar.event("Zahnarzt", tomorrow, 15, 16)).install(context)
            model.calls("calendar_show" to JSONObject().put("date", "$tomorrow")); model.says("Morgen um 15 Uhr bist du beim Zahnarzt.")
            assertTrue(assistant.say("Was habe ich morgen vor?").text.contains("Zahnarzt"))
            // it can say it again without a tool, from the conversation
            model.says("Um 15 Uhr beim Zahnarzt, wie gesagt.")
            assertTrue(assistant.say("Und wann genau war das?").text.contains("Zahnarzt"))
            assertFalse(kept(), kept().contains("Zahnarzt"))
            assertEquals(listOf(Privacy.HIDDEN, Privacy.HIDDEN), SharedTurns.recent().map { it.reply })
            // the conversation is kept over a restart, and so the model is still told of the appointment
            assistant = Assistant(context); model.says("Rom.")
            assistant.say("Was ist die Hauptstadt von Italien?")
            assertEquals(Privacy.HIDDEN, SharedTurns.recent().last().reply)
            // an answer without personal data is kept as before
            runBlocking { KeptHistory.of(context).deleteAll() }
            assistant = Assistant(context); model.says("Paris.")
            assistant.say("Was ist die Hauptstadt von Frankreich?")
            assertEquals("Paris.", SharedTurns.recent().last().reply)
        } finally { model.disconnect() }
    }

    @Test fun anAppointmentTheModelWantsToEnterStaysOutOfTheLog() {
        val model = FakeModel(context)
        try {
            model.connect(); assistant = Assistant(context)
            shadowOf(context).grantPermissions(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
            model.calls("calendar_event" to JSONObject().put("title", "Zahnarzt").put("date", LocalDate.now().plusDays(1).toString()).put("time", "15:00"))
            assertTrue(assistant.say("Trag morgen um 15 Uhr den Zahnarzt ein").told.contains("Zahnarzt"))
            model.decides("no"); model.says("Dann nicht.")
            assistant.say("Nein")
            assertFalse(kept(), kept().contains("Zahnarzt"))
        } finally { model.disconnect() }
    }
}
