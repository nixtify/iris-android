package org.stypox.dicio.iris.music

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import org.stypox.dicio.iris.actions.ExtraCommandParser
import org.stypox.dicio.iris.actions.ExtraKind
import org.stypox.dicio.iris.language.CommandParaphrases

class MusicLanguageTest : StringSpec({
    listOf("Wie heißt dieses Lied?", "Was ist das für ein Song?", "Kannst du bitte das Lied hier erkennen?", "Erkenne bitte diesen Song", "Identifiziere die Musik", "Welcher Song ist das", "What is this song called?", "Identify this tune", "Start Shazam").forEach { raw ->
        "ambient identification: $raw" {
            MusicCommands.matches(CommandParaphrases.prepare(raw), "de") shouldBe true
        }
    }
    listOf("Wie heißt das aktuelle Lied?", "Welches Lied wird gerade gespielt?", "Welchen Titel höre ich gerade?", "What song is currently playing?").forEach { raw ->
        "metadata is read from media session: $raw" {
            val clean = CommandParaphrases.prepare(raw)
            MusicCommands.matches(clean, "de") shouldBe false
            ExtraCommandParser.parse(clean, "de")?.kind shouldBe ExtraKind.MEDIA
            ExtraCommandParser.parse(clean, "de")?.text shouldBe "query"
        }
    }
    listOf("Öffne Shazam", "Spiele dieses Lied", "Suche nach Musik", "Ruf Song an", "Erkenne den Kontakt").forEach { raw ->
        "non recognition command: $raw" { MusicCommands.matches(CommandParaphrases.prepare(raw), "de") shouldBe false }
    }
})
