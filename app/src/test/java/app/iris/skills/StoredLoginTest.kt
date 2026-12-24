package app.iris.skills

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.TestKeystore
import app.iris.agent.host.FakeSchool
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.stypox.dicio.iris.untis.UntisPrefs

/** A server that refused the stored login is remembered until the login is another one. Everything in it is invented. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class StoredLoginTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val school = FakeSchool(context)
    private val tasks = CalDavTasks(context)

    @After fun clear() { school.signOut(); tasks.clear(); CalDavTasks.clientForTests = null }

    @Test fun theSchool() {
        val refused = { UntisPrefs.login(context).refused }
        school.signIn(); val works = school.answers.getValue("authenticate")
        runBlocking { school.untis.check() }; assertEquals(false, refused())
        school.answers["authenticate"] = """{"error":{"code":-8504}}"""
        runBlocking { school.untis.check() }; assertEquals(true, refused())
        school.signIn(); assertEquals("another password", false, refused())
        runBlocking { school.untis.check() }; assertEquals(true, refused())
        school.answers["authenticate"] = works
        runBlocking { school.untis.check() }; assertEquals("the user asked, and it works again", false, refused())
        school.answers["authenticate"] = """{"error":{"code":-32601}}"""
        runBlocking { school.untis.check() }; assertEquals("access switched off is not a wrong password", false, refused())
    }

    @Test fun theTaskServer() {
        TestKeystore.install()
        var code = 401
        CalDavTasks.clientForTests = OkHttpClient.Builder().addInterceptor { chain ->
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("").body("<multistatus/>".toResponseBody()).build()
        }.build()
        fun ask() = runBlocking { tasks.open() }
        fun save() = tasks.save("https://tasks.example.org/list", "max.muster", "example-password")
        save(); ask(); assertEquals(true, tasks.login.refused)
        save(); assertEquals("another password", false, tasks.login.refused)
        code = 500; ask(); assertEquals("a broken server is not a wrong password", false, tasks.login.refused)
        code = 401; ask(); code = 207; ask(); assertEquals("it works again", false, tasks.login.refused)
    }
}
