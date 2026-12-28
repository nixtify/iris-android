package app.iris.capabilities

import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.TestKeystore
import app.iris.assistant.ChatCard
import app.iris.assistant.Conversation
import app.iris.assistant.DayAnswers
import app.iris.capabilities.task.TaskShow
import app.iris.skills.CalDavTasks
import app.iris.skills.TasksChoice
import app.iris.skills.TasksOrg
import com.anisync.android.data.AppSettings
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver

/** The open tasks of an invented task server and an invented Tasks app. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentTasksTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val show = TaskShow(context)
    private val today = LocalDate.now()
    private var code = 207
    private var body = ""
    private var down = false

    @Before fun begin() {
        Locale.setDefault(Locale.GERMAN)
        TestKeystore.install()
        Capabilities.forTests = Capabilities(setOf(show))
        CalDavTasks.clientForTests = OkHttpClient.Builder().addInterceptor { chain ->
            if (down) throw IOException()
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("").body(body.toResponseBody()).build()
        }.build()
        CalDavTasks(context).save("https://aufgaben.example.org/liste", "max.muster", "example-password")
    }

    @After fun end() { Capabilities.forTests = null; CalDavTasks.clientForTests = null; CalDavTasks(context).clear(); TasksChoice.set(context, false) }

    private fun todo(title: String, due: LocalDate? = null) = "BEGIN:VTODO\nSUMMARY:$title\n" + (due?.let { "DUE;VALUE=DATE:${it.toString().replace("-", "")}\n" } ?: "") + "END:VTODO\n"
    private fun answer(text: String, locale: Locale = Locale.GERMAN) = runBlocking { DayAnswers(context, Conversation(AppSettings(context))).tasks(text, locale) }

    @Test fun theServersTasksComeWithTheirDayAndCanBeNarrowedToIt() {
        body = todo("Müll", today.plusDays(1)) + todo("Lesen") + todo("Putzen", today.plusDays(3))
        val rubbish = """{"title":"Müll","due":"${today.plusDays(1)}","done":false}"""; val cleaning = """{"title":"Putzen","due":"${today.plusDays(3)}","done":false}"""
        assertEquals("""{"ok":true,"tasks":[$rubbish,$cleaning,{"title":"Lesen","due":null,"done":false}]}""", show.said())
        assertEquals("""{"ok":true,"tasks":[$rubbish]}""", show.said("date" to "${today.plusDays(1)}"))
        assertEquals("""{"ok":true,"tasks":[$rubbish,$cleaning]}""", show.said("date" to "$today", "days" to 7))
        assertEquals("""{"ok":true,"tasks":[]}""", show.said("date" to "$today"))
        assertEquals("tapping a card opens the Tasks app, which does not have these", emptyList<ChatCard>(), show.ask().cards)
    }

    @Test fun ofMoreThanFitTheLongestDueAreKept() {
        body = todo("Irgendwann") + (1..35).joinToString("") { todo("Aufgabe $it", today.plusDays(it.toLong())) } + todo("Heute", today) + todo("Gestern", today.minusDays(1))
        val shown = show.ask().json().getJSONArray("tasks").objects().map { it.getString("title") }
        assertEquals(listOf("Gestern", "Heute") + (1..28).map { "Aufgabe $it" }, shown)
    }

    @Test fun aServerThatDoesNotAnswerNeverReadsAsNothingToDo() {
        fun says(expected: HostResult.Code, message: String) = show.ask().let { assertFails(expected, it); assertEquals(message, (it as HostResult.Failed).message) }
        code = 401; says(HostResult.Code.DENIED, "Der Aufgabenserver hat die Anmeldung abgelehnt.")
        code = 403; says(HostResult.Code.DENIED, "Der Aufgabenserver hat das abgelehnt. Ist die Adresse eine Aufgabenliste?")
        code = 500; says(HostResult.Code.FAILED, "Der Aufgabenserver hat in einer Form geantwortet, die ich nicht nutzen kann.")
        down = true; says(HostResult.Code.FAILED, "Ich habe den Aufgabenserver nicht erreicht.")
        CalDavTasks(context).clear(); says(HostResult.Code.UNAVAILABLE, "Es ist kein Aufgabenserver eingerichtet. Richte einen unter Einstellungen, Fähigkeiten ein.")
    }

    @Test fun theTasksAppAnswersOnceTheUserChoseIt() {
        tasksApp()
        body = todo("Vom Server")
        assertTrue("Vom Server" in show.said())
        TasksChoice.set(context, true)
        assertFails(HostResult.Code.DENIED, show.ask())
        assertEquals("Erlaube den Tasks.org-Zugriff".take(7), answer("Welche Aufgaben habe ich in Tasks?").text.take(7))
        shadowOf(context).grantPermissions(TasksOrg.PERMISSION)
        val result = show.ask()
        assertEquals("""{"ok":true,"tasks":[{"title":"Müll","due":"$today","done":false},{"title":"Lesen","due":null,"done":false}]}""", result.json().toString())
        assertEquals(listOf(7L, 8L), (result.cards.single() as ChatCard.Tasks).items.map { it.id })
        assertEquals(1, show.ask("date" to "$today").json().getJSONArray("tasks").length())
    }

    @Test fun thePhoneSaysTheSameWithoutTheModel() {
        assertEquals(false, answer("Welche Aufgaben habe ich in Tasks?").ok)
        TasksChoice.set(context, true)
        body = todo("Müll") + todo("Lesen")
        val server = answer("Welche Aufgaben habe ich in Tasks?")
        assertEquals("• Müll\n• Lesen", server.text); assertNull(server.card)
        assertEquals("Keine offenen Aufgaben für diese Auswahl.", answer("Welche Aufgaben habe ich morgen in Tasks?").text)
        assertEquals("You have 2 open tasks. Müll. Lesen", answer("Which tasks do I have?", Locale.ENGLISH).spoken)
        code = 401
        assertEquals("The task server rejected the login.", answer("Which tasks do I have?", Locale.ENGLISH).text)
    }

    /** The Tasks app with one task due today and one without a day. */
    private fun tasksApp() {
        shadowOf(context.packageManager).addOrUpdateProvider(ProviderInfo().apply { packageName = "org.tasks"; name = "Tasks"; authority = "org.tasks" })
        ShadowContentResolver.registerProviderInternal("org.tasks", object : ContentProvider() {
            override fun onCreate() = true
            override fun query(uri: Uri, columns: Array<String>?, selection: String?, args: Array<String>?, sort: String?): Cursor =
                MatrixCursor(arrayOf("_id", "title", "completed", "dueDate")).apply {
                    addRow(arrayOf<Any>(7L, "Müll", 0L, today.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())); addRow(arrayOf<Any>(8L, "Lesen", 0L, 0L))
                }
            override fun getType(uri: Uri): String? = null
            override fun insert(uri: Uri, values: ContentValues?): Uri? = null
            override fun update(uri: Uri, values: ContentValues?, where: String?, args: Array<String>?) = 0
            override fun delete(uri: Uri, where: String?, args: Array<String>?) = 0
        })
    }
}
