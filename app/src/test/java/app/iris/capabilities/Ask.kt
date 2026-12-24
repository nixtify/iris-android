package app.iris.capabilities

import java.time.Clock
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals

/** One call with the core's checked arguments, through the rules every capability runs under. */
internal fun Capability.ask(vararg args: Pair<String, Any>, locale: Locale = Locale.GERMAN): HostResult =
    runBlocking { Capabilities(setOf(this@ask)).run(action, HostArgs(JSONObject(mapOf(*args)), locale)) }

/** The answer as the core reads it. */
internal fun Capability.said(vararg args: Pair<String, Any>): String = ask(*args).json().toString()

internal fun assertFails(code: HostResult.Code, result: HostResult) = assertEquals(code, (result as? HostResult.Failed)?.code)

/** A clock that stands still, in the zone Android's own data is read in. */
internal fun clockAt(moment: LocalDateTime): Clock = ZoneId.systemDefault().let { Clock.fixed(moment.atZone(it).toInstant(), it) }
