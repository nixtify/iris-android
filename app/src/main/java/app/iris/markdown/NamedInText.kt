package app.iris.markdown

import java.text.Normalizer

/**
 * The addresses that stand anywhere in the words of a link, also right next to other characters. It rather finds one too many
 * (`Satz.Ende`) than one too few: then the person is asked.
 *
 * @param places web addresses; null for one that begins like an address and cannot be read as one.
 */
internal class NamedInText(val mails: List<String>, val places: List<WebPlace?>, val numbers: List<String>) {
    companion object {
        private const val Letter = """[\p{L}\p{M}\p{N}_-]"""
        private val Mail = Regex("""[^\s@<>()\[\]{}"'‚‘’„“”»«:;,|/\\]+@$Letter+(?:\.$Letter+)*""")
        private val Web = Regex("""(?i)(?::/{2,}([^\s/?#\\]+)|((?:$Letter+\.)+$Letter+|localhost)(:\d+)?)([/?#\\]\S*)?""")
        private val Number = Regex("""\+?\d[\d\s()/.-]*""")

        fun of(text: String): NamedInText {
            // wide letters, joined letters and unusual spaces become ordinary ones, "…" three dots
            val plain = Normalizer.normalize(text, Normalizer.Form.NFKC).replace('\u3002', '.')
            val mails = Mail.findAll(plain).map { it.value }.toList()
            val places = Web.findAll(Mail.replace(plain, " ")).mapNotNull { found ->
                val (full, bare, port, path) = found.destructured
                if (full.isNotEmpty()) Result.success(WebPlace.of(full.trimEnd(*WebPlace.Closing), path))
                else if (isHost(bare)) Result.success(WebPlace.of(bare + port, path)) else null
            }.map { it.getOrNull() }.toList()
            return NamedInText(mails, places, Number.findAll(plain).map { it.value.trim() }.toList())
        }

        /** `example.org` and `192.168.178.1`, but not `1.2`, `5.6.2026` or `z.B`. */
        private fun isHost(name: String): Boolean {
            val parts = name.split('.')
            return parts.size == 1 || parts.last().let { it.length > 1 && !it[0].isDigit() } || parts.size == 4 && parts.all { p -> p.toIntOrNull() in 0..255 }
        }
    }
}

/** Characters that nobody sees, or that turn the direction of writing: with them an address can look like another one. */
internal object Unseen {
    private val Others = setOf(0x034F, 0x115F, 0x1160, 0x17B4, 0x17B5, 0x2800, 0x3164, 0xFFA0, 0xFFFC)
    /** One emoji, also when it is made of several; what joins them has its place there. */
    private val Emoji = Regex("""\p{So}[\p{Sk}\uFE0F]*(?:\u200D\p{So}[\p{Sk}\uFE0F]*)*""")

    private fun isUnseen(code: Int) = Character.getType(code) == Character.FORMAT.toInt() || code in Others || code in 0x180B..0x180F || code in 0xFE00..0xFE0F || code in 0xE0000..0xE0FFF

    fun isIn(text: String) = text.codePoints().anyMatch(::isUnseen)
    fun withoutEmoji(text: String) = Emoji.replace(text, "")
    fun shown(text: String) = buildString { text.codePoints().forEach { if (isUnseen(it) || Character.isISOControl(it)) append("\\u%04X".format(it)) else appendCodePoint(it) } }
}
