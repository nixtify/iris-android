package org.stypox.dicio.iris.dialogue

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class DialogReplyTest : StringSpec({
    listOf("ja", "J-A", "Y-A", "Y A", "yeah", "Yep!", "ya", "ja bitte", "yes please", "mach das").forEach { input ->
        "confirmation accepts STT variant $input in an expected yes/no turn" { DialogReply.confirmation(input) shouldBe true }
    }
    listOf("nein", "nee", "nope", "nicht machen", "No thanks", "abbrechen").forEach { input ->
        "negative answer $input" { DialogReply.confirmation(input) shouldBe false }
    }
    listOf("ja aber nicht anrufen", "nicht ja", "vielleicht", "ja nein", "yeah call another person", "Y-A GmbH").forEach { input ->
        "ambiguous or non-answer $input cannot authorize an action" { DialogReply.confirmation(input) shouldBe null }
    }
    mapOf("den ersten" to 1,"die zweite Nummer" to 2,"Kontakt drei" to 3,"Nummer zwei" to 2,
        "nimm den fünften" to 5,"the first one" to 1,"number two" to 2,"3rd" to 3,"2." to 2).forEach { (input,index) ->
        "numbered contact selection $input" { DialogReply.ordinal(input) shouldBe index }
    }
    listOf("eins zwei drei", "den ersten oder zweiten", "0", "-1", "den zwanzigsten oder dritten", "ruf den ersten an").forEach { input ->
        "ambiguous selection $input cannot pick a candidate" { DialogReply.ordinal(input) shouldBe null }
    }
    "dialog state survives failed replies but expires and clears without a worker" {
        var clock=0L;val memory=DialogMemory<String>({clock},1000)
        memory.remember("contacts")
        DialogReply.ordinal("vielleicht") shouldBe null
        memory.current() shouldBe "contacts"
        clock=1000;memory.current() shouldBe null
        memory.remember("new confirmation");memory.clear();memory.current() shouldBe null
    }
    "exact and full token names rank ahead of prefixes and typos" {
        ContactRanking.score("Anna", "Anna") shouldBe 0
        ContactRanking.score("Anna Müller", "Anna") shouldBe 11
        ContactRanking.score("Johanna", "Anna") shouldBe null
        ContactRanking.score("Hans", "a") shouldBe null
        ContactRanking.score("Müller Anna", "anna muller") shouldBe 10
        ContactRanking.score("Anja", "Anna") shouldBe 60
    }
})
