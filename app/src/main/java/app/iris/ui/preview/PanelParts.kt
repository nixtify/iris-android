@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package app.iris.ui.preview

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ContactSupport
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.HourglassDisabled
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anisync.android.R

internal val PanelContentPadding = 12.dp
private val ButtonHeight = 56.dp

/** What the panel says about its state. [pane]: for a screen reader. [below]: under the title. [strip]: under the title of the strip. */
internal class PanelWords(val pane: String, val below: String, val strip: String, val waits: String) {
    companion object {
        @Composable
        fun of(asked: PanelQuestion, preview: ActionPreview): PanelWords {
            val context = LocalContext.current
            val since = asked.question.openedAt?.let { waitsSince(context, it, LocalConfiguration.current.locales[0]) }.orEmpty()
            val waits = stringResource(R.string.preview_waiting_since, since)
            return PanelWords(
                pane = when (asked.phase) {
                    PanelPhase.ASKED -> stringResource(R.string.preview_asks_what, preview.title)
                    PanelPhase.WAITING -> stringResource(R.string.preview_waits_what, preview.title, since)
                    PanelPhase.CONFIRMED -> stringResource(R.string.preview_confirmed_what, preview.title)
                    PanelPhase.EXPIRED -> stringResource(R.string.preview_expired_what, preview.title)
                },
                below = preview.pending,
                strip = if (asked.conflicts != null) stringResource(R.string.draft_blocked_short) else when (asked.phase) {
                    PanelPhase.ASKED -> asked.sentence?.let { stringResource(R.string.preview_say_short, it) } ?: preview.brief.ifEmpty { preview.pending }
                    PanelPhase.WAITING -> listOf(waits, preview.brief).filter { it.isNotEmpty() }.joinToString(" · ")
                    PanelPhase.CONFIRMED -> stringResource(R.string.preview_confirmed)
                    PanelPhase.EXPIRED -> stringResource(R.string.preview_expired_short)
                },
                waits = waits,
            )
        }
    }
}

/** Handle and title. */
@Composable
internal fun PanelHead(asked: PanelQuestion, preview: ActionPreview, words: PanelWords, compact: Boolean) {
    val colors = MaterialTheme.colorScheme
    val fade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    Column {
        Box(Modifier.fillMaxWidth().height(24.dp), contentAlignment = Alignment.Center) { Box(Modifier.size(32.dp, 4.dp).background(colors.onSurfaceVariant.copy(.4f), CircleShape)) }
        Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            if (compact && asked.phase == PanelPhase.ASKED) AskedSymbol() else Icon(preview.icon, null, tint = colors.primary)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(preview.title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 2, overflow = TextOverflow.Ellipsis)
                // compact it says only what nothing else shows: that it waits
                if (asked.phase == PanelPhase.WAITING) Below(words.waits) else if (!compact) Below(words.below)
            }
            AnimatedVisibility(!compact && asked.phase == PanelPhase.ASKED, enter = fadeIn(fade), exit = fadeOut(fade)) { AskedBadge() }
        }
    }
}

@Composable private fun Below(text: String) = Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** The values themselves, in full. They scroll on their own when there is not enough room. */
@Composable
internal fun PanelContent(preview: ActionPreview, compact: Boolean) {
    preview.draft?.let { return DraftContent(it, compact) }
    if (preview.lines.isEmpty()) return
    val colors = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp).clip(RoundedCornerShape(20.dp)).background(colors.surfaceContainerHigh)) {
        Column(Modifier.testTag("preview-content").verticalScroll(rememberScrollState()).padding(16.dp, PanelContentPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            preview.lines.forEach { line ->
                when (line) {
                    is ActionPreview.Subject -> Text(line.text, style = MaterialTheme.typography.bodyLarge)
                    is ActionPreview.Field -> Field(line, compact)
                    is ActionPreview.Note -> Text(line.text, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun Field(field: ActionPreview.Field, compact: Boolean) {
    @Composable fun name(modifier: Modifier) = Text(field.name, modifier, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    @Composable fun value(modifier: Modifier) = Text(field.value, modifier, style = MaterialTheme.typography.bodyLarge)
    if (compact) Column(Modifier.semantics(mergeDescendants = true) {}) { name(Modifier); value(Modifier) }
    else Row(Modifier.semantics(mergeDescendants = true) {}) {
        name(Modifier.widthIn(min = 72.dp, max = 128.dp).alignByBaseline())
        Spacer(Modifier.width(12.dp))
        value(Modifier.weight(1f).alignByBaseline())
    }
}

/** What there is to say about the yes, and the buttons. Their height stays the same when they give way to the confirmation. */
@Composable
internal fun PanelFoot(asked: PanelQuestion, compact: Boolean, settled: Boolean, onConfirm: () -> Unit, onCancel: () -> Unit, takesFocus: Boolean, onPropose: () -> Unit = {}) {
    Column {
        asked.sentence?.let { sentence ->
            Hint(Icons.Outlined.RecordVoiceOver, stringResource(if (compact) R.string.preview_say_short else R.string.preview_say, sentence))
        }
        if (asked.phase == PanelPhase.EXPIRED) Hint(Icons.Outlined.HourglassDisabled, stringResource(if (compact) R.string.preview_expired_short else R.string.preview_expired))
        Row(Modifier.fillMaxWidth().heightIn(min = ButtonHeight + 24.dp).padding(horizontal = 16.dp, vertical = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            if (asked.phase == PanelPhase.CONFIRMED) {
                Spacer(Modifier.width(4.dp))
                Working()
                Text(stringResource(R.string.preview_confirmed), Modifier.weight(1f).noticed(speaks = false, takesFocus), style = MaterialTheme.typography.bodyMedium)
            } else if (asked.conflicts != null) BlockedButtons(compact, settled, onPropose, onCancel)
            else Buttons(asked, compact, settled, onConfirm, onCancel)
        }
    }
}

@Composable
private fun RowScope.Buttons(asked: PanelQuestion, compact: Boolean, settled: Boolean, onConfirm: () -> Unit, onCancel: () -> Unit) {
    val expired = asked.phase == PanelPhase.EXPIRED
    val cancel = stringResource(if (expired) R.string.preview_close else R.string.preview_cancel)
    // half as wide the words would be cut
    if (compact) OutlinedIconButton(onCancel, Modifier.size(ButtonHeight)) { Icon(Icons.Outlined.Close, cancel) }
    else OutlinedButton(onCancel, Modifier.weight(1f).heightIn(min = ButtonHeight)) { Icon(Icons.Outlined.Close, null); Spacer(Modifier.width(8.dp)); Text(cancel, maxLines = 1) }
    Button(onConfirm, Modifier.weight(1f).heightIn(min = ButtonHeight).untouchable(!settled), enabled = !expired) {
        if (!compact) { Icon(Icons.Outlined.Check, null); Spacer(Modifier.width(8.dp)) }
        Text(stringResource(R.string.preview_confirm), maxLines = 1)
    }
}

/** After a yes that did not go through: a new proposal, or none. */
@Composable
private fun RowScope.BlockedButtons(compact: Boolean, settled: Boolean, onPropose: () -> Unit, onCancel: () -> Unit) {
    OutlinedButton(onCancel, Modifier.weight(if (compact) .8f else 1f).heightIn(min = ButtonHeight)) { Text(stringResource(R.string.draft_discard)) }
    Button(onPropose, Modifier.weight(1f).heightIn(min = ButtonHeight).untouchable(!settled)) { Text(stringResource(R.string.draft_propose_again)) }
}

@Composable
private fun Hint(icon: ImageVector, text: String) {
    Row(Modifier.fillMaxWidth().heightIn(min = 32.dp).padding(start = 20.dp, end = 20.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Text(text, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium)
    }
}

/** The panel in one row, while the keyboard needs the room or because the user made it small. */
@Composable
internal fun PanelStrip(asked: PanelQuestion, preview: ActionPreview, words: PanelWords, compact: Boolean, settled: Boolean, onConfirm: () -> Unit, onCancel: () -> Unit, speaks: Boolean, takesFocus: Boolean, onPropose: () -> Unit = {}) {
    val expired = asked.phase == PanelPhase.EXPIRED
    val confirmed = asked.phase == PanelPhase.CONFIRMED
    Column {
        Row(Modifier.fillMaxWidth().heightIn(min = PanelMeasures.Strip).padding(start = if (compact) 12.dp else 20.dp, end = if (confirmed) 20.dp else 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (asked.phase == PanelPhase.ASKED) AskedSymbol() else Icon(preview.icon, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(if (compact) 8.dp else 12.dp))
            Column(Modifier.weight(1f)) {
                // who gets a message is at the end of the title, and large text would cut it off
                Text(preview.title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmallEmphasized, maxLines = if (compact) 2 else 1, overflow = TextOverflow.Ellipsis)
                val wraps = compact && asked.phase != PanelPhase.ASKED || confirmed || asked.sentence != null
                val below = if (compact && asked.phase == PanelPhase.WAITING) words.waits else words.strip
                // signs and numbers: a screen reader gets them in words
                val counted = preview.draft?.takeIf { it.symbols.isNotEmpty() && it.symbols in below }
                Text(
                    counted?.marked(below) ?: AnnotatedString(below),
                    (if (counted == null) Modifier else Modifier.semantics { contentDescription = below.replace(counted.symbols, counted.inWords) }).noticed(speaks = speaks && (confirmed || expired || asked.sentence != null), takesFocus = confirmed && takesFocus),
                    // only the values may be cut here: the sentence that counts must be there to its last word
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = if (wraps) 3 else 1, overflow = TextOverflow.Ellipsis,
                )
            }
            if (confirmed) Working()
            else {
                IconButton(onCancel) { Icon(Icons.Outlined.Close, stringResource(if (expired) R.string.preview_close else if (asked.conflicts != null) R.string.draft_discard else R.string.preview_cancel)) }
                if (asked.conflicts != null) FilledIconButton(onPropose, Modifier.untouchable(!settled)) { Icon(Icons.Outlined.Refresh, stringResource(R.string.draft_propose_again)) }
                else FilledIconButton(onConfirm, Modifier.untouchable(!settled), enabled = !expired) { Icon(Icons.Outlined.Check, stringResource(R.string.preview_confirm)) }
            }
        }
        // never cut, because whoever ticks here has to know it as well; it scrolls where even the strip has too little room
        if (preview.notes.isNotEmpty() && !confirmed && !expired)
            Text(preview.notes, Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 12.dp), style = MaterialTheme.typography.labelMedium)
    }
}

/** Takes no touch while [now]. A screen reader and a keyboard are not kept waiting: they name what they press. */
private fun Modifier.untouchable(now: Boolean): Modifier = pointerInput(now) {
    if (now) awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() } }
}

@Composable private fun Working() = CircularProgressIndicator(Modifier.padding(end = 4.dp).size(20.dp), strokeWidth = 2.dp)

/** The button that had the focus is gone, so it goes to what stands there instead; while the user types, the words are only read out. */
@Composable
private fun Modifier.noticed(speaks: Boolean, takesFocus: Boolean): Modifier {
    val focus = remember { FocusRequester() }
    LaunchedEffect(takesFocus) { if (takesFocus) runCatching { focus.requestFocus() } }
    return this then (if (speaks) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier) then (if (takesFocus) Modifier.focusRequester(focus).focusable() else Modifier)
}

/** Iris asked this last: only this one can be meant by a plain "ja". */
@Composable
private fun AskedSymbol() {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.size(32.dp).background(colors.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
        Icon(Icons.AutoMirrored.Outlined.ContactSupport, stringResource(R.string.preview_asks), Modifier.size(20.dp), tint = colors.onPrimaryContainer)
    }
}

@Composable
private fun AskedBadge() {
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.padding(start = 8.dp), shape = RoundedCornerShape(8.dp), color = colors.primaryContainer, contentColor = colors.onPrimaryContainer) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.AutoMirrored.Outlined.ContactSupport, null, Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(stringResource(R.string.preview_asks), style = MaterialTheme.typography.labelMedium)
        }
    }
}
