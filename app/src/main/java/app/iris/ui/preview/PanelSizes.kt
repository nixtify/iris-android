package app.iris.ui.preview

/** How high the preview panel stands (docs/DESIGN.md, section 6). */
internal enum class PanelSize {
    /** One row: symbol, title, both buttons. */
    STRIP,
    /** As high as its content, up to 55 % of the room. */
    PART,
    /** Up to the two lines of the chat that stay visible. */
    FULL,
}

/** The heights the panel can take now, and which of them it has. */
internal data class PanelSizes(val heights: Map<PanelSize, Int>, val size: PanelSize) {
    val height: Int get() = heights.getValue(size)
}

/**
 * Which height applies, all lengths in pixels.
 *
 * [room]: between the top bar and the input bar, of which the chat keeps [chat]. [strip]: the height of the strip. [frame]: everything
 * of the open panel but its content, so title and buttons. [content]: the whole content, [least]: what has to be seen of it.
 * [wish]: the height the user gave the panel; it comes back when the keyboard closes.
 *
 * Title, the start of the content and the buttons are always seen together, or the panel is the strip.
 */
internal fun panelSizes(room: Int, chat: Int, strip: Int, frame: Int, content: Int, least: Int, keyboard: Boolean, wish: PanelSize): PanelSizes {
    val most = room - chat
    val needed = frame + minOf(least, content)
    val heights = buildMap {
        put(PanelSize.STRIP, strip)
        if (keyboard || needed > most) return@buildMap
        val full = minOf(frame + content, most)
        val part = minOf(full, room * PART_PERCENT / 100)
        if (part >= needed) put(PanelSize.PART, part)
        if (part < needed || full > part) put(PanelSize.FULL, full)
    }
    val size = when {
        wish in heights -> wish
        wish == PanelSize.FULL && PanelSize.PART in heights -> PanelSize.PART
        wish == PanelSize.PART && PanelSize.FULL in heights -> PanelSize.FULL
        else -> PanelSize.STRIP
    }
    return PanelSizes(heights, size)
}

private const val PART_PERCENT = 55
