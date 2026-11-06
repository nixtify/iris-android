package org.stypox.dicio.iris.nlu

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import java.time.LocalDate

class AnimeSlotsTest : StringSpec({
    val today = LocalDate.of(2026, 11, 5)
    "days, including the past" {
        AnimeSlots.range("zeig mir den Anime Kalender für morgen", today) shouldBe AnimeSlots.Range(today.plusDays(1), today.plusDays(2))
        AnimeSlots.range("was kam gestern raus", today) shouldBe AnimeSlots.Range(today.minusDays(1), today)
        AnimeSlots.range("anime calendar for the day after tomorrow", today) shouldBe AnimeSlots.Range(today.plusDays(2), today.plusDays(3))
        AnimeSlots.range("anime am 12. November", today).from shouldBe LocalDate.of(2026, 11, 12)
        AnimeSlots.range("anime kalender", today) shouldBe AnimeSlots.Range(today, today.plusDays(1))
        AnimeSlots.range("what aired last week", today).toExclusive shouldBe today.minusDays(7).plusDays(7)
    }
    "the user's list is the default, everything only when asked" {
        AnimeSlots.wantsEverything("show me my anime calendar for today") shouldBe false
        AnimeSlots.wantsEverything("zeig mir den Anime Kalender für heute") shouldBe false
        AnimeSlots.wantsEverything("alle meine Anime heute") shouldBe false
        AnimeSlots.wantsEverything("zeig mir alle Anime im Kalender für morgen") shouldBe true
        AnimeSlots.wantsEverything("show me everything that airs today") shouldBe true
        AnimeSlots.wantsEverything("the whole calendar for friday") shouldBe false
    }
    "episodes" {
        AnimeSlots.episode("ich habe Folge 5 von Frieren geschaut") shouldBe 5
        AnimeSlots.episode("set Frieren to episode 12") shouldBe 12
        AnimeSlots.episode("die 7. Folge") shouldBe 7
        AnimeSlots.episode("noch eine Folge geschaut") shouldBe null
        AnimeSlots.isOneMore("ich habe noch eine Folge geschaut") shouldBe true
    }
    "the title is what is left" {
        AnimeSlots.titleGuess("ich habe Folge 5 von Frieren geschaut") shouldBe "Frieren"
        AnimeSlots.titleGuess("set One Piece to paused") shouldBe "One Piece"
        AnimeSlots.titleGuess("setze Jujutsu Kaisen auf abgebrochen") shouldBe "Jujutsu Kaisen"
    }
})
