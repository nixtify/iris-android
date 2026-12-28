@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package app.iris.ui.topics

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import app.iris.history.LooseTalk
import app.iris.history.Topic
import app.iris.ui.header.BarAction
import app.iris.ui.header.CollapsibleHeaderLayout
import app.iris.ui.header.PageHeader
import app.iris.ui.header.PageHeaderHeight
import app.iris.ui.header.PageTitle
import app.iris.ui.header.rememberCollapsibleHeaderState
import app.iris.ui.list.Found
import app.iris.ui.list.Piece
import app.iris.ui.list.SearchPage
import app.iris.ui.list.SearchTexts
import app.iris.ui.motion.IrisMotion
import com.anisync.android.R
import com.anisync.android.presentation.components.orion.OrionAccent
import com.anisync.android.presentation.components.orion.OrionEmptyState
import com.anisync.android.presentation.components.orion.OrionSectionTitle

/** What one talked about with Iris, to read it again, to go on with it and to put it in order. [onChat]: back to the chat, where a topic goes on. */
@Composable
internal fun TopicsScreen(onBack: () -> Unit, onChat: () -> Unit, viewModel: TopicsViewModel = hiltViewModel()) = TopicsPages(viewModel.model, onBack, onChat)

@Composable
internal fun TopicsPages(model: TopicsModel, onBack: () -> Unit, onChat: () -> Unit) {
    val bar = remember { SnackbarHostState() }
    val failed = stringResource(R.string.topics_action_failed)
    LaunchedEffect(model.failed) { if (model.failed) { model.failed = false; bar.showSnackbar(failed) } }
    val moves = IrisMotion.level.moves
    // the list is where it was, and a search still open, after something was read
    val kept = rememberSaveableStateHolder()
    val slide = MaterialTheme.motionScheme.slowSpatialSpec<IntOffset>()
    val fade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("topics")) {
        AnimatedContent(
            model.opened, label = "topic-page",
            transitionSpec = {
                val side = if (targetState != null) 1 else -1
                if (!moves) fadeIn(fade) togetherWith fadeOut(fade)
                else (slideInHorizontally(slide) { side * it / 4 } + fadeIn(fade)) togetherWith (slideOutHorizontally(slide) { -side * it / 4 } + fadeOut(fade))
            },
        ) { opened -> if (opened == null) kept.SaveableStateProvider("list") { TopicList(model, onBack) } else ReadingPage(opened, model, onChat) }
        SnackbarHost(bar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
    }
    TopicAsks(model)
}

@Composable
private fun TopicList(model: TopicsModel, onBack: () -> Unit) {
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val below = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val list = rememberLazyListState()
    val header = rememberCollapsibleHeaderState(list, statusBar + PageHeaderHeight.Bar, statusBar + PageHeaderHeight.Open)
    var searching by rememberSaveable { mutableStateOf(false) }
    if (searching) { TopicSearch(model, statusBar) { searching = false }; return }
    val anything = model.all.isNotEmpty() || model.loose.isNotEmpty()
    // while nothing is known, or there is nothing, the page below says so
    val summary = if (model.all.isEmpty()) "" else pluralStringResource(R.plurals.topics_count, model.all.size, model.all.size)
    CollapsibleHeaderLayout(header, header = { collapsed ->
        PageHeader(
            PageTitle(stringResource(R.string.topics), summary, Icons.Outlined.Forum, OrionAccent.Teal, MaterialShapes.Clover4Leaf),
            collapsed, statusBar, onBack, actions = if (anything) listOf(BarAction(Icons.Outlined.Search, R.string.search_open) { searching = true }) else emptyList(),
        )
    }) { top ->
        LazyColumn(
            Modifier.fillMaxSize().testTag("topic-list"), list, PaddingValues(start = 16.dp, top = top + 12.dp, end = 16.dp, bottom = below + 24.dp),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        ) {
            when {
                model.phase == TopicsModel.Phase.LOADING -> item("loading") { Loading(Modifier.animateItem()) }
                model.phase == TopicsModel.Phase.FAILED -> item("failed") { Failed(model, Modifier.animateItem()) }
                !anything -> item("empty") { OrionEmptyState(Icons.Outlined.Forum, stringResource(R.string.topics_empty), Modifier.animateItem(), body = stringResource(R.string.topics_empty_hint)) }
                else -> {
                    itemsIndexed(model.all, key = { _, topic -> topic.id }) { i, topic -> TopicRow(topic, i, model.all.size, model, Modifier.animateItem()) }
                    loose(model)
                }
            }
        }
    }
}

private fun LazyListScope.loose(model: TopicsModel) {
    if (model.loose.isEmpty()) return
    item("loose") { OrionSectionTitle(stringResource(R.string.topics_loose), Modifier.animateItem().semantics(mergeDescendants = true) { heading() }) }
    itemsIndexed(model.loose, key = { _, talk -> talk.id }) { i, talk -> TalkRow(talk, i, model.loose.size, model, Modifier.animateItem()) }
}

@Composable
private fun Loading(modifier: Modifier) {
    val says = stringResource(R.string.topics_loading)
    Box(modifier.fillMaxWidth().padding(vertical = 64.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.semantics { contentDescription = says }) }
}

@Composable
private fun Failed(model: TopicsModel, modifier: Modifier) {
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        OrionEmptyState(Icons.Outlined.ErrorOutline, stringResource(R.string.topics_failed))
        FilledTonalButton(model::again) { Text(stringResource(R.string.earlier_again)) }
    }
}

/** A topic or a talk whose title fits. */
private sealed interface Hit {
    val title: List<Piece>
    data class OfTopic(val topic: Topic, override val title: List<Piece>) : Hit
    data class OfTalk(val talk: LooseTalk, override val title: List<Piece>) : Hit
}

private val Texts = SearchTexts(R.string.topics_search, R.plurals.topics_found, R.string.topics_found_first, titlesOnly = true)

@Composable
private fun TopicSearch(model: TopicsModel, statusBar: Dp, onClose: () -> Unit) {
    val query = rememberTextFieldState()
    val untitled = stringResource(R.string.topic_untitled)
    val found by remember(model, untitled) {
        derivedStateOf {
            val asked = query.text.toString()
            val search = TitleSearch(asked)
            val hits = model.all.mapNotNull { topic -> search.find(topic.title ?: untitled)?.let { Hit.OfTopic(topic, it) } } +
                model.loose.mapNotNull { talk -> search.find(talk.words)?.let { Hit.OfTalk(talk, it) } }
            if (asked.isBlank()) null else Found(asked, hits.take(MOST), hits.size)
        }
    }
    SearchPage(query, found, Texts, statusBar, onClose, key = { hit: Hit -> when (hit) { is Hit.OfTopic -> hit.topic.id; is Hit.OfTalk -> hit.talk.id } }) { i, of, hit ->
        val gap = Modifier.padding(bottom = ListItemDefaults.SegmentedGap)
        when (hit) {
            is Hit.OfTopic -> TopicRow(hit.topic, i, of, model, gap, hit.title)
            is Hit.OfTalk -> TalkRow(hit.talk, i, of, model, gap, hit.title)
        }
    }
}

/** So many hits are shown. */
private const val MOST = 50
