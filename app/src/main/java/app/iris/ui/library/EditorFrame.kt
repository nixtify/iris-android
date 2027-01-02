@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package app.iris.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.iris.local.EntryKind
import com.anisync.android.R
import com.anisync.android.presentation.components.orion.OrionCtaButton
import com.anisync.android.presentation.components.orion.orionTonal
import com.anisync.android.presentation.home.cards.entryIcon
import com.anisync.android.presentation.home.heroLook

/**
 * What the editors of a menu's entries share: a page of its own with back and delete on top, the kind's shape and the page's [title] below,
 * then the [fields]. Save stays reachable at the bottom, with [error] above it.
 *
 * @param onSave null when nothing can be saved; the button is not there then.
 * @param actions stand on top, before the one for deleting.
 * @param isSaving it is being stored, and that takes a while.
 * @param onFooter told how high the lower edge with the button is, in pixels.
 */
@Composable
internal fun EditorFrame(
    kind: EntryKind, title: String, topInset: Dp, onBack: () -> Unit, onDelete: (() -> Unit)?, onSave: (() -> Unit)?, error: String?,
    onFooter: (heightPx: Int) -> Unit, isSaving: Boolean = false, actions: @Composable RowScope.() -> Unit = {}, fields: @Composable ColumnScope.() -> Unit,
) {
    val (accent, shape) = heroLook(kind)
    val tone = orionTonal(accent)
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).navigationBarsPadding().imePadding().testTag("entry-editor")) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = topInset + 4.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                FilledTonalIconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.local_back)) }
                Spacer(Modifier.weight(1f))
                actions()
                if (onDelete != null) FilledTonalIconButton(onClick = onDelete, shapes = IconButtonDefaults.shapes()) { Icon(Icons.Outlined.DeleteOutline, stringResource(R.string.local_delete)) }
            }
            Row(Modifier.padding(start = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.size(52.dp).background(tone.first, shape.toShape()), contentAlignment = Alignment.Center) { Icon(entryIcon(kind), null, tint = tone.second) }
                Text(title, style = MaterialTheme.typography.headlineMediumEmphasized, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            fields()
        }
        Column(Modifier.onSizeChanged { onFooter(it.height) }.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (error != null) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("entry-error"))
            if (onSave != null) OrionCtaButton(stringResource(R.string.local_save), onClick = onSave, icon = Icons.Outlined.Check, loading = isSaving, modifier = Modifier.testTag("entry-save"))
        }
    }
}

/**
 * Where text is typed: a soft, fully rounded tonal block in large type, without the outline, underline and floating label
 * of the stock field. The hint sits inside until something is written.
 */
@Composable
internal fun SoftField(
    value: String, onChange: (String) -> Unit, hint: String, singleLine: Boolean, modifier: Modifier = Modifier,
    minLines: Int = 1, maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    textStyle: TextStyle = MaterialTheme.typography.titleLarge,
    keyboard: KeyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), suffix: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    TextField(
        value = value, onValueChange = onChange,
        placeholder = { Text(hint, style = textStyle, color = colors.onSurfaceVariant.copy(alpha = .6f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth(), textAlign = textStyle.textAlign) },
        suffix = suffix?.let { { Text(it, style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant, maxLines = 1) } },
        textStyle = textStyle, singleLine = singleLine, minLines = minLines, maxLines = maxLines, keyboardOptions = keyboard,
        shape = MaterialTheme.shapes.extraLarge,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = colors.surfaceContainerHighest, unfocusedContainerColor = colors.surfaceContainerHigh,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent,
        ),
        modifier = modifier.fillMaxWidth(),
    )
}

/** Names the fields below it. */
@Composable
internal fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmallEmphasized, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 12.dp))
}

/** One choice among a few (a list, a day, a time of day): a toggle button whose shape answers the touch, instead of a stock chip. */
@Composable
internal fun Choice(selected: Boolean, label: String, onClick: () -> Unit) {
    ToggleButton(
        checked = selected, onCheckedChange = { onClick() },
        shapes = ToggleButtonDefaults.shapesFor(40.dp), modifier = Modifier.heightIn(min = 40.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
    ) { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 180.dp)) }
}
