package app.iris.draft

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.iris.core.CoreWorkspace
import app.iris.log.IrisLog
import com.anisync.android.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * On the pages of the notes and lists, while Iris rebuilds them or the person has not decided: the page shows how things are now, and may
 * still be written on. Nothing when there is no rebuild.
 */
@Composable
internal fun RebuildHint(modifier: Modifier = Modifier) {
    val context = LocalContext.current.applicationContext
    val changed by CoreWorkspace.drafts.collectAsStateWithLifecycle()
    val rebuild by produceState<CoreWorkspace.Rebuild?>(null, changed) {
        value = withContext(Dispatchers.IO) {
            try { CoreWorkspace.rebuild(context) } catch (e: Exception) {
                IrisLog.w("Draft", "asking about a rebuild failed: ${e.javaClass.simpleName}")
                null
            }
        }
    }
    val words = when (rebuild) {
        CoreWorkspace.Rebuild.BUILDING -> R.string.draft_building
        CoreWorkspace.Rebuild.WAITING -> R.string.draft_waiting
        null -> return
    }
    val colors = MaterialTheme.colorScheme
    Surface(modifier.fillMaxWidth().testTag("rebuild-hint"), shape = RoundedCornerShape(16.dp), color = colors.secondaryContainer, contentColor = colors.onSecondaryContainer) {
        Row(Modifier.padding(16.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Icon(Icons.AutoMirrored.Outlined.DriveFileMove, null, Modifier.size(20.dp))
            Text(stringResource(words), style = MaterialTheme.typography.bodyMedium)
        }
    }
}
