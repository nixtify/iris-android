@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package app.iris.tasks

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.iris.ui.list.MarkedText
import app.iris.ui.list.Piece
import app.iris.ui.list.SearchPage
import app.iris.ui.list.SearchTexts
import com.anisync.android.R
import com.anisync.android.presentation.components.orion.orionTonal

private val Search = SearchTexts(R.string.tasks_search_hint, R.plurals.tasks_search_count, R.string.tasks_search_first)

/** The search in all lists, a page of its own. A hit can be ticked where it stands. */
@Composable
internal fun TaskSearchPage(view: TasksView, statusBar: Dp) {
    val browser = view.browser
    val search = browser.search
    val colors = browser.overview?.lists.orEmpty().associate { it.id to TaskColor.of(it.color) }
    LaunchedEffect(search) { search.follow() }
    Box(Modifier.fillMaxSize()) {
        SearchPage(search.query, search.found, Search, statusBar, search::end, { it.item.id }, place = search.place) { i, n, hit ->
            TaskHitRow(hit, i, n, view.words, colors[hit.list] ?: TaskColor.NONE, { browser.changes.tick(setOf(hit.item.id), !hit.item.done, of = hit.list) }) { browser.changes.askTitle(hit.item) }
        }
        TaskSaidBar(browser, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
        TaskWindows(browser.changes)
    }
}

/** The box, what was found, and the list it is in. Due date and priority are for whoever opens it. */
@Composable
internal fun TaskHitRow(hit: TaskHit, i: Int, n: Int, words: TaskWords, color: TaskColor, onTick: () -> Unit, onOpen: () -> Unit) {
    val item = hit.item
    val colors = MaterialTheme.colorScheme
    val shape = ListItemDefaults.segmentedShapes(i, n).shape
    val title = words.title(item)
    // the quantity is not part of what was searched
    val amount = title.removeSuffix(item.title)
    val pieces = if (amount.isEmpty()) hit.title else listOf(Piece(amount)) + hit.title
    val inList = stringResource(R.string.tasks_in_list)
    Surface(Modifier.padding(bottom = 2.dp), shape, colors.surfaceContainer) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onOpen).testTag("hit-${item.id}").heightIn(min = 60.dp).padding(start = 4.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(item.done, onCheckedChange = { onTick() }, Modifier.size(48.dp).semantics { contentDescription = title }.testTag("tick-${item.id}"))
            Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                MarkedText(
                    pieces, MaterialTheme.typography.bodyLarge.copy(hyphens = Hyphens.Auto, textDecoration = TextDecoration.LineThrough.takeIf { item.done }),
                    if (item.done) colors.onSurfaceVariant else colors.onSurface,
                )
                if (hit.found.isNotEmpty()) MarkedText(hit.found, MaterialTheme.typography.bodyMedium, colors.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Checklist, inList, Modifier.size(16.dp), tint = orionTonal(color.accent).second)
                    Text(hit.listName, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
