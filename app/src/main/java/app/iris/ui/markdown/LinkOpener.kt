package app.iris.ui.markdown

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.iris.markdown.LinkCheck
import com.anisync.android.R
import com.anisync.android.presentation.components.AppAlertDialog

/** Opens links after a tap: at once, after a question that names the whole address, or not at all ([LinkCheck]). */
@Composable
internal fun rememberLinkOpener(): (words: String, target: String) -> Unit {
    val phone = LocalUriHandler.current
    // the address in question, and why it is shown
    var asked by rememberSaveable { mutableStateOf<String?>(null) }
    var why by rememberSaveable { mutableStateOf(LinkAsk.Differs) }
    fun open(address: String) {
        asked = null
        try { phone.openUri(address) } catch (_: IllegalArgumentException) { asked = address; why = LinkAsk.NoApp }
    }
    asked?.let { address ->
        AppAlertDialog(
            onDismissRequest = { asked = null },
            title = { Text(stringResource(when (why) { LinkAsk.Differs -> R.string.notes_link_ask; LinkAsk.Refused -> R.string.notes_link_refused; LinkAsk.NoApp -> R.string.notes_link_no_app })) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
                    if (why == LinkAsk.Differs) Text(stringResource(R.string.notes_link_differs))
                    Text(LinkCheck.visible(address), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                }
            },
            confirmButton = {
                if (why == LinkAsk.Differs) TextButton({ open(address) }) { Text(stringResource(R.string.notes_link_open)) }
                else TextButton({ asked = null }) { Text(stringResource(R.string.notes_link_close)) }
            },
            dismissButton = if (why == LinkAsk.Differs) { { TextButton({ asked = null }) { Text(stringResource(R.string.cancel)) } } } else null,
        )
    }
    return { words, target ->
        when (val check = LinkCheck.of(words, target)) {
            is LinkCheck.Open -> open(check.address)
            is LinkCheck.Ask -> { why = LinkAsk.Differs; asked = check.address }
            LinkCheck.Refuse -> { why = LinkAsk.Refused; asked = target }
        }
    }
}

private enum class LinkAsk { Differs, Refused, NoApp }
