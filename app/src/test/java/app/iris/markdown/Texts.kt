package app.iris.markdown

import kotlin.random.Random

/** Invented notes with everything that can go wrong in them, the same ones for the same seed. */
internal class Texts(seed: Int) {
    val random = Random(seed)
    private val whole = listOf(
        "Ein Satz über **Äpfel** und *Öl*.", "- [ ] offen", "- [x] fertig 😀", "  - [ ] innen", "    - tiefer", "1. eins", "2) zwei", "## Kopf ##", "# Ü", "> Zitat", ">> - [ ] tief",
        "```", "~~~", "    code", "---", "Text\n===", "| a | b |", "|---|---|", "<b>dick</b>", "<!-- ", "![Bild](x.png)", "[Seite](https://example.org \"Titel\")", "[a]: https://example.org", "[a]",
        "https://example.org/ä?b=c.", "<ada@example.org>", "~~weg~~", "`co`de`", "\\*kein\\*", "***", "**offen", "_a_b_", "👩‍👩‍👧 e\u0301", "",
    )
    private val signs = "*_~`[]()<>!#-+|\\ \t1.xaüß😀:>\"&;=\u00A0\u200B"
    private val breaks = listOf("\n", "\n", "\n\n", "\r\n", "\r\n\r\n", "\r")

    fun next(pieces: Int = random.nextInt(12)): String = buildString {
        repeat(pieces) {
            if (random.nextInt(3) == 0) repeat(random.nextInt(12)) { append(signs[random.nextInt(signs.length)]) } else append(whole.random(random))
            if (random.nextInt(4) > 0) append(breaks.random(random))
        }
    }

    private val plain = listOf("Milch", "Brot", "Äpfel", "Öl", "fünf")

    /** Words, some of them bold or italic, also over a line break. */
    fun plainWords(): String = buildString {
        repeat(1 + random.nextInt(5)) {
            val sign = listOf("", "", "**", "*", "***").random(random)
            append(sign).append(List(1 + random.nextInt(4)) { plain.random(random) }.reduce { a, b -> a + listOf(" ", " ", "\n").random(random) + b }).append(sign)
            append(listOf(" ", " ", "\n", "\n\n").random(random))
        }
    }.trim()

    /** Like [plainWords], with lists, quotes and signs that are left open. */
    fun words(): String = buildString {
        repeat(1 + random.nextInt(4)) { append(listOf("", "- ", "- [x] ", "> ", "1. ", "**", "# ").random(random)).append(plainWords()).append(listOf("\n", "\n\n", " ").random(random)) }
    }
}
