@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.anisync.android.presentation.home.cards

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon
import com.anisync.android.presentation.components.orion.OrionSpinner
import com.anisync.android.presentation.components.orion.orionReveal
import com.anisync.android.presentation.components.orion.orionTonal

/**
 * The frame every result card shares, in the manner of the settings pages: a tinted surface that fades into the chat, a large shape
 * turning in the corner, the card's icon on a smaller shape and its title in the accent. [content] sits below the header.
 * Orion ui/Settings.kt Page and Bento, adapted for result cards.
 */
@Composable
fun OrionCard(
    title: String,
    icon: ImageVector,
    accent: Color,
    shape: RoundedPolygon,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val (bg, fg) = orionTonal(accent)
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onSurface) { Box(Modifier.background(Brush.verticalGradient(listOf(bg, MaterialTheme.colorScheme.surfaceContainer)))) {
        OrionSpinner(shape, fg.copy(.08f), 120.dp, Modifier.align(Alignment.TopEnd).offset(34.dp, (-30).dp), periodMs = 40_000)
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(28.dp).background(fg.copy(.14f), shape.toShape()), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(16.dp), tint = fg) }
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmallEmphasized, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    subtitle?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = fg.copy(.8f)) }
                }
            }
            content()
        }
    } }
}

/** A tile inside a card: a soft, slightly translucent surface so the card's tint shows through. Rows ride in one after the other. */
@Composable
fun CardTile(modifier: Modifier = Modifier, index: Int = 0, content: @Composable () -> Unit) {
    Surface(modifier.fillMaxWidth().orionReveal(index), shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = .72f), contentColor = MaterialTheme.colorScheme.onSurface) { content() }
}

/** A hero tile for one big fact (the next room, the next lesson): the accent's tonal pair with a large turning shape behind the text. */
@Composable
fun CardHero(accent: Color, shape: RoundedPolygon, modifier: Modifier = Modifier, content: @Composable ColumnScope.(Color) -> Unit) {
    val (bg, fg) = orionTonal(accent)
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(bg)) {
        OrionSpinner(shape, fg.copy(.10f), 150.dp, Modifier.align(Alignment.BottomEnd).offset(44.dp, 44.dp), periodMs = 36_000)
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) { content(fg) }
    }
}
