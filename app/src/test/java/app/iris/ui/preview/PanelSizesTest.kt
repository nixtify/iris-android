package app.iris.ui.preview

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class PanelSizesTest : StringSpec({
    // 640 of room: the chat keeps 96, so 544 are the most, and the open panel takes 352 of it at first
    fun sizes(content: Int, room: Int = 640, frame: Int = 160, keyboard: Boolean = false, wish: PanelSize = PanelSize.PART) =
        panelSizes(room, chat = 96, strip = 64, frame = frame, content = content, least = 56, keyboard = keyboard, wish = wish)

    "short content: as high as it is, and there is nothing to pull up" {
        sizes(content = 48) shouldBe PanelSizes(mapOf(PanelSize.STRIP to 64, PanelSize.PART to 208), PanelSize.PART)
    }
    "longer content stops at 55 percent and can be pulled up" {
        sizes(content = 300) shouldBe PanelSizes(mapOf(PanelSize.STRIP to 64, PanelSize.PART to 352, PanelSize.FULL to 460), PanelSize.PART)
    }
    "however long, two lines of the chat stay" {
        sizes(content = 3000, wish = PanelSize.FULL) shouldBe PanelSizes(mapOf(PanelSize.STRIP to 64, PanelSize.PART to 352, PanelSize.FULL to 544), PanelSize.FULL)
    }
    "the keyboard makes it the strip, and afterwards the wish holds again" {
        PanelSize.entries.forEach { wish ->
            sizes(content = 300, keyboard = true, wish = wish) shouldBe PanelSizes(mapOf(PanelSize.STRIP to 64), PanelSize.STRIP)
            sizes(content = 300, wish = wish).size shouldBe wish
        }
    }
    "when title, first line and buttons need more than 55 percent, it opens large" {
        sizes(content = 300, frame = 300) shouldBe PanelSizes(mapOf(PanelSize.STRIP to 64, PanelSize.FULL to 544), PanelSize.FULL)
    }
    "when not even that is enough, it is the strip" {
        sizes(content = 300, room = 300) shouldBe PanelSizes(mapOf(PanelSize.STRIP to 64), PanelSize.STRIP)
        sizes(content = 0, room = 200, wish = PanelSize.FULL) shouldBe PanelSizes(mapOf(PanelSize.STRIP to 64), PanelSize.STRIP)
    }
    "without content the buttons are enough" {
        sizes(content = 0) shouldBe PanelSizes(mapOf(PanelSize.STRIP to 64, PanelSize.PART to 160), PanelSize.PART)
    }
    "wished large, but the content became short" { sizes(content = 48, wish = PanelSize.FULL).size shouldBe PanelSize.PART }

    val heights = mapOf(PanelSize.STRIP to 64, PanelSize.PART to 352, PanelSize.FULL to 544)
    "let go slowly, it goes to the nearest height" {
        settleAt(heights, 100f, 0f) shouldBe PanelSize.STRIP
        settleAt(heights, 300f, 100f) shouldBe PanelSize.PART
        settleAt(heights, 520f, -100f) shouldBe PanelSize.FULL
    }
    "a flick goes one step on" {
        settleAt(heights, 360f, 2000f) shouldBe PanelSize.FULL
        settleAt(heights, 340f, -2000f) shouldBe PanelSize.STRIP
        settleAt(heights, 544f, 2000f) shouldBe PanelSize.FULL
        settleAt(heights, 64f, -2000f) shouldBe PanelSize.STRIP
        settleAt(emptyMap(), 64f, 0f) shouldBe null
    }
})
