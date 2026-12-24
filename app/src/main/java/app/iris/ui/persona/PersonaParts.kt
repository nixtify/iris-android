package app.iris.ui.persona

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/** A sentence above the sections, with at most one button. With large text the button stands below, so that the sentence keeps the width. */
@Composable
internal fun PersonaNotice(icon: ImageVector, text: String, button: String? = null, onClick: () -> Unit = {}) =
    Surface(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(20.dp)) {
        val below = largeText()
        val action: @Composable () -> Unit = { if (button != null) TextButton(onClick) { Text(button) } }
        Column(Modifier.padding(start = 16.dp, end = if (button == null || below) 16.dp else 8.dp, top = 12.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(icon, null)
                Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                if (!below) action()
            }
            if (below) Row(Modifier.align(Alignment.End)) { action() }
        }
    }

/** Text so large that a button beside something else takes too much of the width. */
@Composable
internal fun largeText(): Boolean = LocalDensity.current.fontScale > 1.3f

/** The quiet line that closes a page. */
@Composable
internal fun SmallPrint(text: String) =
    Text(text, Modifier.padding(horizontal = 16.dp, vertical = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
