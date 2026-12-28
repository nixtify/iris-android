package app.iris.ui.list

import androidx.activity.compose.BackHandler
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.anisync.android.R

/** What a search for [query] found: the [first] of [total] hits, at most 50. [leftOut] are short words that nothing has besides the others: the hits were found without them. */
data class Found<T>(val query: String, val first: List<T>, val total: Int, val leftOut: List<String> = emptyList())

/** The words of a search that depend on what is searched. [first] gets the number of shown and of all hits. [titlesOnly]: there is nothing else to look in, so short words are no exception. */
class SearchTexts(@param:StringRes val hint: Int, @param:PluralsRes val count: Int, @param:StringRes val first: Int, val titlesOnly: Boolean = false)

/** Where a search stands. Whoever opens hits in the place of the search keeps it, so that the person comes back to the same line and not to the keyboard. */
@Stable
class SearchPlace(val list: LazyListState = LazyListState(), read: String? = null, hasBegun: Boolean = false) {
    /** The query whose hits stand in [list]. */
    internal var read = read
    internal var hasBegun = hasBegun

    internal companion object {
        /** For a search whose place nothing else keeps. */
        val Saved = listSaver<SearchPlace, Any?>(
            save = { listOf(it.list.firstVisibleItemIndex, it.list.firstVisibleItemScrollOffset, it.read, it.hasBegun) },
            restore = { SearchPlace(LazyListState(it[0] as Int, it[1] as Int), it[2] as String?, it[3] as Boolean) },
        )
    }
}

/**
 * A search in the place of a whole page: a field instead of the header, below it what there is to say, then the hits. [found] may be
 * the answer to what stood in the field a moment ago; it stays until the next one is there, so nothing flickers while typing. The
 * caller keeps them in order: whoever searches anew drops the search before, and for an empty field [found] is null, or the old hits
 * would flash up with the next letter.
 * [row] draws a hit from its index, the number of shown hits and the hit itself.
 */
@Composable
fun <T> SearchPage(
    query: TextFieldState,
    found: Found<T>?,
    texts: SearchTexts,
    statusBar: Dp,
    onClose: () -> Unit,
    key: (T) -> Any,
    modifier: Modifier = Modifier,
    place: SearchPlace = rememberSaveable(saver = SearchPlace.Saved) { SearchPlace() },
    row: @Composable (Int, Int, T) -> Unit,
) {
    BackHandler(onBack = onClose)
    // the best hits stand first, so a new answer is read from its start; whoever comes back from a hit finds the place again
    LaunchedEffect(found?.query) { if (found != null && found.query != place.read) { place.list.scrollToItem(0); place.read = found.query } }
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).imePadding().padding(top = statusBar)) {
        SearchField(query, stringResource(texts.hint), place, onClose)
        val asked = query.text.toString()
        val answer = found.takeIf { asked.isNotBlank() }
        LazyColumn(Modifier.fillMaxSize().testTag("search-hits"), place.list, PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            item(key = "says") { SearchSays(asked, answer, texts) }
            if (answer != null) itemsIndexed(answer.first, { _, hit -> key(hit) }) { i, hit -> row(i, answer.first.size, hit) }
        }
    }
}

/** How many hits there are, that there are none, and what was not looked for: short words by themselves in texts, or those the store left out. */
@Composable
private fun SearchSays(asked: String, answer: Found<*>?, texts: SearchTexts) {
    val nothing = answer?.total == 0
    Column(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }.testTag("search-says")) {
        if (nothing) Text(stringResource(R.string.search_nothing, answer.query.trim()), Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyLarge)
        val without = answer?.leftOut.orEmpty().distinctBy { it.lowercase() }
        // where only titles are looked in, a short word is no exception
        if (without.isNotEmpty() || !texts.titlesOnly && SearchWords.areAllShort(asked)) Text(
            if (without.isEmpty()) stringResource(R.string.search_short) else stringResource(R.string.search_without, enumerated(without.map { stringResource(R.string.search_quoted, it) })),
            Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
        )
        if (answer != null && !nothing) Text(
            if (answer.total > answer.first.size) stringResource(texts.first, answer.first.size, answer.total) else pluralStringResource(texts.count, answer.total, answer.total),
            Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall,
        )
    }
}

@Composable
private fun enumerated(words: List<String>) = if (words.size < 2) words.first() else stringResource(R.string.search_and, words.dropLast(1).joinToString(), words.last())

@Composable
private fun SearchField(query: TextFieldState, hint: String, place: SearchPlace, onClose: () -> Unit) {
    val focus = remember { FocusRequester() }
    // only when the search begins: coming back from a hit, the keyboard would cover the others
    LaunchedEffect(place) { if (!place.hasBegun) { focus.requestFocus(); place.hasBegun = true } }
    val icons = IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)
    val style = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface)
    Row(
        Modifier.fillMaxWidth().padding(16.dp).background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(28.dp)).heightIn(min = 56.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClose, colors = icons) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.local_back)) }
        BasicTextField(
            query, Modifier.weight(1f).focusRequester(focus).semantics { if (query.text.isEmpty()) contentDescription = hint }.testTag("search-field"), textStyle = style, lineLimits = TextFieldLineLimits.SingleLine,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            decorator = { field -> Box(contentAlignment = Alignment.CenterStart) { if (query.text.isEmpty()) Text(hint, color = MaterialTheme.colorScheme.onSurfaceVariant, style = style, maxLines = 1); field() } },
        )
        if (query.text.isNotEmpty()) IconButton({ query.clearText() }, colors = icons) { Icon(Icons.Outlined.Close, stringResource(R.string.clear_search)) }
    }
}
