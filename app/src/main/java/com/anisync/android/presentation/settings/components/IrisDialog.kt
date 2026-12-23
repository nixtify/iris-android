package com.anisync.android.presentation.settings.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import com.anisync.android.R
import kotlinx.coroutines.launch

/** The app's pop-up: rounded Material 3 Expressive surface, title, fields, and a Cancel / Save row. */
@Composable
fun IrisDialog(
    title: String,
    confirmLabel: String,
    cancelLabel: String,
    confirmEnabled: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    /** The cancel button, when saying no is more than closing the dialog. */
    onCancel: () -> Unit = onDismiss,
    /** For a dialog that takes a key or password: it stays out of screenshots, recordings and the list of recent apps. */
    secure: Boolean = false,
    content: @Composable () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, securePolicy = if (secure) SecureFlagPolicy.SecureOn else SecureFlagPolicy.Inherit)) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth().imePadding().testTag("iris-dialog"),
        ) {
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(title, style = MaterialTheme.typography.headlineSmall)
                Column(
                    // gives way before the buttons do: on a small screen with large text they must stay in sight
                    Modifier.weight(1f, fill = false).heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) { content() }
                // one below the other when they do not fit beside each other, instead of a button one letter wide
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, itemVerticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onCancel) { Text(cancelLabel) }
                    Button(onClick = onConfirm, enabled = confirmEnabled) { Text(confirmLabel) }
                }
            }
        }
    }
}

/** A rounded text field in the app's shape. */
@Composable
fun IrisTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    secret: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    isError: Boolean = false,
    autofillType: androidx.compose.ui.autofill.ContentType? = null,
    /** A button that fills the field from the clipboard, for what nobody types, like a key. */
    paste: Boolean = false,
) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    OutlinedTextField(
        value = value, onValueChange = onValueChange, label = { Text(label) }, singleLine = true,
        shape = RoundedCornerShape(20.dp), isError = isError,
        trailingIcon = if (!paste) null else ({
            IconButton(onClick = { scope.launch { clipboard.getClipEntry()?.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.let { onValueChange(it.toString().trim()) } } }) {
                Icon(Icons.Outlined.ContentPaste, stringResource(R.string.setup_paste))
            }
        }),
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = if (secret) keyboardOptions.copy(keyboardType = androidx.compose.ui.text.input.KeyboardType.Password) else keyboardOptions,
        modifier = modifier.fillMaxWidth().semantics {
            (autofillType ?: if (secret) androidx.compose.ui.autofill.ContentType.Password else null)?.let { contentType = it }
        },
    )
}
