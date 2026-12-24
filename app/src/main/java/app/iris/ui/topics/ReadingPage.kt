@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package app.iris.ui.topics

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.iris.history.EarlierChat
import app.iris.history.Reading
import app.iris.ui.ChatMeasures
import app.iris.ui.ConversationList
import app.iris.ui.earlier.EarlierRow
import app.iris.ui.header.BarAction
import app.iris.ui.header.PageHeader
import app.iris.ui.header.PageHeaderHeight
import app.iris.ui.header.PageTitle
import com.anisync.android.R
import com.anisync.android.presentation.components.orion.OrionAccent
import com.anisync.android.presentation.components.orion.OrionEmptyState
import com.anisync.android.presentation.home.ChatCardView

private val GoOnHeight = 56.dp

/**
 * A topic, or a talk without one, to read from its end. Nothing of it reaches the model until the user goes on with it. A talk without a
 * topic can be moved to one first.
 */
@Composable
internal fun ReadingPage(opened: TopicsModel.Opened, model: TopicsModel, onChat: () -> Unit) {
    BackHandler(onBack = model::close)
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val below = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bar = statusBar + PageHeaderHeight.Bar
    val topic = (opened.what as? Reading.OfTopic)?.id
    // the page keeps its name while it leaves because its topic is gone
    var title by remember(opened) { mutableStateOf("") }
    if (topic != null) model.topic(topic)?.let { title = it.name }
    val talk = (opened.what as? Reading.OfTalk)?.let { what -> model.loose.firstOrNull { it.id == what.id } }
    val page = MaterialTheme.colorScheme.background
    val goesOn = topic != null && topic !in model.going
    Box(Modifier.fillMaxSize().background(page).semantics { isTraversalGroup = true }.testTag("reading")) {
        val end = if (goesOn) GoOnHeight + 16.dp else 0.dp
        if (opened.chat.state == EarlierChat.State.NOTHING) OrionEmptyState(Icons.Outlined.ChatBubbleOutline, stringResource(R.string.topic_nothing_said), Modifier.padding(top = bar))
        // not in the list, which would hold on to this row and stand at the oldest line instead of the last one
        else if (opened.chat.lines.isEmpty()) EarlierRow(opened.chat.state, pull = null, onAsk = { opened.chat.load() }, Modifier.padding(top = bar + 8.dp))
        else ConversationList(
            emptyList(), PaddingValues(start = 16.dp, top = bar + 8.dp, end = 16.dp, bottom = below + end + 24.dp),
            card = { ChatCardView(it, viewModel = null) }, help = {}, modifier = Modifier.fillMaxSize().testTag("said"), earlier = opened.chat,
        )
        Box(Modifier.fillMaxWidth().height(bar).semantics { isTraversalGroup = true; traversalIndex = -1f }) {
            PageHeader(
                PageTitle(if (topic == null) stringResource(R.string.talk_page) else title, "", Icons.Outlined.Forum, OrionAccent.Teal, MaterialShapes.Clover4Leaf), collapseFraction = 1f, statusBar, model::close,
                actions = if (talk == null) emptyList() else listOf(BarAction(Icons.AutoMirrored.Outlined.DriveFileMove, R.string.topic_move) { model.askPlace(talk) }),
            )
        }
        if (goesOn) {
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(below + end + 24.dp).background(Brush.verticalGradient(listOf(page.copy(alpha = 0f), page))))
            Button(
                { model.goOn(topic, onChat) }, ButtonDefaults.shapes(),
                Modifier.align(Alignment.BottomCenter).padding(start = 16.dp, end = 16.dp, bottom = below + 16.dp).widthIn(max = ChatMeasures.MaxWidth).fillMaxWidth().heightIn(min = GoOnHeight).testTag("go-on"),
            ) { Text(stringResource(R.string.topic_go_on), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center) }
        }
    }
}
