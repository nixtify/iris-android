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
 * Says at the bottom of a page that something was [deleted] and offers it back. [onUndo] brings it back and answers how many entries
 * found no place any more; that is said too. [onDone] is called when the offer is over. A page that keeps [deleted] across a rotation
 * keeps the offer as well. The next thing that is deleted takes its place.
 */
@Composable
fun UndoBar(deleted: Deleted<*>?, bar: SnackbarHostState, onUndo: () -> Int, onDone: () -> Unit) {
    val resources = LocalResources.current
    val undo by rememberUpdatedState(onUndo)
    val done by rememberUpdatedState(onDone)
    LaunchedEffect(deleted) {
        val count = deleted?.gone?.size ?: return@LaunchedEffect
        val taken = bar.showSnackbar(
            resources.getQuantityString(R.plurals.undo_deleted, count, count), resources.getString(R.string.local_undo),
            duration = if (count == 1) SnackbarDuration.Short else SnackbarDuration.Long,
        ) == SnackbarResult.ActionPerformed
        val lost = if (taken) undo() else 0
        if (lost > 0) bar.showSnackbar(resources.getQuantityString(R.plurals.undo_no_place, lost, lost), duration = SnackbarDuration.Long)
        done()
    }
}
