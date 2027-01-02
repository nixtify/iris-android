package app.iris.ui.list

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.drop

/** A field for a name in one line. [trouble] is why the last one was refused; [onTyped] gets each new one, with which that may no longer hold. */
@Composable
internal fun NameField(
    field: TextFieldState, label: String, trouble: String?, onTyped: (String) -> Unit, modifier: Modifier = Modifier,
    lines: TextFieldLineLimits = TextFieldLineLimits.SingleLine, end: (@Composable () -> Unit)? = null, onEnter: () -> Unit,
) {
    LaunchedEffect(field) { snapshotFlow { field.text.toString() }.drop(1).collect { onTyped(it) } }
    OutlinedTextField(
        field, modifier.fillMaxWidth().testTag("name-field"), label = { Text(label) }, isError = trouble != null, trailingIcon = end,
        supportingText = trouble?.let { { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) } },
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), onKeyboardAction = { onEnter() }, lineLimits = lines,
    )
}

/** The button at the end of a window that stores what was entered. */
@Composable
internal fun FinishButton(label: String, enabled: Boolean, onClick: () -> Unit) =
    Button(onClick, Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 52.dp).testTag("finish"), enabled = enabled) { Text(label) }
