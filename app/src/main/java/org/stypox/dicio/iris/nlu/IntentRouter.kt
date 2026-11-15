package org.stypox.dicio.iris.nlu

import java.time.LocalDate
import java.time.LocalTime
import java.time.Duration

enum class IntentKind { WEATHER, ALARM_SET, ALARM_NEXT, ALARM_LIST, TIMER_SET, TIMER_QUERY, TIMER_CANCEL, CALENDAR_QUERY, CALENDAR_CREATE, TIME, DATE }
enum class WeatherAdvice { JACKET, UMBRELLA }
enum class Clarification { PLACE, PLACE_UNCLEAR, TIME, DURATION, INVALID_TIME, INVALID_DATE }
data class RoutedIntent(val kind: IntentKind, val date: DateSlot? = null, val place: String? = null,
    val time: LocalTime? = null, val duration: Duration? = null, val clarification: Clarification? = null, val advice: Set<WeatherAdvice> = emptySet(), val timerName: String? = null)

/** Rule reading of a sentence, kept ONLY for the guard of the online AI (does a question need a phone function?). The assistant itself is decided by
 * the network. The reading is the Rust core's (`iris_nlu::router`). */
object IntentRouter {
    fun route(input: String, language: String, today: LocalDate = LocalDate.now()): RoutedIntent? =
        NluCore.routed(uniffi.iris_ffi.nluRoute(input, language, today.toString()))
}
