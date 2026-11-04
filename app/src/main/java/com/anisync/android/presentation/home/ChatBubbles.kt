package com.anisync.android.presentation.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Who said a line in the conversation. */
enum class Speaker { USER, IRIS, SYSTEM }

/**
 * One message bubble. Shapes use the same big-corner/small-corner rhythm as AniSync's grouped
 * settings cards; colours are the theme's container roles, so every palette works.
 */
@Composable
fun ChatBubble(
    speaker: Speaker,
    text: String,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val (container, content, shape, alignment) = when (speaker) {
        Speaker.USER -> BubbleStyle(
            scheme.primaryContainer, scheme.onPrimaryContainer,
            RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 24.dp, bottomEnd = 6.dp),
            Alignment.End,
        )
        Speaker.IRIS -> BubbleStyle(
            scheme.surfaceContainerHigh, scheme.onSurface,
            RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 6.dp, bottomEnd = 24.dp),
            Alignment.Start,
        )
        Speaker.SYSTEM -> BubbleStyle(
            scheme.secondaryContainer.copy(alpha = 0.5f), scheme.onSecondaryContainer,
            RoundedCornerShape(24.dp),
            Alignment.CenterHorizontally,
        )
    }
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = alignment,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Surface(color = container, contentColor = content, shape = shape) {
            Box(modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
                Text(text = text, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

private data class BubbleStyle(
    val container: androidx.compose.ui.graphics.Color,
    val content: androidx.compose.ui.graphics.Color,
    val shape: androidx.compose.ui.graphics.Shape,
    val alignment: Alignment.Horizontal,
)
