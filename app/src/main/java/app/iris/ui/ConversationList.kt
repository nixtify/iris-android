package app.iris.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.iris.assistant.ChatCard
import app.iris.history.EarlierChat
import app.iris.ui.earlier.EarlierRow
import app.iris.ui.earlier.PullToEarlier
import app.iris.ui.earlier.ReadsOn
import app.iris.ui.earlier.TalkDivider
import app.iris.ui.earlier.offersEarlier
import com.anisync.android.presentation.home.ChatFollow
import com.anisync.android.presentation.home.ConversationItem
import com.anisync.android.presentation.home.Line
import com.anisync.android.presentation.home.Speaker
import com.anisync.android.presentation.home.followNewest
import com.anisync.android.presentation.home.growsBelowTheReader
import com.anisync.android.presentation.home.rememberChatFollow
import com.anisync.android.presentation.home.cards.LocalCardsLive

/**
 * The conversation, the same in the chat and in the assistant window. It is laid out from the bottom: the newest line stays above the
 * controls while it grows, unless the reader scrolled up. The room between the lines comes from [groupLines]. [card] draws a result card,
 * [help] what helps when nobody answered. Above the [lines] of now stand those of the [earlier] talks the user asked for, and the way to more.
 * [onGoOn] takes up the topic of one of them.
 */
@Composable
fun ConversationList(
    lines: List<Line>,
    contentPadding: PaddingValues,
    card: @Composable (ChatCard) -> Unit,
    help: @Composable (Line) -> Unit,
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    follow: ChatFollow = rememberChatFollow(),
    earlier: EarlierChat? = null,
    pull: PullToEarlier? = null,
    onGoOn: ((topic: String) -> Unit)? = null,
) {
    val older = earlier?.lines.orEmpty()
    // An answer changes with every piece that is written, its place among the others hardly ever.
    val groups by remember(lines, older) { derivedStateOf { groupLines(lines, older) } }
    if (earlier != null) ReadsOn(earlier, state, lines.size)
    LazyColumn(
        state = state,
        reverseLayout = true,
        modifier = modifier.followNewest(state, lines.size, sent = lines.count { it.speaker == Speaker.USER }, follow).offersEarlier(earlier).then(pull?.moved ?: Modifier),
        contentPadding = contentPadding,
        // a short conversation stands at the top; left alone, a list laid out from the bottom would put it there
        verticalArrangement = Arrangement.Top,
    ) {
        itemsIndexed(lines.asReversed(), key = { _, line -> line.id }) { index, line ->
            LineOfTalk(line, groups.getOrElse(groups.lastIndex - index) { LineInGroup() }, help, card, onGoOn, if (index == 0) Modifier.growsBelowTheReader(state, follow) else Modifier)
        }
        itemsIndexed(older.asReversed(), key = { _, line -> line.id }) { index, line ->
            // it fades in where it stands; everything that moves is the pull's
            val appears = Modifier.animateItem(fadeInSpec = MaterialTheme.motionScheme.defaultEffectsSpec(), placementSpec = null, fadeOutSpec = null)
            LineOfTalk(line, groupAt(older, older.lastIndex - index), help, card, onGoOn, appears)
        }
        if (earlier != null && earlier.state != EarlierChat.State.NOTHING) item(PullToEarlier.EARLIER_KEY) { EarlierRow(earlier.state, pull, onAsk = { earlier.load() }) }
    }
}

/** A line, and above the first of a talk the divider that says which one it is. */
@Composable
private fun LineOfTalk(line: Line, group: LineInGroup, help: @Composable (Line) -> Unit, card: @Composable (ChatCard) -> Unit, onGoOn: ((String) -> Unit)?, modifier: Modifier) {
    Column(modifier) {
        if (group.opens != null) {
            Spacer(Modifier.height(group.gapAbove))
            TalkDivider(group.opens, onGoOn = onGoOn.takeIf { line.past })
        }
        CompositionLocalProvider(LocalCardsLive provides !line.past) {
            ConversationItem(line, group = if (group.opens == null) group else group.copy(gapAbove = 0.dp), help = help, card = card)
        }
    }
}
