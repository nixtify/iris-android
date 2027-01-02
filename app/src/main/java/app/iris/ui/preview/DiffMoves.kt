package app.iris.ui.preview

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.animateBounds
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LookaheadScope
import androidx.compose.ui.unit.dp
import app.iris.draft.ChangeKind
import app.iris.draft.DraftRow
import app.iris.ui.motion.IrisMotion
import kotlinx.coroutines.delay

/** Which rows travel when a rebuild is shown, and where they set off (docs/DESIGN.md, section 7). */
internal object DiffMoves {
    const val MOST = 8
    const val STAGGER_MS = 45L
    /** The panel opens first, or nobody sees where they started. */
    const val START_MS = 250L

    /** The rows that travel, in the order of the list. */
    fun movers(rows: List<DraftRow>): List<DraftRow> = rows.filter { ChangeKind.MOVED in it.kinds && it.from != null }.take(MOST)

    /** [rows] with those [waiting] still where they come from: behind the last row of that folder or list, else at the top. */
    fun arrange(rows: List<DraftRow>, waiting: List<DraftRow>): List<DraftRow> {
        if (waiting.isEmpty()) return rows
        val held = waiting.mapTo(HashSet()) { it.obj to it.id }
        val shown = rows.filterNot { it.obj to it.id in held }.toMutableList()
        waiting.asReversed().forEach { row ->
            val from = row.from.orEmpty()
            // not behind one that waits there too: they would stand in the wrong order
            val behind = if (from.isEmpty()) -1 else shown.indexOfLast { it.path == from && it.obj to it.id !in held || it.path + it.title == from }
            shown.add(behind + 1, row.copy(path = from))
        }
        return shown
    }

    /** The [movers] in the order in which they set off: of those that go down the lowest first, so that none has to pass another. */
    fun departures(rows: List<DraftRow>, movers: List<DraftRow>): List<DraftRow> {
        fun places(list: List<DraftRow>) = list.withIndex().associate { (at, row) -> (row.obj to row.id) to at }
        val start = places(arrange(rows, movers))
        val end = places(rows)
        val (up, down) = movers.partition { row -> (row.obj to row.id).let { end.getValue(it) < start.getValue(it) } }
        return down.asReversed() + up
    }

    /** Whether [row] needs its folder or list named above it: that one did not change, or does not stand right there. */
    fun headed(before: DraftRow?, row: DraftRow): Boolean =
        row.path.isNotEmpty() && (before == null || before.path != row.path && before.path + before.title != row.path)
}

/**
 * The [rows], the moved ones gliding once from their old place to their new one. With animations removed they stand at the new place from
 * the start, and the line under the title says where they come from.
 */
@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MovingRows(draft: String, revision: Long, rows: List<DraftRow>, compact: Boolean, row: @Composable (DraftRow, Modifier) -> Unit) {
    val moves = IrisMotion.level.moves
    val movers = remember(rows) { DiffMoves.movers(rows) }
    val departures = remember(rows) { DiffMoves.departures(rows, movers) }
    var gone by rememberSaveable(draft, revision) { mutableIntStateOf(0) }
    LaunchedEffect(movers, moves) {
        if (!moves || gone >= movers.size) return@LaunchedEffect
        delay(DiffMoves.START_MS)
        while (gone < movers.size) { gone++; delay(DiffMoves.STAGGER_MS) }
    }
    val waiting = if (moves) movers - departures.take(gone).toSet() else emptyList()
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Rect>()
    LookaheadScope {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val shown = DiffMoves.arrange(rows, waiting)
            shown.forEachIndexed { at, it ->
                key(it.obj, it.id) {
                    if (DiffMoves.headed(shown.getOrNull(at - 1), it)) PathHeader(it, compact)
                    row(it, Modifier.animateBounds(this@LookaheadScope, boundsTransform = { _, _ -> spec }))
                }
            }
        }
    }
}
