package app.iris.agent.host

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.core.WatchedPhone
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uniffi.iris_ffi.Phone

/** What a turn remembers of the things the core did with the phone, for the case that the core fails in the middle. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentWatchedPhoneTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val all = Phone::class.java.methods.filter { Modifier.isAbstract(it.modifiers) }
    private val reads = setOf("nowMs", "zone", "setting", "hasCapability", "asksFirst", "agentText", "taskLists", "alarmState", "nowPlaying", "notifications", "entries", "entry")

    /** Calls [function] on a phone that does what [answer] says; begun and worked, as the turn knows it afterwards. */
    private fun after(function: Method, answer: () -> Any?): Pair<Boolean, Boolean> {
        val phone = Proxy.newProxyInstance(Phone::class.java.classLoader, arrayOf(Phone::class.java)) { _, _, _ -> answer() } as Phone
        val turn = HostTurn(context, "de")
        val args = function.parameterTypes.map { if (it == String::class.java) "x" else error("a parameter this test does not know: $it") }
        try { function.invoke(WatchedPhone(phone) { turn }, *args.toTypedArray()) } catch (e: InvocationTargetException) { if (e.targetException !is IllegalStateException) throw e }
        return turn.acted to turn.succeeded
    }

    private fun good(function: Method): Any? = when (function.returnType) {
        java.lang.Boolean.TYPE, java.lang.Boolean::class.java -> true
        java.lang.Long.TYPE, java.lang.Long::class.java -> 1L
        String::class.java -> """{"ok":true}"""
        else -> null
    }

    private fun check(expected: Pair<Boolean, Boolean>, functions: List<Method>, answer: (Method) -> Any?) =
        assertEquals(functions.associate { it.name to expected }, functions.associate { it.name to after(it) { answer(it) } })

    /** A new function of the phone fails here until it is listed in [WatchedPhone] or among the [reads]. */
    @Test fun everythingThatChangesSomethingCountsAndReadingDoesNot() {
        val (reading, changing) = all.partition { it.name in reads }
        assertEquals(reads, reading.map { it.name }.toSet())
        check(false to false, reading, ::good)
        check(true to true, changing, ::good)
    }

    @Test fun whatThrowsWasBegunButIsNotKnownToHaveWorked() = check(true to false, all.filter { it.name !in reads }) { error("example") }

    @Test fun whatSaysThatItFailedDidNotWork() {
        val refusing = mapOf(
            "call" to """{"ok":false,"error":"failed"}""", "device" to """{"ok":false,"error":"denied"}""",
            "createTask" to null, "createEvent" to null, "setAlarm" to null,
            "deleteEntry" to false, "schedule" to false, "showAlarms" to false, "restore" to false, "replyTo" to false,
        )
        val functions = all.filter { it.name in refusing }
        assertEquals(refusing.size, functions.size)
        check(true to false, functions) { refusing[it.name] }
    }

    /** An alarm handed to the clock app without a receipt is on its way. */
    @Test fun anAlarmWithoutAReceiptWorked() = check(true to true, all.filter { it.name == "setAlarm" }) { false }
}
