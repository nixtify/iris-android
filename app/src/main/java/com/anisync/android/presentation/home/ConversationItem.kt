package com.anisync.android.presentation.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.TransformOrigin
import com.anisync.android.presentation.util.LocalAppSettings
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.anisync.android.R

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
        else if (line.notice) NoticeLine(line.text)
        else if (line.text.isNotBlank()) ChatBubble(
            speaker = line.speaker,
            text = line.text,
            reveal = animate && motion && line.speaker != Speaker.USER,
        )
        line.card?.let { card -> ChatCardView(card, viewModel) }
        line.moreCards.forEach { card -> ChatCardView(card, viewModel) }
        if (line.remedy != null || line.unanswered != null) WhatHelps(line, viewModel)
    }
    }
}

/** A notice as docs/DESIGN.md has it: one line on its own surface, not a bubble, because nobody said it. */
@Composable
private fun NoticeLine(text: String) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, contentColor = MaterialTheme.colorScheme.onSurfaceVariant, shape = RoundedCornerShape(16.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Icon(Icons.Outlined.CloudOff, null, Modifier.size(20.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** Under an answer that says why the online AI did not answer: the setting that helps, and the same words once more. */
@Composable
private fun WhatHelps(line: Line, viewModel: HomeViewModel) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        line.remedy?.let { remedy -> FilledTonalButton(onClick = { viewModel.openRemedy(remedy) }) { Text(stringResource(R.string.agent_open_settings)) } }
        if (line.unanswered != null) OutlinedButton(onClick = { viewModel.sendAgain(line) }) { Text(stringResource(R.string.agent_send_again)) }
    }
}
