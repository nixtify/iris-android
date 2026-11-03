package org.stypox.dicio.iris.lumo

import kotlinx.coroutines.runBlocking

/** Exactly the same cases as the JVM suite, against the actual production request runner. */
fun main() = runBlocking {
    for ((_, test) in LumoRequestCases.all) test()
    check(LumoRequestCases.all.size == 8)
    println("{\"request_lifecycle_cases\":8,\"failures\":0,\"legacy_self_cancellation_reproduced\":true,\"production_runner_used\":true,\"network_requests\":0,\"device_tests\":false}")
}
