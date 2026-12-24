package app.iris.markdown

import app.iris.markdown.Mark.Kind
import org.intellij.markdown.IElementType
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.flavours.gfm.GFMElementTypes
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import org.intellij.markdown.flavours.gfm.GFMTokenTypes
import org.intellij.markdown.parser.CancellationToken
import org.intellij.markdown.parser.MarkdownParser
import org.intellij.markdown.MarkdownElementTypes as Block
import org.intellij.markdown.MarkdownTokenTypes as Token

/** Deeper than this nothing is taken apart any more: it is shown as typed. */
private const val DEEPEST = 40
/** Longer blocks are cut into pieces of whole lines, because only what is on the screen should be laid out. */
private const val PIECE = 2_000
/** So many quotes or list signs in one line are no writing, and reading them costs time that grows with their square. */
private val EndlessNesting = Regex("""^(?:[ \t]*(?:>|[-*+][ \t]|\d{1,9}[.)][ \t])){$DEEPEST}""", RegexOption.MULTILINE)

private val HeadingLevels: Map<IElementType, Int> = mapOf(
    Block.ATX_1 to 1, Block.ATX_2 to 2, Block.ATX_3 to 3, Block.ATX_4 to 4, Block.ATX_5 to 5, Block.ATX_6 to 6, Block.SETEXT_1 to 1, Block.SETEXT_2 to 2,
)
/** Holds other blocks and has no look of its own that is shown. */
private val Lists = setOf(Block.UNORDERED_LIST, Block.ORDERED_LIST)

/**
 * Reads [text] as Markdown with the lists to tick, the struck text and the bare links of GitHub. It never fails: whatever it does not
 * know stays text. Images and HTML are text too, so nothing is loaded or run. [stop] throws when the result is no longer wanted.
 */
fun readMarkdown(text: String, stop: () -> Unit = {}): Markdown {
    // The library knows \n only. Each character keeps its place, so every position fits the text as it is.
    val plain = if ('\r' in text) text.replace("\r\n", " \n").replace('\r', '\n') else text
    if (EndlessNesting.containsMatchIn(plain)) return Reading(text, plain).asTyped()
    val tree = MarkdownParser(GFMFlavourDescriptor(), false, CancellationToken { stop() }).buildMarkdownTreeFromString(plain as CharSequence)
    return Reading(text, plain).read(tree)
}

private class Reading(private val original: String, private val text: String) {
    private val rows = mutableListOf<Row>()
    private val marks = mutableListOf<Mark>()
    private val lineStarts = buildList { add(0); text.forEachIndexed { i, c -> if (c == '\n') add(i + 1) } }
    private val addresses = mutableMapOf<String, String>()

    /** Where a block stands: how deep, and the marker of the item it may be the first block of. */
    private data class Place(val indent: Int = 0, val quotes: Int = 0, val marker: Marker? = null, val depth: Int = 0)

    fun asTyped(): Markdown {
        if (text.isNotBlank()) rows += Row(0, text.length, Body.Typed(Writing(0, text.length).apply { show(0, text.length) }.done()))
        return Markdown(original, rows.flatMap { it.inPieces() }, marks)
    }

    fun read(tree: ASTNode): Markdown {
        collectAddresses(tree, 0)
        tree.children.forEach { block(it, Place()) }
        return Markdown(original, rows.flatMap { it.inPieces() }, marks)
    }

    private fun Row.inPieces(): List<Row> {
        fun split(shown: Shown, body: (Shown) -> Body) = if (shown.text.length <= PIECE) listOf(this) else shown.pieces(PIECE).mapIndexed { i, piece ->
            copy(start = if (i == 0) start else piece.placeOf(0), end = piece.placeOf(piece.text.length), body = body(piece), marker = marker.takeIf { i == 0 }, continues = i > 0)
        }
        return when (body) {
            is Body.Words -> split(body.shown) { body.copy(shown = it) }
            is Body.Code -> split(body.shown, Body::Code)
            is Body.Typed -> split(body.shown, Body::Typed)
            Body.Line -> listOf(this)
        }
    }

    private fun collectAddresses(node: ASTNode, depth: Int) {
        if (node.type == Block.LINK_DEFINITION) {
            val label = node.children.firstOrNull { it.type == Block.LINK_LABEL } ?: return
            val target = node.children.firstOrNull { it.type == Block.LINK_DESTINATION } ?: return
            addresses.putIfAbsent(name(label), address(target))
        } else if (depth < DEEPEST) node.children.forEach { collectAddresses(it, depth + 1) }
    }

    private fun source(node: ASTNode) = text.substring(node.startOffset, node.endOffset)
    private fun name(label: ASTNode) = source(label).trim('[', ']').trim().replace(Regex("\\s+"), " ").lowercase()
    private fun address(target: ASTNode) = source(target).removeSurrounding("<", ">").replace(Regex("""\\(\p{Punct})"""), "$1")
    private fun mark(start: Int, end: Int, kind: Kind) { if (end > start) marks += Mark(start, end, kind) }

    private fun block(node: ASTNode, place: Place) {
        val type = node.type
        val heading = HeadingLevels[type]
        when {
            type == Token.EOL || type == Token.WHITE_SPACE -> Unit
            type == Token.BLOCK_QUOTE -> mark(node.startOffset, node.endOffset, Kind.Sign)
            place.depth > DEEPEST -> typed(node, place)
            type in Lists -> list(node, place)
            type == Block.BLOCK_QUOTE || type == GFMElementTypes.ALERT -> {
                mark(node.startOffset, node.endOffset, Kind.Quote)
                node.children.forEach { block(it, place.copy(quotes = place.quotes + 1, marker = place.marker.takeIf { _ -> it.isFirstIn(node) }, depth = place.depth + 1)) }
            }
            type == Block.SETEXT_2 && isBegunItem(node) -> begunItem(node, place)
            heading != null -> {
                mark(node.startOffset, node.endOffset, Kind.Heading(heading))
                row(node, place) { Body.Words(it.also { w -> node.children.forEach { child -> w.heading(child) } }.done(), heading) }
            }
            type == Block.PARAGRAPH -> row(node, place) { Body.Words(it.also { w -> node.children.forEach { child -> w.inline(child) } }.done()) }
            type == Block.CODE_FENCE || type == Block.CODE_BLOCK -> {
                mark(node.startOffset, node.endOffset, Kind.CodeBlock)
                row(node, place) { Body.Code(it.also { w -> w.code(node) }.done()) }
            }
            type == Token.HORIZONTAL_RULE -> { mark(node.startOffset, node.endOffset, Kind.Sign); row(node, place) { Body.Line } }
            else -> typed(node, place)
        }
    }

    /** A "-" below a line makes that line a heading. It is nearly always the beginning of a list, so it is shown as one. */
    private fun isBegunItem(node: ASTNode) = node.children.any { it.type == Token.SETEXT_2 && source(it).trim() == "-" }

    private fun begunItem(node: ASTNode, place: Place) {
        val sign = node.children.first { it.type == Token.SETEXT_2 }
        val at = sign.startOffset + source(sign).indexOf('-')
        rows += Row(node.startOffset, sign.startOffset, Body.Words(Writing(node.startOffset, sign.startOffset).also { w -> node.children.forEach { if (it !== sign) w.heading(it) } }.done()), place.indent, place.quotes, place.marker)
        mark(at, at + 1, Kind.Sign)
        rows += Row(at, node.endOffset, Body.Words(Writing(node.endOffset, node.endOffset).done()), place.indent + 1, place.quotes, Marker.Bullet)
    }

    private fun ASTNode.isFirstIn(parent: ASTNode) = parent.children.firstOrNull { it.type != Token.BLOCK_QUOTE && it.type != Token.WHITE_SPACE && it.type != Token.EOL } === this

    private inline fun row(node: ASTNode, place: Place, body: (Writing) -> Body) {
        rows += Row(node.startOffset, node.endOffset, body(Writing(node.startOffset, node.endOffset)), place.indent, place.quotes, place.marker)
    }

    private fun typed(node: ASTNode, place: Place) = row(node, place) { Body.Typed(it.also { w -> w.verbatim(node, 0) }.done()) }

    private fun list(node: ASTNode, place: Place) {
        var number: Long? = null
        for (item in node.children) {
            if (item.type != Block.LIST_ITEM) { block(item, place); continue }
            val sign = item.children.firstOrNull { it.type == Token.LIST_BULLET || it.type == Token.LIST_NUMBER }
            val box = item.children.firstOrNull { it.type == GFMTokenTypes.CHECK_BOX }
            val marker = when {
                box != null -> check(sign ?: box, box, item)
                sign?.type == Token.LIST_NUMBER -> {
                    mark(sign.startOffset, sign.endOffset, Kind.Number)
                    val typed = source(sign).trim()
                    // only the first number counts, the others go on from it
                    number = number?.plus(1) ?: typed.dropLast(1).toLongOrNull() ?: 1
                    Marker.Number("$number${typed.last()}")
                }
                else -> { sign?.let { mark(it.startOffset, it.endOffset, Kind.Sign) }; Marker.Bullet }
            }
            val content = item.children.filter { it !== sign && it !== box }
            val first = content.firstOrNull { it.type != Token.EOL && it.type != Token.WHITE_SPACE && it.type != Token.BLOCK_QUOTE }
            // an item without text of its own still has its marker: "- [ ]", or a list in a list
            if (first == null || first.type in Lists) {
                val end = (box ?: sign ?: item).endOffset
                rows += Row(item.startOffset, end, Body.Words(Writing(end, end).done()), place.indent + 1, place.quotes, marker)
            }
            for (child in content) {
                block(child, Place(place.indent + 1, place.quotes, marker.takeIf { child === first && child.type !in Lists }, place.depth + 1))
            }
        }
    }

    private fun check(sign: ASTNode, box: ASTNode, item: ASTNode): Marker {
        val done = source(box).contains('x', ignoreCase = true)
        val end = box.startOffset + source(box).trimEnd().length
        mark(sign.startOffset, end, Kind.Box(done))
        if (done) item.children.firstOrNull { it.type == Block.PARAGRAPH }?.let { mark(it.startOffset, it.endOffset, Kind.Done) }
        val line = lineStarts.binarySearch(box.startOffset).let { if (it < 0) -it - 2 else it }
        return Marker.Check(done, line, original.lineAt(lineStarts[line]))
    }

    /** Collects what is shown of the block from [start] to [end], and marks the signs that are not. */
    private inner class Writing(start: Int, private val end: Int) {
        private val shown = StringBuilder()
        private var places = IntArray(maxOf(16, end - start))
        private val looks = mutableListOf<Stretch>()

        fun done(): Shown {
            val text = shown.trimEnd().toString()
            val within = looks.map { it.copy(end = minOf(it.end, text.length)) }.filter { it.end > it.start }
            return Shown(text, within, places.copyOf(text.length), end)
        }

        fun show(from: Int, to: Int) {
            if (shown.length + to - from > places.size) places = places.copyOf(maxOf(places.size * 2, shown.length + to - from))
            for (i in from until to) { places[shown.length] = i; shown.append(text[i]) }
        }

        private fun sign(node: ASTNode) = mark(node.startOffset, node.endOffset, Kind.Sign)

        /** Words in which a backslash takes the meaning from the sign behind it. */
        private fun words(node: ASTNode) {
            var from = node.startOffset
            var at = from
            while (at < node.endOffset - 1) {
                if (text[at] == '\\' && text[at + 1].isSign()) {
                    show(from, at); mark(at, at + 1, Kind.Sign)
                    from = at + 1; at += 2
                } else at++
            }
            show(from, node.endOffset)
        }

        fun heading(node: ASTNode) = when (node.type) {
            Token.ATX_HEADER, Token.SETEXT_1, Token.SETEXT_2 -> sign(node)
            Token.ATX_CONTENT, Token.SETEXT_CONTENT -> node.children.forEach { inline(it) }
            else -> inline(node)
        }

        fun inline(node: ASTNode, depth: Int = 0) {
            when (node.type) {
                Token.EOL -> show(node.startOffset, node.endOffset)
                // spaces at the beginning of a line belong to the way it was typed
                Token.WHITE_SPACE -> if (shown.isNotEmpty() && shown.last() != '\n') show(node.startOffset, node.endOffset)
                Token.BLOCK_QUOTE -> sign(node)
                Token.HARD_LINE_BREAK -> source(node).indexOf('\\').let { if (it >= 0) mark(node.startOffset + it, node.startOffset + it + 1, Kind.Sign) }
                Token.TEXT, Token.ESCAPED_BACKTICKS -> words(node)
                Block.IMAGE, Token.HTML_TAG -> show(node.startOffset, node.endOffset)
                Block.STRONG -> wrapped(node, 2, Look.Bold, Kind.Bold, depth)
                Block.EMPH -> wrapped(node, 1, Look.Italic, Kind.Italic, depth)
                GFMElementTypes.STRIKETHROUGH -> wrapped(node, node.children.takeWhile { it.type == GFMTokenTypes.TILDE }.size.coerceAtMost(2), Look.Struck, Kind.Struck, depth)
                Block.CODE_SPAN -> looking(Look.Code, node, Kind.Code) {
                    node.children.forEachIndexed { i, child -> if (i == 0 || i == node.children.lastIndex) sign(child) else verbatim(child, depth + 1) }
                }
                Block.AUTOLINK -> node.children.filter { it.type == Token.AUTOLINK }.let { inner ->
                    looking(Look.Link(inner.joinToString("") { source(it) }), node, Kind.Link) { node.children.forEach { if (it in inner) show(it.startOffset, it.endOffset) else sign(it) } }
                }
                // its angle brackets are text to the library
                Token.EMAIL_AUTOLINK -> looking(Look.Link("mailto:" + source(node)), node, Kind.Link) { show(node.startOffset, node.endOffset) }
                GFMTokenTypes.GFM_AUTOLINK -> source(node).let { typed ->
                    looking(Look.Link(if (typed.startsWith("www.", ignoreCase = true)) "https://$typed" else typed), node, Kind.Link) { show(node.startOffset, node.endOffset) }
                }
                Block.INLINE_LINK -> link(node, node.children.firstOrNull { it.type == Block.LINK_DESTINATION }?.let(::address), depth)
                Block.FULL_REFERENCE_LINK, Block.SHORT_REFERENCE_LINK -> link(node, node.children.lastOrNull { it.type == Block.LINK_LABEL }?.let { addresses[name(it)] }, depth)
                else -> if (node.children.isEmpty() || depth > DEEPEST) show(node.startOffset, node.endOffset) else node.children.forEach { inline(it, depth + 1) }
            }
        }

        private inline fun looking(look: Look, node: ASTNode, kind: Kind, write: () -> Unit) {
            val from = shown.length
            mark(node.startOffset, node.endOffset, kind)
            write()
            if (shown.length > from) looks += Stretch(from, shown.length, look)
        }

        /** [node] begins and ends with [signs] characters that say how the text between them looks. */
        private fun wrapped(node: ASTNode, signs: Int, look: Look, kind: Kind, depth: Int) {
            if (depth > DEEPEST) return show(node.startOffset, node.endOffset)
            looking(look, node, kind) {
                node.children.forEachIndexed { i, child -> if (i < signs || i >= node.children.size - signs) sign(child) else inline(child, depth + 1) }
            }
        }

        /** Only the text of a link is shown. One that has none, or whose address is nowhere, stays as it was typed. */
        private fun link(node: ASTNode, target: String?, depth: Int) {
            val label = node.children.firstOrNull { it.type == Block.LINK_TEXT || it.type == Block.LINK_LABEL }
            if (target.isNullOrBlank() || label == null || source(label).trim('[', ']').isBlank()) return show(node.startOffset, node.endOffset)
            if (depth > DEEPEST) return show(node.startOffset, node.endOffset)
            looking(Look.Link(target), node, Kind.Link) {
                for (child in node.children) when {
                    child !== label -> sign(child)
                    else -> label.children.forEachIndexed { i, part -> if (i == 0 || i == label.children.lastIndex) sign(part) else inline(part, depth + 1) }
                }
            }
        }

        /** The lines of a code block, without its fences or the indentation that makes it one. */
        fun code(block: ASTNode) {
            // the line break behind the opening fence is no line of the code
            val opening = if (block.type == Block.CODE_FENCE) block.children.firstOrNull { it.type == Token.EOL } else null
            for (node in block.children) when (node.type) {
                Token.CODE_FENCE_START, Token.CODE_FENCE_END, Token.FENCE_LANG, Token.BLOCK_QUOTE -> sign(node)
                Token.WHITE_SPACE -> Unit
                Token.CODE_LINE -> source(node).let { line ->
                    show(node.startOffset + if (line.startsWith('\t')) 1 else line.take(4).takeWhile { it == ' ' }.length, node.endOffset)
                }
                else -> if (node !== opening) show(node.startOffset, node.endOffset)
            }
        }

        fun verbatim(node: ASTNode, depth: Int) {
            when {
                node.type == Token.BLOCK_QUOTE && node.children.isEmpty() -> sign(node)
                node.children.isEmpty() || depth > DEEPEST -> show(node.startOffset, node.endOffset)
                else -> node.children.forEach { verbatim(it, depth + 1) }
            }
        }
    }
}

private fun Char.isSign() = this in '!'..'/' || this in ':'..'@' || this in '['..'`' || this in '{'..'~'

/** The line that begins at [start], without its line break. */
internal fun CharSequence.lineAt(start: Int): String {
    var end = start
    while (end < length && this[end] != '\n' && this[end] != '\r') end++
    return substring(start, end)
}
