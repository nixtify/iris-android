package app.iris.ui.header

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.Dp

/** The ground of what hangs below a header, like tabs or a path. Entries fade out over [gap] before they go under it; at the start of a list this lies in the gap. */
@Composable
fun Modifier.headerStrip(gap: Dp): Modifier {
    val ground = MaterialTheme.colorScheme.background
    return drawBehind {
        drawRect(ground)
        val fade = gap.toPx()
        drawRect(Brush.verticalGradient(listOf(ground, ground.copy(alpha = 0f)), size.height, size.height + fade), Offset(0f, size.height), Size(size.width, fade))
    }
}
