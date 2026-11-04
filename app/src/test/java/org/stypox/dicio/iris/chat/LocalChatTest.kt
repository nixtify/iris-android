package org.stypox.dicio.iris.chat

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import org.stypox.dicio.iris.agent.PersonaDefaults
import org.stypox.dicio.iris.agent.Situation
import java.time.LocalDate

class LocalChatTest : StringSpec({
    "german small talk" {
        mapOf(
            "Hallo" to ChatKind.GREETING, "Hallo Iris!" to ChatKind.GREETING, "Guten Morgen" to ChatKind.GREETING, "Moin Iris" to ChatKind.GREETING,
            "Wie geht es dir?" to ChatKind.HOW_ARE_YOU, "Wie geht's dir" to ChatKind.HOW_ARE_YOU, "Hallo Iris, wie geht es dir?" to ChatKind.HOW_ARE_YOU,
            "Wie war dein Tag?" to ChatKind.HOW_WAS_DAY, "Wie war dein Tag heute" to ChatKind.HOW_WAS_DAY,
            "Danke" to ChatKind.THANKS, "Vielen Dank!" to ChatKind.THANKS, "Danke dir" to ChatKind.THANKS, "Super, danke" to ChatKind.THANKS,
            "Tschüss" to ChatKind.FAREWELL, "Gute Nacht" to ChatKind.FAREWELL, "Bis später" to ChatKind.FAREWELL,
            "Wer bist du?" to ChatKind.INTRO,
        ).forEach { (input, kind) -> LocalChat.classify(input) shouldBe kind }
    }
    "english small talk" {
        mapOf(
            "Hello" to ChatKind.GREETING, "Hey Iris" to ChatKind.GREETING, "Good morning" to ChatKind.GREETING,
            "How are you?" to ChatKind.HOW_ARE_YOU, "How's it going" to ChatKind.HOW_ARE_YOU, "How was your day?" to ChatKind.HOW_WAS_DAY,
            "Thanks" to ChatKind.THANKS, "Thank you very much" to ChatKind.THANKS, "Goodbye" to ChatKind.FAREWELL, "See you later" to ChatKind.FAREWELL,
            "Who are you?" to ChatKind.INTRO,
        ).forEach { (input, kind) -> LocalChat.classify(input) shouldBe kind }
    }
    "commands are never swallowed by small talk" {
        listOf("Hallo, stell einen Wecker auf sieben", "Danke und wie wird das Wetter morgen", "Wie spät ist es", "Wetter morgen in Köln", "Thanks, set a timer for ten minutes",
            "Hello what is the weather", "Guten Morgen, was steht heute an", "Wie geht es meinem Akku", "Erzähl mir einen Witz", "").forEach { LocalChat.classify(it) shouldBe null }
    }
    "mood answers only count right after Iris asked back" {
        LocalChat.followUp(ChatKind.HOW_ARE_YOU, "gut") shouldBe ChatKind.MOOD_GOOD
        LocalChat.followUp(ChatKind.HOW_WAS_DAY, "Ziemlich stressig") shouldBe ChatKind.MOOD_BAD
        LocalChat.followUp(ChatKind.HOW_WAS_DAY, "es geht") shouldBe ChatKind.MOOD_NEUTRAL
        LocalChat.followUp(ChatKind.HOW_ARE_YOU, "great thanks") shouldBe ChatKind.MOOD_GOOD
        LocalChat.followUp(ChatKind.HOW_ARE_YOU, "not so good") shouldBe ChatKind.MOOD_BAD
        LocalChat.followUp(ChatKind.THANKS, "gut") shouldBe null
        LocalChat.followUp(null, "gut") shouldBe null
        LocalChat.followUp(ChatKind.HOW_ARE_YOU, "stell einen timer") shouldBe null
    }
    "overview requests" {
        val today = LocalDate.of(2026, 11, 4)
        listOf("Gib mir meinen Morgenbericht.", "Was steht heute an?", "Tagesübersicht", "Wie sieht mein Tag heute aus", "What's on today?", "Give me my morning briefing", "Daily overview", "What's on my agenda")
            .forEach { LocalChat.overviewRequest(it)?.day(today) shouldBe today }
        listOf("Wie sieht mein Tag morgen aus?", "Was steht morgen an", "What's on tomorrow", "What does my day look like tomorrow?", "Wie sieht morgen aus")
            .forEach { LocalChat.overviewRequest(it)?.day(today) shouldBe today.plusDays(1) }
        listOf("Guten Morgen", "Wetter morgen in Paris", "Habe ich morgen Zeit", "Wann muss ich morgen aufstehen", "Stell einen Wecker").forEach { LocalChat.overviewRequest(it) shouldBe null }
    }
    "every small talk situation has built-in German and English answers without digits and without invented experiences" {
        for (lang in listOf("de", "en")) {
            val pack = PersonaDefaults.pack(lang)
            ChatKind.entries.forEach { kind ->
                val text = pack.render(kind.situation, emptyMap())
                (text != null && text.isNotBlank()) shouldBe true
                text!!.any { it.isDigit() } shouldBe false
            }
            pack.render(Situation.OVERVIEW, mapOf("date" to "d", "body" to "b"))!!.contains("b") shouldBe true
        }
    }
    "wider everyday small talk in German and English" {
        mapOf(
            "Du bist toll" to ChatKind.COMPLIMENT, "Das war super" to ChatKind.COMPLIMENT, "Gut gemacht" to ChatKind.COMPLIMENT, "Good job" to ChatKind.COMPLIMENT, "You are awesome" to ChatKind.COMPLIMENT,
            "Du bist dumm" to ChatKind.INSULT, "Du verstehst mich nicht" to ChatKind.INSULT, "That was wrong" to ChatKind.INSULT,
            "Ich liebe dich" to ChatKind.LOVE, "I love you" to ChatKind.LOVE,
            "Ich bin müde" to ChatKind.TIRED, "I'm tired" to ChatKind.TIRED, "Mir ist langweilig" to ChatKind.BORED, "I am bored" to ChatKind.BORED,
            "Ich bin traurig" to ChatKind.SAD, "I feel lonely" to ChatKind.SAD, "Ich bin glücklich" to ChatKind.HAPPY,
            "Wie alt bist du" to ChatKind.AGE, "Bist du ein Roboter" to ChatKind.ROBOT, "Are you human" to ChatKind.ROBOT,
            "Wer hat dich gebaut" to ChatKind.CREATOR, "Who made you" to ChatKind.CREATOR, "Was machst du gerade" to ChatKind.DOING, "What's up" to ChatKind.DOING,
            "Entschuldigung" to ChatKind.SORRY, "Sorry" to ChatKind.SORRY, "Hilfe" to ChatKind.HELP, "What can I say" to ChatKind.HELP,
            "Okay" to ChatKind.ACK, "Alles klar" to ChatKind.ACK, "Erzähl mir was" to ChatKind.SUGGEST, "Surprise me" to ChatKind.SUGGEST,
        ).forEach { (input, kind) -> LocalChat.classify(input) shouldBe kind }
        // real commands stay commands
        listOf("Ich bin müde, stell einen Wecker auf sieben", "Du bist toll, spiel Musik", "Hilfe beim Rechnen mit 5 mal 6", "Ok Google").forEach { LocalChat.classify(it) shouldBe null }
    }
    "favorites questions" {
        listOf("Welche Favoriten habe ich", "Hast du meine App-Favoriten", "Zeig mir meine Favoriten", "Welche Aktionen habe ich", "What are my favorites", "Show my actions").forEach { LocalChat.favoritesRequest(it) shouldBe true }
        listOf("Öffne meine Anime App", "Welche Termine habe ich").forEach { LocalChat.favoritesRequest(it) shouldBe false }
    }
    "each small talk situation offers several different answers in both languages" {
        for (lang in listOf("de", "en")) {
            val pack = PersonaDefaults.pack(lang)
            ChatKind.entries.forEach { kind ->
                val answers = (1..200).mapNotNull { pack.render(kind.situation, emptyMap()) }.toSet()
                (answers.size >= 3) shouldBe true
            }
        }
    }
})
