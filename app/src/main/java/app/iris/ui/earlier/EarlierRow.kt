package app.iris.ui.earlier

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.iris.history.EarlierChat
import app.iris.history.EarlierChat.State
import app.iris.ui.motion.IrisMotion
import com.anisync.android.R

/**
 * The upper end of the chat: the quiet way to earlier messages, which shows how far the [pull] is, or that they are being read, could
 * not be read, or are all there (docs/DESIGN.md, section 10). A tap does what the pull does.
 */
@Composable
internal fun EarlierRow(state: State, pull: PullToEarlier?, onAsk: () -> Unit, modifier: Modifier = Modifier) {
    val asks = state == State.WAITING || state == State.FAILED
    val pulling = pull?.pulling == true
    val words = stringResource(when {
        pulling && pull.armed -> R.string.earlier_let_go
        pulling -> R.string.earlier_pulling
        state == State.WAITING -> R.string.earlier_pull
        state == State.FAILED -> R.string.earlier_failed
        state == State.ALL -> R.string.earlier_all
        else -> R.string.earlier_loading
    })
    // The words for the eye name the gesture. A screen reader has a button.
    val name = if (state == State.WAITING) stringResource(R.string.earlier_name) else words
    val show = stringResource(if (state == State.FAILED) R.string.earlier_again else R.string.earlier_show)
    Box(modifier.fillMaxWidth().padding(bottom = 8.dp), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.clip(RoundedCornerShape(24.dp))
                .then(if (asks) Modifier.clickable(onClickLabel = show, role = Role.Button, onClick = onAsk) else Modifier)
                .testTag("earlier").semantics(mergeDescendants = true) { contentDescription = name; if (state != State.WAITING) liveRegion = LiveRegionMode.Polite }
                .heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 8.dp),
            Arrangement.spacedBy(4.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
        ) {
            if (state != State.ALL) Circle(state, pull)
            Text(words, Modifier.clearAndSetSemantics {}, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
            if (state == State.FAILED && !pulling) Text(show, Modifier.clearAndSetSemantics {}, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** Fills while the user pulls; full, it is the colour that says "let go". */
@Composable
private fun Circle(state: State, pull: PullToEarlier?) {
    val colors = MaterialTheme.colorScheme
    val armed = pull?.armed == true
    val fade = MaterialTheme.motionScheme.fastEffectsSpec<Color>()
    val ground by animateColorAsState(if (armed) colors.primary else colors.primary.copy(alpha = 0f), fade, label = "ground")
    val sign by animateColorAsState(if (armed) colors.onPrimary else colors.onSurfaceVariant, fade, label = "sign")
    val waits = state == State.WAITING || state == State.FAILED
    Box(Modifier.size(32.dp).background(ground, CircleShape), contentAlignment = Alignment.Center) {
        val ring = Modifier.fillMaxSize()
        if (waits) CircularProgressIndicator({ pull?.share ?: 0f }, ring, colors.primary, strokeWidth = 3.dp, trackColor = colors.outlineVariant, gapSize = 0.dp)
        // it says that something is being done, so without movement it stands still as an open ring
        else if (IrisMotion.level.moves) CircularProgressIndicator(ring, colors.primary, strokeWidth = 3.dp, trackColor = colors.outlineVariant)
        else CircularProgressIndicator({ .7f }, ring, colors.primary, strokeWidth = 3.dp, trackColor = colors.outlineVariant, gapSize = 0.dp)
        Icon(if (state == State.FAILED) Icons.Outlined.ErrorOutline else Icons.Outlined.History, null, Modifier.size(16.dp), tint = sign)
    }
}

/** The same as the pull for whoever cannot pull: an action of the list itself, wherever in it the reader is. */
@Composable
internal fun Modifier.offersEarlier(earlier: EarlierChat?): Modifier {
    if (earlier == null || !earlier.canAsk) return this
    val show = stringResource(R.string.earlier_show)
    return semantics { customActions = listOf(CustomAccessibilityAction(show) { earlier.load() != null }) }
}

/** The rest of a long talk comes while the user reads towards it. [now]: how many lines there are below the earlier ones. */
@Composable
internal fun ReadsOn(earlier: EarlierChat, list: LazyListState, now: Int) {
    LaunchedEffect(earlier, list, now) {
        snapshotFlow {
            val info = list.layoutInfo
            val laidOut = info.totalItemsCount > earlier.lines.size + now
            // the number of lines is part of it: two pages may come between two looks
            earlier.lines.size to (laidOut && earlier.state == State.GOES_ON && (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - AHEAD)
        }.collect { (_, near) -> if (near) earlier.load() }
    }
}

/** So many lines before the end of what is there the next page is read. */
private const val AHEAD = 12
