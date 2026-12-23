package com.anisync.android.presentation.home

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.getValue
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.draw.clip
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Who said a line in the conversation. */
enum class Speaker { USER, IRIS, SYSTEM }

/**
 * One message bubble. Shapes use the same big-corner/small-corner rhythm as AniSync's grouped
 * settings cards; colours are the theme's container roles, so every palette works.
 */
/* Layout adapted from Orion Store ui/AiChat.kt UserBubble/AiBubble (e561e91), GPL-3.0. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ChatBubble(
    speaker: Speaker,
    text: String,
    modifier: Modifier = Modifier,
    /** Types the text in quickly, like a streaming reply. The bubble keeps its final size. */
    reveal: Boolean = false,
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
            RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 6.dp, bottomEnd = 24.dp),
            Alignment.Start,
        )
    }
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = alignment,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val body: @Composable () -> Unit = {
            if (reveal) {
                val shown = remember(text) { Animatable(0f) }
                LaunchedEffect(text) {
                    shown.animateTo(text.length.toFloat(), tween((text.length * 24).coerceIn(450, 2000), easing = LinearEasing))
                }
                val whole = remember(text) { AnnotatedString(text) }
                val n = shown.value.toInt().coerceIn(0, text.length)
                // The unrevealed rest is transparent, so the text never changes size.
                Text(
                    text = buildAnnotatedString {
                        append(text.substring(0, n))
                        withStyle(SpanStyle(color = Color.Transparent)) { append(text.substring(n)) }
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    // whole from the start: a screen reader would take every letter typed for a new text and could read it out again
                    modifier = Modifier.clearAndSetSemantics { this.text = whole },
                )
            } else Text(text = text, style = MaterialTheme.typography.bodyLarge)
        }
        // Both sides are bubbles, mirrored: yours ends at the right edge, Iris' starts at the left one. No avatar.
        val user = speaker == Speaker.USER
        Row(Modifier.fillMaxWidth(), horizontalArrangement = if (user) Arrangement.End else Arrangement.Start) {
            Surface(color = container, contentColor = content, shape = shape, modifier = Modifier.weight(1f, fill = false).padding(start = if (user) 48.dp else 0.dp, end = if (user) 0.dp else 48.dp)) {
                Box(Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) { body() }
            }
        }
    }
}

/** What Iris is doing while an answer is made: three dots, or the real step in words ("Lumo wird befragt …"). It lives in the reply's own place and turns into the reply. */
@Composable
fun WorkingBubble(label: String?, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
        Surface(color = scheme.surfaceContainerHigh, contentColor = scheme.onSurfaceVariant, shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 6.dp, bottomEnd = 24.dp), modifier = Modifier.padding(end = 48.dp)) {
            Row(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "working")
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    repeat(3) { i ->
                        val a by t.animateFloat(0.25f, 1f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(600, delayMillis = i * 150), androidx.compose.animation.core.RepeatMode.Reverse), label = "dot$i")
                        Box(Modifier.size(7.dp).graphicsLayer { alpha = a }.background(scheme.primary, CircleShape))
                    }
                }
                if (label != null) Text(label, style = MaterialTheme.typography.bodyMedium)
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
