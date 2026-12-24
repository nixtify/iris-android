package app.iris.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import app.iris.assistant.ChatCard
import com.anisync.android.presentation.home.ChatFollow
import com.anisync.android.presentation.home.ConversationItem
import com.anisync.android.presentation.home.Line
import com.anisync.android.presentation.home.Speaker
import com.anisync.android.presentation.home.followNewest
import com.anisync.android.presentation.home.growsBelowTheReader
import com.anisync.android.presentation.home.rememberChatFollow

/**
 * The conversation, the same in the chat and in the assistant window. It is laid out from the bottom: the newest line stays above the
 * controls while it grows, unless the reader scrolled up. The room between the lines comes from [groupLines]. [card] draws a result card,
 * [help] what helps when nobody answered.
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
) {
    // An answer changes with every piece that is written, its place among the others hardly ever.
    val groups by remember(lines) { derivedStateOf { groupLines(lines) } }
    LazyColumn(
        state = state,
        reverseLayout = true,
        modifier = modifier.followNewest(state, lines.size, sent = lines.count { it.speaker == Speaker.USER }, follow),
        contentPadding = contentPadding,
        // a short conversation stands at the top; left alone, a list laid out from the bottom would put it there
        verticalArrangement = Arrangement.Top,
    ) {
        itemsIndexed(lines.asReversed(), key = { _, line -> line.id }) { index, line ->
            ConversationItem(line, if (index == 0) Modifier.growsBelowTheReader(state, follow) else Modifier, groups.getOrElse(groups.lastIndex - index) { LineInGroup() }, help, card)
        }
    }
}
