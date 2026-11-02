package org.stypox.dicio.iris.device

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class SystemCommandsTest : StringSpec({
    mapOf("Schalte WLAN aus" to SystemPanel.WIFI,"turn off Wi-Fi" to SystemPanel.WIFI,
        "Schalte mobile Daten aus" to SystemPanel.MOBILE_DATA,"enable airplane mode" to SystemPanel.AIRPLANE,
        "Schalte Flugmodus an" to SystemPanel.AIRPLANE,"Öffne Bluetooth" to SystemPanel.BLUETOOTH).forEach { (s,p) ->
        "setting request $s maps to a panel, not a fabricated toggle result" { SystemCommands.parse(s,if(s.startsWith("turn") || s.startsWith("enable"))"en" else "de")?.panel shouldBe p }
    }
    "readable state requests remain distinct from toggle requests" {
        SystemCommands.parse("Ist WLAN an?","de")!!.query shouldBe true
        SystemCommands.parse("Schalte WLAN aus","de")!!.query shouldBe false
        SystemCommands.parse("meine Webseite über WLAN","de") shouldBe null
        SystemCommands.parse("Öffne WiFi Analyzer","de") shouldBe null
    }
})
