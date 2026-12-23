package app.iris.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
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
 * controls while it grows, unless the reader scrolled up. [card] draws a result card, [help] what helps when nobody answered, [head] is what stands above the oldest line.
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
    head: LazyListScope.() -> Unit = {},
) {
    LazyColumn(
        state = state,
        reverseLayout = true,
        modifier = modifier.followNewest(state, lines.size, sent = lines.count { it.speaker == Speaker.USER }, follow),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(lines.asReversed(), key = { _, line -> line.id }) { index, line ->
            ConversationItem(line, if (index == 0) Modifier.growsBelowTheReader(state, follow) else Modifier, help, card)
        }
        head()
    }
}
