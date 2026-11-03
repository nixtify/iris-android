package org.stypox.dicio.iris.lumo

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import org.json.JSONArray
import org.stypox.dicio.iris.language.CommandParaphrases
import org.stypox.dicio.iris.nlu.IntentKind
import org.stypox.dicio.iris.nlu.IntentRouter
import java.time.LocalDate

/** Sanitized genuine normal-webclient output; this does not claim Android device execution. */
class LumoRecordedFramesTest : StringSpec({
    val cases = JSONArray(LumoRecordedFramesTest::class.java.classLoader!!.getResource("lumo/live-browser-cases.json")!!.readText())
    for (index in 0 until cases.length()) {
        ("recorded live Lumo response routes safely: " + index) {
            val sample = cases.getJSONObject(index)
            val frame = sample.getJSONObject("frame")
            sample.getBoolean("request_matched") shouldBe true
            val reply = LumoProtocol.parse(frame.toString(), frame.getString("request"), setOf("weather", "current_time", "alarm"))
            when (index) {
                0 -> {
                    val tool = reply as LumoReply.Tool
                    tool.skill shouldBe "current_time"
                    IntentRouter.route(CommandParaphrases.prepare(tool.command), "de")!!.kind shouldBe IntentKind.TIME
                    sample.getBoolean("native_function_call") shouldBe true
                }
                1 -> {
                    val tool = reply as LumoReply.Tool
                    tool.skill shouldBe "weather"
                    val route = IntentRouter.route(CommandParaphrases.prepare(tool.command), "de", LocalDate.of(2026,11,3))!!
                    route.kind shouldBe IntentKind.WEATHER
                    route.place shouldBe "Paris"
                    route.date!!.date shouldBe LocalDate.of(2026,11,4)
                    sample.getBoolean("native_function_call") shouldBe true
                }
                2 -> reply shouldBe LumoReply.Ask(LumoSlot.TIME)
            }
        }
    }
})
