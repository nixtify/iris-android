package org.stypox.dicio.iris.lumo

import io.kotest.core.spec.style.StringSpec

class LumoRequestRunnerTest : StringSpec({
    for ((name, body) in LumoRequestCases.all) name { body() }
})
