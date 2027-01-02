package app.iris.ui.integrations

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import app.iris.integrations.Kept
import app.iris.integrations.Listed
import app.iris.integrations.ServerAddress
import app.iris.integrations.TokenState
import com.anisync.android.R
import com.anisync.android.presentation.settings.components.IrisDialog
import com.anisync.android.presentation.settings.components.IrisTextField
import okhttp3.HttpUrl.Companion.toHttpUrl

/** Name, address and token of a server; [listed] is null for a new one. It closes once the server is kept, and says what is wrong until then. */
@Composable
internal fun ServerDialog(listed: Listed?, kept: Kept?, viewModel: IntegrationsViewModel, onDone: (id: String) -> Unit, onDismiss: () -> Unit) {
    val old = listed?.integration
    var name by rememberSaveable { mutableStateOf(old?.name.orEmpty()) }
    var address by rememberSaveable { mutableStateOf(old?.url.orEmpty()) }
    fun touched() = viewModel.onAction(IntegrationsAction.FormTouched)
    fun close() { viewModel.token = ""; touched(); onDismiss() }
    LaunchedEffect(kept) { if (kept is Kept.Done) { viewModel.token = ""; touched(); onDone(kept.id) } }
    val read = ServerAddress.read(address) as? ServerAddress.Fine
    IrisDialog(
        stringResource(if (old == null) R.string.integrations_add else R.string.integrations_edit),
        confirmLabel = stringResource(if (old == null) R.string.integrations_connect else R.string.integrations_save), cancelLabel = stringResource(android.R.string.cancel),
        confirmEnabled = name.isNotBlank() && address.isNotBlank(),
        onConfirm = { viewModel.onAction(if (old == null) IntegrationsAction.Add(name, address) else IntegrationsAction.Edit(old.id, name, address)) },
        onDismiss = ::close, secure = true,
    ) {
        IrisTextField(name, { name = it.take(MOST_NAME); touched() }, stringResource(R.string.integrations_name))
        IrisTextField(address, { address = it; touched() }, stringResource(R.string.integrations_address), isError = kept is Kept.BadAddress || kept == Kept.Twice, paste = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false))
        IrisTextField(viewModel.token, { viewModel.token = it; touched() }, stringResource(R.string.integrations_token), secret = true, paste = true, isError = kept == Kept.BadToken)
        val fault = keptFault(kept)
        Text(
            when {
                fault != null -> stringResource(fault)
                // an old token is not sent to a new server, so the field says what leaving it empty means
                listed?.token == TokenState.KEPT && read != null && ServerAddress.sameServer(old!!.url, read.url) -> stringResource(R.string.integrations_token_stays)
                listed?.token == TokenState.KEPT && read != null -> stringResource(R.string.integrations_token_goes) + read.url.toHttpUrl().let { if (ServerAddress.isLocal(it)) "" else " " + stringResource(R.string.integrations_goes_to, it.host) }
                read != null && !ServerAddress.isLocal(read.url.toHttpUrl()) -> stringResource(R.string.integrations_goes_to, read.url.toHttpUrl().host)
                else -> stringResource(R.string.integrations_token_desc)
            },
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodySmall, color = if (fault != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Longer names would only be cut in every list. */
private const val MOST_NAME = 40
