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
})

class SecondDeviceLogTest : StringSpec({
})

class ThirdDeviceLogTest : StringSpec({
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
})

class RoomCommandTest : StringSpec({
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
})
