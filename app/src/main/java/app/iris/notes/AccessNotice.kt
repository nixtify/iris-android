@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package app.iris.notes

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EditOff
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import app.iris.core.CoreWorkspace.Access
import app.iris.core.CoreWorkspace.Part
import com.anisync.android.R

/** Why the notes, or the lists, cannot be changed, or not even be read: [access] is not [Access.Full]. */
@Composable
internal fun AccessNotice(access: Access, modifier: Modifier = Modifier, part: Part = Part.Notes) {
    val title = when (part) {
        Part.Notes -> if (access == Access.ReadOnly) R.string.notes_read_only else R.string.notes_closed
        Part.Lists -> if (access == Access.ReadOnly) R.string.lists_read_only else R.string.lists_closed
    }
    val text = when (access) { Access.Newer -> R.string.notes_newer_why; Access.Closed -> R.string.notes_closed_why; else -> R.string.notes_read_only_why }
    val colors = MaterialTheme.colorScheme
    Surface(modifier.testTag("notes-access"), ListItemDefaults.segmentedShapes(0, 1).shape, colors.errorContainer) {
        ListItem(
            headlineContent = { Text(stringResource(title), style = MaterialTheme.typography.titleMedium) },
            supportingContent = { Text(stringResource(text)) }, leadingContent = { Icon(Icons.Outlined.EditOff, null) },
            colors = ListItemDefaults.colors(containerColor = colors.errorContainer, headlineColor = colors.onErrorContainer, supportingColor = colors.onErrorContainer, leadingIconColor = colors.onErrorContainer),
        )
    }
}
