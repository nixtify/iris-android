package com.anisync.android.presentation.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.iris.skills.ClockFormat
import app.iris.ui.ChatMeasures
import app.iris.ui.LineInGroup
import app.iris.ui.atWork
import app.iris.ui.motion.IrisMotion
import app.iris.ui.speaks
import app.iris.ui.written
import com.anisync.android.R
import java.time.ZoneId

/* Entrance adapted from Orion Store ui/AiChat.kt (e561e91), GPL-3.0; see docs/ORION_UI.md. */
/**
 * One line of the conversation, the same in the main chat and in the assistant overlay: a freshly added line slides up
 * out of the input bar and settles in place, and result cards sit under the bubble. A model's answer grows as it is written; one
 * that comes in one piece types itself in.
 * [group] says how it joins the line above, [help] is what stands under an answer that says why there is none.
 * Plays once per line; scrolling it out and back in must not replay it.
 */
@Composable
fun ConversationItem(line: Line, modifier: Modifier = Modifier, group: LineInGroup = LineInGroup(), help: @Composable (Line) -> Unit, card: @Composable (app.iris.assistant.ChatCard) -> Unit) {
    val animate = remember { val f = line.fresh; line.fresh = false; f }
    com.anisync.android.presentation.components.orion.OrionMessageEntrance(line.speaker == Speaker.USER, animate, modifier.padding(top = group.gapAbove)) {
    Column(verticalArrangement = Arrangement.spacedBy(ChatMeasures.WithinGroup)) {
        val said = saidBy(line)
        // what is said in one line is read in one go, and what Iris is doing with it
        if (line.written || line.atWork || line.said.isNotEmpty()) Column(Modifier.readInOneGo(line, said), verticalArrangement = Arrangement.spacedBy(ChatMeasures.WithinGroup)) {
            line.said.forEachIndexed { i, text -> ChatBubble(speaker = line.speaker, text = text, opensGroup = i == 0 && !group.continuesBubbles) }
            if (line.written && line.notice) NoticeLine(line.text)
            else if (line.written) ChatBubble(
                speaker = line.speaker,
                text = line.text,
                opensGroup = line.said.isEmpty() && !group.continuesBubbles,
                reveal = animate && IrisMotion.level.moves && !line.streamed && line.speaker != Speaker.USER,
            )
            if (line.atWork) WorkLine(line.status)
        }
        // cards hold things to tap, so they are not read in one go; the first says whose they are if no bubble does
        val cards = listOfNotNull(line.card) + line.moreCards
        cards.forEachIndexed { i, it ->
            Box(Modifier.widthIn(max = ChatMeasures.MaxWidth).then(if (i == 0 && !line.speaks) Modifier.semantics { contentDescription = said } else Modifier)) { card(it) }
        }
        if (line.remedy != null || line.unanswered != null) help(line)
    }
    }
}

/** Who said the line and when, for a screen reader: for the eye the side says the one, and nothing the other. */
@Composable
private fun saidBy(line: Line): String {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val time = remember(line, context, locale) { ClockFormat.format(context, line.at.atZone(ZoneId.systemDefault()).toLocalTime(), locale) }
    return stringResource(if (line.speaker == Speaker.USER) R.string.chat_said_by_you else R.string.chat_said_by_iris, time)
}

/** A stop of TalkBack: who, when, and the text. It reads Iris's answer by itself, once, when it is finished; while it grows, and in an earlier talk, by touch only. */
private fun Modifier.readInOneGo(line: Line, said: String): Modifier = semantics(mergeDescendants = true) {
    if (line.speaks) contentDescription = said
    if (line.speaker == Speaker.IRIS && !line.working && !line.past) liveRegion = LiveRegionMode.Polite
}

/** A notice as docs/DESIGN.md has it: one line on its own surface, not a bubble, because nobody said it. */
@Composable
private fun NoticeLine(text: String) {
    Surface(Modifier.widthIn(max = ChatMeasures.MaxWidth), color = MaterialTheme.colorScheme.surfaceContainer, contentColor = MaterialTheme.colorScheme.onSurfaceVariant, shape = RoundedCornerShape(16.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Icon(Icons.Outlined.CloudOff, null, Modifier.size(20.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** Under an answer that says why the online AI did not answer: the setting that helps, and the same words once more. */
@Composable
fun WhatHelps(line: Line, viewModel: HomeViewModel) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        line.remedy?.let { remedy -> FilledTonalButton(onClick = { viewModel.openRemedy(remedy) }) { Text(stringResource(R.string.agent_open_settings)) } }
        if (line.unanswered != null) OutlinedButton(onClick = { viewModel.sendAgain(line) }) { Text(stringResource(R.string.agent_send_again)) }
    }
}
