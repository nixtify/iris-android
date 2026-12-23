@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package app.iris.ui.library

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.iris.local.EntryKind
import app.iris.ui.header.CollapsibleHeaderLayout
import app.iris.ui.header.CollapsibleHeaderState
import app.iris.ui.header.PageHeader
import app.iris.ui.header.PageTitle
import com.anisync.android.R
import com.anisync.android.presentation.home.cards.entryIcon
import com.anisync.android.presentation.home.heroLook
import com.anisync.android.presentation.home.kindLabel

/** Between the tabs and the first entry of a page that stands at its start. */
internal val LibraryGap = 12.dp
private val TabHeight = 48.dp

/** Whether the list shows its first line completely. Unlike `canScrollBackward` it is also right before the list was ever laid out. */
internal val LazyListState.atStart: Boolean get() = firstVisibleItemIndex == 0 && firstVisibleItemScrollOffset == 0

/**
 * What the pages of a menu share: the header in the colour of the page, which gives way to the list, and the tabs below it, which
 * always stay. Only the [page] under them changes.
 *
 * @param open how many entries of a kind are still open.
 * @param page gets the space header and tabs cover at the top.
 */
@Composable
internal fun LibraryFrame(
    kinds: List<EntryKind>,
    kind: EntryKind,
    open: (EntryKind) -> Int,
    header: CollapsibleHeaderState,
    statusBar: Dp,
    onBack: () -> Unit,
    onKind: (EntryKind) -> Unit,
    page: @Composable (EntryKind, Dp) -> Unit,
) {
    val fade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    CollapsibleHeaderLayout(
        header,
        header = { collapsed ->
            val (accent, shape) = heroLook(kind)
            val count = open(kind)
            PageHeader(PageTitle(stringResource(kindLabel(kind)), pluralStringResource(R.plurals.library_entry_count, count, count), entryIcon(kind), accent, shape), collapsed, statusBar, onBack, Modifier.testTag("library-header"))
        },
        belowHeader = { KindTabs(kinds, kind, onKind) },
        belowHeight = TabHeight,
    ) { top ->
        AnimatedContent(targetState = kind, transitionSpec = { fadeIn(fade) togetherWith fadeOut(fade) }, label = "library-tab") { page(it, top) }
    }
}

/** The tabs as one connected group of toggle buttons: equal widths, one line each, nothing that changes size. */
@Composable
private fun KindTabs(kinds: List<EntryKind>, selected: EntryKind, onSelect: (EntryKind) -> Unit) {
    val ground = MaterialTheme.colorScheme.background
    // Large type on a narrow phone: the label needs the room the icon would take.
    val roomy = LocalConfiguration.current.screenWidthDp >= 360 * LocalDensity.current.fontScale
    Row(
        Modifier.fillMaxWidth().drawBehind {
            drawRect(ground)
            // Entries fade out before they go under the tabs. At the start of a page this lies in the gap.
            val fade = LibraryGap.toPx()
            drawRect(Brush.verticalGradient(listOf(ground, ground.copy(alpha = 0f)), size.height, size.height + fade), Offset(0f, size.height), Size(size.width, fade))
        }.padding(horizontal = 16.dp).testTag("library-tabs"),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        kinds.forEachIndexed { index, kind ->
            ToggleButton(
                checked = kind == selected,
                onCheckedChange = { onSelect(kind) },
                modifier = Modifier.weight(1f).height(TabHeight).semantics { role = Role.Tab }.testTag("library-tab-${kind.name}"),
                shapes = if (index == 0) ButtonGroupDefaults.connectedLeadingButtonShapes() else ButtonGroupDefaults.connectedTrailingButtonShapes(),
                contentPadding = PaddingValues(horizontal = 12.dp),
            ) {
                if (roomy) { Icon(entryIcon(kind), null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
                Text(
                    stringResource(kindLabel(kind)), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = MaterialTheme.typography.titleSmall.fontSize),
                )
            }
        }
    }
}
