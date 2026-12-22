package com.anisync.android.presentation.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.TransformOrigin
import com.anisync.android.presentation.util.LocalAppSettings
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/* Entrance adapted from Orion Store ui/AiChat.kt (e561e91), GPL-3.0; see docs/ORION_UI.md. */
/**
 * One line of the conversation, the same in the main chat and in the assistant overlay: a freshly added line slides up
 * out of the input bar and settles in place, replies type themselves in, and result cards sit under the bubble.
 * Plays once per line; scrolling it out and back in must not replay it. [placement] is the lazy list's item animation.
 */
@Composable
fun ConversationItem(line: Line, viewModel: HomeViewModel, modifier: Modifier = Modifier) {
    val motion by LocalAppSettings.current.bouncyAnimations.collectAsState()
    val animate = remember { val f = line.fresh; line.fresh = false; f }
    com.anisync.android.presentation.components.orion.OrionMessageEntrance(line.speaker == Speaker.USER, animate, modifier) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (line.working) WorkingBubble(line.status)
        else if (line.text.isNotBlank()) ChatBubble(
            speaker = line.speaker,
            text = line.text,
            reveal = animate && motion && line.speaker != Speaker.USER,
        )
        line.card?.let { card -> ChatCardView(card, viewModel) }
        line.moreCards.forEach { card -> ChatCardView(card, viewModel) }
    }
    }
}
