package app.iris.undo

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalResources
import com.anisync.android.R

/**
 * Says [undo] at the bottom of a page: what was deleted, with the offer to bring it back ([onUndo]), and what did not come back.
 * [onDone] is called when it has been said. The next thing that is deleted takes its place.
 */
@Composable
fun UndoBar(undo: Undo<*>?, bar: SnackbarHostState, onUndo: () -> Unit, onDone: () -> Unit) {
    val resources = LocalResources.current
    val take by rememberUpdatedState(onUndo)
    val done by rememberUpdatedState(onDone)
    LaunchedEffect(undo) {
        when (undo) {
            null -> return@LaunchedEffect
            is Undo.Offer -> {
                val count = undo.deleted.gone.size
                val result = bar.showSnackbar(
                    if (undo.failed) resources.getString(R.string.undo_failed) else resources.getQuantityString(R.plurals.undo_deleted, count, count),
                    resources.getString(R.string.local_undo),
                    duration = if (count == 1 && !undo.failed) SnackbarDuration.Short else SnackbarDuration.Long,
                )
                if (result == SnackbarResult.ActionPerformed) take() else done()
            }
            is Undo.NoPlace -> {
                bar.showSnackbar(resources.getQuantityString(R.plurals.undo_no_place, undo.count, undo.count), duration = SnackbarDuration.Long)
                done()
            }
        }
    }
}
