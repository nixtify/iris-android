package com.anisync.android.presentation.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/**
 * One line of the conversation, the same in the main chat and in the assistant overlay: a freshly added line slides up
 * out of the input bar and settles in place, replies type themselves in, and result cards sit under the bubble.
 * Plays once per line; scrolling it out and back in must not replay it. [placement] is the lazy list's item animation.
 */
@Composable
fun ConversationItem(line: Line, viewModel: HomeViewModel, modifier: Modifier = Modifier) {
    val animate = remember { val f = line.fresh; line.fresh = false; f }
    val rise = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (animate) rise.animateTo(1f, spring(0.8f, Spring.StiffnessMediumLow))
    }
    Column(
        modifier = modifier.then(
            if (animate) Modifier.graphicsLayer {
                val p = rise.value
                translationY = (1f - p) * 160.dp.toPx()
                translationX = (1f - p) * -40.dp.toPx()
                scaleX = 0.85f + 0.15f * p
                scaleY = 0.85f + 0.15f * p
                alpha = (p * 1.6f).coerceIn(0f, 1f)
            } else Modifier
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (line.text.isNotBlank()) ChatBubble(
            speaker = line.speaker,
            text = line.text,
            reveal = animate && line.speaker != Speaker.USER,
        )
        line.card?.let { card -> ChatCardView(card, viewModel) }
    }
}
