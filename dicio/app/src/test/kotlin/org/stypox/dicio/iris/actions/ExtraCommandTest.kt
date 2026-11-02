package org.stypox.dicio.iris.actions

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class ExtraCommandTest : StringSpec({
    val pairs=listOf(
        Triple("Wie viel Akku habe ich?","What is my battery level?",ExtraKind.BATTERY),
        Triple("pausiere die Musik","pause music",ExtraKind.MEDIA),
        Triple("nächstes Lied","next song",ExtraKind.MEDIA),
        Triple("welches Lied läuft","what is playing",ExtraKind.MEDIA),
        Triple("spiele Musik","play music",ExtraKind.MUSIC),
        Triple("suche mit Brave nach Kotlin","search with Brave for Kotlin",ExtraKind.SEARCH),
        Triple("öffne example.org","open example.org",ExtraKind.WEBSITE),
        Triple("berechne zwei plus drei","calculate two plus three",ExtraKind.CALCULATE),
        Triple("Lies meine WhatsApp Benachrichtigungen","read my WhatsApp notifications",ExtraKind.NOTIFICATIONS))
    pairs.forEach { (de,en,kind) -> "DE/EN extra command pair $de" {
        ExtraCommandParser.parse(de,"de")?.kind shouldBe kind;ExtraCommandParser.parse(en,"en")?.kind shouldBe kind
    } }
    "existing next-track phrases are not stolen by song search" {
        listOf("Spiele den nächsten Titel","play next song","spiele vorheriges Lied").forEach { text ->
            ExtraCommandParser.parse(text,if(text.startsWith("play"))"en" else "de")?.kind shouldBe ExtraKind.MEDIA
        }
    }
    "explicit search engines preserve query as data" {
        val c=ExtraCommandParser.parse("Suche nach Pixel 9 mit Startpage","de")!!
        c.provider shouldBe SearchProvider.STARTPAGE;c.text shouldBe "Pixel 9"
    }
    "app names and message text containing arithmetic are not calculations" {
        ExtraCommandParser.parse("Öffne 5 Plus","de") shouldBe null
        ExtraCommandParser.parse("Rufe 2 Plus 3 an","de") shouldBe null
    }
    "music recognition remains plan only and confirmation words are not global commands" {
        listOf("Erkenne Musik","Welches Lied ist das?","yeah","den ersten").forEach { ExtraCommandParser.parse(it,"de") shouldBe null }
    }
})
