package app.iris.ui

import androidx.compose.ui.unit.dp
import app.iris.agent.AgentText
import app.iris.assistant.ChatCard
import app.iris.assistant.Reply
import app.iris.assistant.StatusKind
import com.anisync.android.presentation.home.Line
import com.anisync.android.presentation.home.Speaker
import com.anisync.android.presentation.home.TalkStart
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import java.time.Instant

class ChatGroupsTest : StringSpec({
    var id = 0L
    fun you(text: String = "Frage") = Line(id++, Speaker.USER, text)
    fun iris(text: String = "Antwort") = Line(id++, Speaker.IRIS, text)
    fun working() = iris("").also { it.working = true }
    val card = ChatCard.Status(StatusKind.TIME, "14:30")
    val first = LineInGroup(0.dp)
    val opens = LineInGroup(16.dp)
    val goesOn = LineInGroup(4.dp, continuesBubbles = true)
    val below = LineInGroup(4.dp)

    "taking turns, every line is a group" { groupLines(listOf(you(), iris(), you(), iris())) shouldBe listOf(first, opens, opens, opens) }
    "several in a row are one group" { groupLines(listOf(you(), you(), you(), iris(), iris())) shouldBe listOf(first, goesOn, goesOn, opens, goesOn) }
    "cards do not end the group of their answer" {
        val answer = iris().also { it.finish(Reply("Antwort", card = card, moreCards = listOf(card)), emptyList(), null) }
        groupLines(listOf(you(), answer, iris(), you())) shouldBe listOf(first, opens, goesOn, opens)
    }
    "an answer that is only a card is a group, and the bubble below it is the first of it" {
        val answer = iris("").also { it.finish(Reply("", card = card), emptyList(), null) }
        groupLines(listOf(you(), answer, iris(), iris())) shouldBe listOf(first, opens, below, goesOn)
    }
    "a notice belongs to the group but is no bubble" {
        groupLines(listOf(you(), Line(id++, Speaker.IRIS, "Kein Internet.", notice = true), iris())) shouldBe listOf(first, opens, below)
    }
    "nothing moves when the ring becomes the answer" {
        val line = working()
        val lines = listOf(you(), line)
        val before = groupLines(lines)
        line.grow(AgentText.State("Morgen", working = false), emptyList()); groupLines(lines) shouldBe before
        line.finish(Reply("Morgen um 15 Uhr."), emptyList(), null); groupLines(lines) shouldBe before
        before shouldBe listOf(first, opens)
    }
    "an answer that was broken off leaves what was heard of it, or nothing and no room" {
        val heard = working().also { it.breakOff(listOf("Ich sehe nach.")) }
        groupLines(listOf(you(), heard, iris())) shouldBe listOf(first, opens, goesOn)
        val nothing = working().also { it.breakOff(emptyList()) }
        groupLines(listOf(you(), nothing, you(), iris())) shouldBe listOf(first, LineInGroup(), goesOn, opens)
    }
    val start = TalkStart(Instant.EPOCH, "Schule")
    "a talk that begins ends the group, and says so only below another one" {
        val again = you().also { it.opens = start }
        groupLines(listOf(you(), again, you())) shouldBe listOf(first, LineInGroup(16.dp, opens = start), goesOn)
        groupLines(listOf(again, iris())) shouldBe listOf(first, opens)
        groupLines(listOf(again), above = listOf(iris())) shouldBe listOf(LineInGroup(16.dp, opens = start))
    }
    "an earlier talk says where it begins even at the very top" {
        val old = Line(-1, Speaker.USER, "Damals", past = true).also { it.opens = start }
        groupLines(listOf(old)) shouldBe listOf(LineInGroup(opens = start))
    }
    "one line of many is in the group it has among all of them" {
        val empty = iris("")
        val lines = listOf(you(), you(), iris().also { it.opens = start }, empty, iris(), you().also { it.opens = start }, you(), iris(), empty, you())
        lines.indices.map { groupAt(lines, it) } shouldBe groupLines(lines)
    }
    "a talk that goes on after the app was closed goes on in its group" {
        groupLines(listOf(iris(), you()), above = listOf(you(), iris())) shouldBe listOf(goesOn, opens)
        groupLines(listOf(iris()), above = listOf(iris(), you())) shouldBe listOf(opens)
        val onlyCard = iris("").also { it.finish(Reply("", card = card), emptyList(), null) }
        groupLines(listOf(iris()), above = listOf(iris(), onlyCard)) shouldBe listOf(goesOn)
        groupLines(listOf(iris()), above = listOf(you(), onlyCard)) shouldBe listOf(below)
    }
})
