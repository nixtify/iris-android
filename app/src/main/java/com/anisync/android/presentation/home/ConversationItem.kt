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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/* Entrance adapted from Orion Store ui/AiChat.kt (e561e91), GPL-3.0; see docs/ORION_UI.md. */
/**
 * One line of the conversation, the same in the main chat and in the assistant overlay: a freshly added line slides up
 * out of the input bar and settles in place, and result cards sit under the bubble. A model's answer grows as it is written; one
 * that comes in one piece types itself in.
 * Plays once per line; scrolling it out and back in must not replay it. [placement] is the lazy list's item animation.
 */
@Composable
fun ConversationItem(line: Line, modifier: Modifier = Modifier, card: @Composable (app.iris.assistant.ChatCard) -> Unit) {
    val motion by LocalAppSettings.current.bouncyAnimations.collectAsState()
    val animate = remember { val f = line.fresh; line.fresh = false; f }
    com.anisync.android.presentation.components.orion.OrionMessageEntrance(line.speaker == Speaker.USER, animate, modifier) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val written = line.text.isNotBlank()
        val working = line.working && (!written || line.busy)
        if (written || working) Column(Modifier.readOutWhenDone(line), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (written) ChatBubble(
                speaker = line.speaker,
                text = line.text,
                reveal = animate && motion && !line.streamed && line.speaker != Speaker.USER,
            )
            if (working) WorkingBubble(line.status)
        }
        line.card?.let { card(it) }
        line.moreCards.forEach { card(it) }
    }
    }
}

/** TalkBack reads Iris's answer by itself, once, when it is finished; while it grows it can be read by touch only. */
private fun Modifier.readOutWhenDone(line: Line): Modifier = if (line.speaker != Speaker.IRIS) this else semantics(mergeDescendants = true) {
    if (!line.working) liveRegion = LiveRegionMode.Polite
}
