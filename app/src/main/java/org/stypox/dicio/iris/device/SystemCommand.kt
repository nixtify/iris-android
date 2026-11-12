package org.stypox.dicio.iris.device

import org.stypox.dicio.iris.nlu.nluRegex as commandRegex

import org.stypox.dicio.iris.dialogue.DialogReply

enum class SystemPanel { WIFI, INTERNET, MOBILE_DATA, AIRPLANE, BLUETOOTH, SOUND, LOCATION, NFC, BATTERY_SAVER, DISPLAY }
data class SystemCommand(val panel: SystemPanel,val query: Boolean=false)
object SystemCommands {
    fun parse(raw: String,language: String): SystemCommand? {
        if(language !in setOf("de","en"))return null
        val text=DialogReply.normalize(raw).replace(commandRegex("\\b(wlan|wifi|bluetooth|internet)einstellungen?\\b"),"$1 einstellungen")
        val subject=when {
            commandRegex("\\b(?:wlan|w lan|wi fi|wifi)\\b").containsMatchIn(text)->SystemPanel.WIFI
            commandRegex("\\b(?:mobile daten|mobilen daten|mobile data|cellular data)\\b").containsMatchIn(text)->SystemPanel.MOBILE_DATA
            commandRegex("\\b(?:flugmodus|airplane mode|flight mode)\\b").containsMatchIn(text)->SystemPanel.AIRPLANE
            commandRegex("\\bbluetooth\\b").containsMatchIn(text)->SystemPanel.BLUETOOTH
            commandRegex("\\b(?:internet|netzwerk|network)\\b").containsMatchIn(text)->SystemPanel.INTERNET
            commandRegex("\\b(?:lautstärke|lautstaerke|volume|sound settings)\\b").containsMatchIn(text)->SystemPanel.SOUND
            commandRegex("\\b(?:standort|ortung|gps|location)\\b").containsMatchIn(text)->SystemPanel.LOCATION
            commandRegex("\\bnfc\\b").containsMatchIn(text)->SystemPanel.NFC
            commandRegex("\\b(?:energiesparmodus|battery saver|power saving)\\b").containsMatchIn(text)->SystemPanel.BATTERY_SAVER
            commandRegex("\\b(?:helligkeit|brightness|display settings)\\b").containsMatchIn(text)->SystemPanel.DISPLAY
            else->null
        } ?: return null
        if(!commandRegex("^(?:schalte?|mach|mache|stell|stelle|öffne|zeige|zeig|turn|switch|enable|disable|aktiviere|deaktiviere|open|show|ist|is|sind|are|wie|what)\\b").containsMatchIn(text))return null
        if(commandRegex("^(?:öffne|open|show|zeige|zeig)\\b").containsMatchIn(text)) {
            val residue=text.replace(commandRegex("\\b(?:öffne|open|show|zeige|zeig|die|das|den|the|for|für|einstellung|einstellungen|setting|settings|wlan|w|lan|wi|fi|wifi|internet|mobile|mobilen|daten|data|cellular|flugmodus|airplane|flight|mode|bluetooth|ton|sound|lautstärke|lautstaerke|volume|standort|ortung|gps|location|nfc|energiesparmodus|battery|saver|power|saving|helligkeit|brightness|display)\\b"),"").trim()
            if(residue.isNotEmpty())return null
        }
        val query=commandRegex("^(?:ist|is|sind|are)\\b").containsMatchIn(text)
        return SystemCommand(subject,query)
    }
}
