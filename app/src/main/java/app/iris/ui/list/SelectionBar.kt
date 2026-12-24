package app.iris.ui.list

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.iris.ui.header.PageHeaderHeight
import com.anisync.android.R

/** A symbol in a bar, with the word TalkBack says for it. */
class BarAction(val icon: ImageVector, @param:StringRes val label: Int, val enabled: Boolean = true, val run: () -> Unit)

/** Stands in the place of the header, as tall as its bar, while entries are selected: how many, and what can be done with them. */
@Composable
fun SelectionBar(count: Int, statusBar: Dp, onClose: () -> Unit, actions: List<BarAction>, modifier: Modifier = Modifier) {
    val icons = IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)
    Row(
        modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(top = statusBar).height(PageHeaderHeight.Bar).padding(horizontal = 4.dp).testTag("selection-bar"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClose, colors = icons) { Icon(Icons.Outlined.Close, stringResource(R.string.select_end)) }
        val style = MaterialTheme.typography.titleMedium
        Text(
            pluralStringResource(R.plurals.select_count, count, count), Modifier.weight(1f).padding(horizontal = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
            color = MaterialTheme.colorScheme.onSurface, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis, autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = style.fontSize),
        )
        actions.forEach { action -> IconButton(action.run, enabled = action.enabled, colors = icons) { Icon(action.icon, stringResource(action.label)) } }
    }
}
