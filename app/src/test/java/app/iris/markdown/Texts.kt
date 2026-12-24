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
}
