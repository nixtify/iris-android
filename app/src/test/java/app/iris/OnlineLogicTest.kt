package app.iris

import app.iris.skills.LyricsCommands
import app.iris.skills.TranslationCommands
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class OnlineLogicTest : StringSpec({
    "lyrics requests" {
        LyricsCommands.parse("Liedtext von Bohemian Rhapsody", "de") shouldBe "Bohemian Rhapsody"
        LyricsCommands.parse("lyrics for Yesterday", "en") shouldBe "Yesterday"
        LyricsCommands.parse("Wie wird das Wetter", "de") shouldBe null
    }
    "translation requests" {
        val r = TranslationCommands.parse("Übersetze guten Morgen ins Englische", "de")!!
        r.text shouldBe "guten Morgen"
        TranslationCommands.languageCode(r.target!!) shouldBe "en"
        val e = TranslationCommands.parse("how do you say thank you in Spanish", "en")!!
        e.text shouldBe "thank you"
        TranslationCommands.languageCode(e.target!!) shouldBe "es"
        TranslationCommands.parse("übersetze hallo", "de")!!.target shouldBe null
        TranslationCommands.parse("wie sagt man das in der Schule", "de") shouldBe null
    }
})

class DeviceLogTest : StringSpec({
    "sentences from the real device log" {
        app.iris.skills.AppOpenCommands.parse("Open WhatsApp.") shouldBe "WhatsApp"
        app.iris.skills.AppOpenCommands.parse("Open Untis mobile") shouldBe "Untis mobile"
        app.iris.skills.AppOpenCommands.parse("Öffne die Kamera") shouldBe "Kamera"
        app.iris.skills.AppOpenCommands.parse("mach Untis auf") shouldBe "Untis"
        app.iris.skills.AppOpenCommands.parse("open timer") shouldBe null
        app.iris.skills.SpokenLanguage.detect("Wie viel kosten aktuell Döner?", "en") shouldBe "de"
        app.iris.skills.SpokenLanguage.detect("Open WhatsApp", "de") shouldBe "en"
        app.iris.skills.SpokenLanguage.detect("Okay", "de") shouldBe "de"
        app.iris.skills.FuzzyTitle.rank("untis mobile", listOf("Untis Mobile", "Kamera", "WhatsApp"), 1, 0.62) shouldBe listOf("Untis Mobile")
        app.iris.skills.FuzzyTitle.rank("whatsapp", listOf("Untis Mobile", "Kamera", "WhatsApp"), 1, 0.62) shouldBe listOf("WhatsApp")
        app.iris.skills.SongCommands.matches("And you recognize the song?", "en") shouldBe true
        app.iris.skills.SongCommands.matches("Please start song recognition.", "en") shouldBe true
        org.stypox.dicio.iris.actions.ExtraCommandParser.parse("Please search for Berlin", "en")?.kind shouldBe org.stypox.dicio.iris.actions.ExtraKind.SEARCH
        org.stypox.dicio.iris.actions.ExtraCommandParser.parse("Look for donor in Berlin", "en")?.kind shouldBe org.stypox.dicio.iris.actions.ExtraKind.SEARCH
        org.stypox.dicio.iris.chat.LocalChat.classify("Okay, cool.") shouldBe org.stypox.dicio.iris.chat.ChatKind.ACK
    }
})

class SecondDeviceLogTest : StringSpec({
    "more sentences from the real device log" {
        val c = { s: String -> app.iris.skills.Polite.clean(s) }
        c("Please tell me a joke.") shouldBe "tell me a joke."
        c("Can you translate poverty in German?") shouldBe "translate poverty in German?"
        c("Whether tomorrow.") shouldBe "weather tomorrow."
        app.iris.skills.TranslationCommands.parse(c("Can you translate poverty in German?"), "en")?.text shouldBe "poverty"
        app.iris.skills.TranslationCommands.parse(c("What Pfifferlinge in German."), "en")?.text shouldBe "Pfifferlinge"
        app.iris.skills.LyricsCommands.parse(c("Please show me the um the text of the song Helene Fischer atemlos."), "en") shouldBe "Helene Fischer atemlos"
        app.iris.skills.LyricsCommands.parse(c("Kannst du mir die Songtexte von Helene Fischer geben?"), "de") shouldBe "Helene Fischer"
        org.stypox.dicio.iris.actions.ExtraCommandParser.parse(c("Can you search up a donor in Paris?"), "en")?.kind shouldBe org.stypox.dicio.iris.actions.ExtraKind.SEARCH
        org.stypox.dicio.iris.chat.LocalChat.classify(c("Show me all your skills.")) shouldBe org.stypox.dicio.iris.chat.ChatKind.HELP
        org.stypox.dicio.iris.chat.LocalChat.classify(c("which services or features do you have?")) shouldBe org.stypox.dicio.iris.chat.ChatKind.HELP
        org.stypox.dicio.iris.chat.LocalChat.classify(c("Can you anyth do anything?")) shouldBe null
    }
})

class ThirdDeviceLogTest : StringSpec({
    "sentences from the third device log" {
        val c = { s: String -> app.iris.skills.Polite.clean(s) }
        org.stypox.dicio.iris.nlu.IntentRouter.route(c("Can you tell me the time?"), "en")?.kind shouldBe org.stypox.dicio.iris.nlu.IntentKind.TIME
        org.stypox.dicio.iris.nlu.IntentRouter.route(c("What time is it?"), "en")?.kind shouldBe org.stypox.dicio.iris.nlu.IntentKind.TIME
        org.stypox.dicio.iris.chat.LocalChat.classify("Fuck you.") shouldBe org.stypox.dicio.iris.chat.ChatKind.RUDE
        org.stypox.dicio.iris.chat.LocalChat.classify("Fuck you, Peach.") shouldBe org.stypox.dicio.iris.chat.ChatKind.RUDE
        c("Nein plus 9 minus 9.") shouldBe "neun plus 9 minus 9."
        org.stypox.dicio.iris.actions.SpokenCalculator.calculate(c("7358 plus 6358 mal 2 durch 653."), java.util.Locale.GERMAN)?.number shouldBe "26.0".let { org.stypox.dicio.iris.actions.SpokenCalculator.calculate("7358 plus 6358 mal 2 durch 653", java.util.Locale.GERMAN)?.number }
        org.stypox.dicio.iris.actions.ExtraCommandParser.parse(c("Please play media."), "en")?.kind shouldBe org.stypox.dicio.iris.actions.ExtraKind.MEDIA
    }
})

class SongDetailsTest : StringSpec({
    "shazam answer keeps album, year, isrc, lyrics and the Apple Music link" {
        val json = """{"track":{"title":"Atemlos","subtitle":"Helene Fischer","isrc":"DEUM71300001","images":{"coverarthq":"https://is1-ssl.mzstatic.com/image/thumb/Music/400x400cc.jpg"},
          "sections":[{"type":"SONG","metadata":[{"title":"Album","text":"Farbenspiel"},{"title":"Released","text":"2013"}]},{"type":"LYRICS","text":["Zeile eins","Zeile zwei"]}],
          "hub":{"options":[{"type":"OPEN","providername":"applemusic","actions":[{"name":"hub:applemusic:deeplink","uri":"music://music.apple.com/de/album/atemlos/1?i=2&app=music"}]}]}}}"""
        val r = org.stypox.dicio.iris.music.ShazamProtocol.parse(json) as org.stypox.dicio.iris.music.MusicResult.Found
        r.track.album shouldBe "Farbenspiel"
        r.track.year shouldBe 2013
        r.track.isrc shouldBe "DEUM71300001"
        r.track.lyrics shouldBe "Zeile eins\nZeile zwei"
        r.track.cover shouldBe "https://is1-ssl.mzstatic.com/image/thumb/Music/1000x1000cc.jpg"
        r.track.links["Apple Music"] shouldBe "https://music.apple.com/de/album/atemlos/1?i=2"
    }
    "song.link answer becomes named links" {
        val links = org.stypox.dicio.iris.music.TrackLinks.parse("""{"linksByPlatform":{"spotify":{"url":"https://open.spotify.com/track/1"},"deezer":{"url":"https://deezer.com/track/2"},"x":{"url":"http://bad"}}}""")
        links shouldBe mapOf("Spotify" to "https://open.spotify.com/track/1", "Deezer" to "https://deezer.com/track/2")
    }
})

class FourthDeviceLogTest : StringSpec({
    "calendar, school and battery sentences from the log" {
        val today = java.time.LocalDate.of(2026, 11, 4)
        app.iris.skills.TrackerCommands.parse("Show me my calendar for tomorrow.", "en", today) shouldBe null
        app.iris.skills.TrackerCommands.parse("Show me my timetable for tomorrow.", "en", today) shouldBe null
        org.stypox.dicio.iris.untis.UntisCommands.parse("Show me my timetable for tomorrow", today)?.view shouldBe org.stypox.dicio.iris.untis.UntisView.TIMETABLE
        org.stypox.dicio.iris.untis.UntisCommands.parse("show me my last school messages", today)?.view shouldBe org.stypox.dicio.iris.untis.UntisView.MESSAGES
        org.stypox.dicio.iris.untis.UntisCommands.parse("Homework for tomorrow.", today)?.view shouldBe org.stypox.dicio.iris.untis.UntisView.HOMEWORK
        org.stypox.dicio.iris.actions.ExtraCommandParser.parse("my battery percentage.", "en")?.kind shouldBe org.stypox.dicio.iris.actions.ExtraKind.BATTERY
        org.stypox.dicio.iris.actions.ExtraCommandParser.parse("Can you tell me my percentage?", "en")?.kind shouldBe org.stypox.dicio.iris.actions.ExtraKind.BATTERY
        org.stypox.dicio.iris.actions.ExtraCommandParser.parse("How many hours have I left with my battery percentage?", "en")?.kind shouldBe org.stypox.dicio.iris.actions.ExtraKind.BATTERY
        app.iris.skills.Polite.clean("Feather the next week.") shouldBe "weather the next week."
        app.iris.skills.FuzzyTitle.rank("untest", listOf("Untis Mobile", "Kamera", "WhatsApp"), 1, 0.62) shouldBe listOf("Untis Mobile")
        org.stypox.dicio.iris.chat.LocalChat.classify("Fak you.") shouldBe org.stypox.dicio.iris.chat.ChatKind.RUDE
    }
})

class RoomCommandTest : StringSpec({
    "room questions, with and without 'now'" {
        val today = java.time.LocalDate.of(2026, 11, 5)
        org.stypox.dicio.iris.untis.UntisCommands.parse("Which room do I have to go to?", today)?.let { it.view to it.current } shouldBe (org.stypox.dicio.iris.untis.UntisView.ROOM to false)
        org.stypox.dicio.iris.untis.UntisCommands.parse("In welchen Raum muss ich aktuell?", today)?.let { it.view to it.current } shouldBe (org.stypox.dicio.iris.untis.UntisView.ROOM to true)
        org.stypox.dicio.iris.untis.UntisCommands.parse("Wo muss ich hin?", today)?.view shouldBe org.stypox.dicio.iris.untis.UntisView.ROOM
        org.stypox.dicio.iris.untis.UntisCommands.parse("Timetable tomorrow", today)?.view shouldBe org.stypox.dicio.iris.untis.UntisView.TIMETABLE
    }
})

class UntisSpecialCasesTest : StringSpec({
    val day = java.time.LocalDate.now()
    fun lesson(h1: Int, m1: Int, h2: Int, m2: Int, subject: String, room: String, state: org.stypox.dicio.iris.untis.LessonState = org.stypox.dicio.iris.untis.LessonState.REGULAR, info: String = "") =
        org.stypox.dicio.iris.untis.UntisLesson(day, java.time.LocalTime.of(h1, m1), java.time.LocalTime.of(h2, m2), subject, room, "XY", "10a", state, info)
    "an exam beats the lesson it overlaps and brings its own room" {
        val lessons = listOf(lesson(8, 0, 8, 45, "Mathematik", "O1.6"), lesson(9, 0, 9, 45, "Deutsch", "O1.3"))
        val exam = org.stypox.dicio.iris.untis.UntisExam(day, java.time.LocalTime.of(8, 0), java.time.LocalTime.of(9, 30), "Mathematik", "Klausur 1", "Aula")
        val slots = app.iris.skills.slotsOf(lessons, listOf(exam))
        slots.map { it.subject to it.room } shouldBe listOf("Mathematik" to "Aula")
        slots.single().mark shouldBe app.iris.assistant.LessonMark.EXAM
    }
    "a trip has no room and is not replaced by the next lesson" {
        val lessons = listOf(lesson(8, 0, 8, 45, "Ausflug Museum", ""), lesson(9, 0, 9, 45, "Deutsch", "O1.3"))
        val slots = app.iris.skills.slotsOf(lessons, emptyList())
        slots.first().mark shouldBe app.iris.assistant.LessonMark.TRIP
        slots.first().room shouldBe null
    }
    "a cancelled lesson stays cancelled" {
        val slots = app.iris.skills.slotsOf(listOf(lesson(8, 0, 8, 45, "Mathematik", "O1.6", org.stypox.dicio.iris.untis.LessonState.CANCELLED)), emptyList())
        slots.single().mark shouldBe app.iris.assistant.LessonMark.CANCELLED
    }
    "double lessons are one slot" {
        val slots = app.iris.skills.slotsOf(listOf(lesson(10, 45, 11, 30, "Mathematik", "O1.6"), lesson(11, 30, 12, 15, "Mathematik", "O1.6")), emptyList())
        slots.size shouldBe 1
        slots.single().end shouldBe java.time.LocalTime.of(12, 15)
    }
})

class ExamBlockTest : StringSpec({
    val day = java.time.LocalDate.now()
    fun l(h1: Int, m1: Int, h2: Int, m2: Int, subject: String, room: String, teacher: String, state: org.stypox.dicio.iris.untis.LessonState) =
        org.stypox.dicio.iris.untis.UntisLesson(day, java.time.LocalTime.of(h1, m1), java.time.LocalTime.of(h2, m2), subject, room, teacher, "Q2", state, "")
    "exam lessons are one block and the lessons at the same time disappear" {
        val ex = org.stypox.dicio.iris.untis.LessonState.EXAM
        val reg = org.stypox.dicio.iris.untis.LessonState.REGULAR
        val lessons = listOf(
            l(7, 50, 8, 35, "Mathematik LK 1", "O1.7", "HEUM", ex), l(8, 40, 9, 25, "Mathematik LK 1", "O1.7", "HEUM", ex), l(9, 30, 10, 15, "Mathematik LK 1", "O1.7", "LASS", ex),
            l(10, 45, 11, 30, "Mathematik LK 1", "O1.7", "HEET", ex), l(11, 30, 12, 15, "Mathematik LK 1", "O1.7", "HEET", ex),
            l(7, 50, 8, 35, "Physik LK 1", "C35", "XX", reg), l(10, 45, 11, 30, "Biologie GK 2", "C40", "YY", reg),
            l(12, 20, 13, 5, "Geschichte Zusatz-GK 2", "O1.3", "KREC", reg),
        )
        val merged = app.iris.skills.mergeExamLessons(lessons)
        merged.map { it.subject } shouldBe listOf("Mathematik LK 1", "Geschichte Zusatz-GK 2")
        merged.first().start shouldBe java.time.LocalTime.of(7, 50)
        merged.first().end shouldBe java.time.LocalTime.of(12, 15)
        merged.first().teacher shouldBe "HEUM, LASS, HEET"
        merged.first().room shouldBe "O1.7"
    }
})

class AlternativesCommandTest : StringSpec({
    "what would I have had otherwise" {
        val today = java.time.LocalDate.of(2026, 11, 13)
        org.stypox.dicio.iris.untis.UntisCommands.parse("Welche Stunden hätte ich sonst heute?", today)?.let { it.view to it.alternatives } shouldBe (org.stypox.dicio.iris.untis.UntisView.TIMETABLE to true)
        org.stypox.dicio.iris.untis.UntisCommands.parse("Which lessons would I have had otherwise?", today)?.alternatives shouldBe true
        org.stypox.dicio.iris.untis.UntisCommands.parse("Timetable today", today)?.alternatives shouldBe false
    }
})
