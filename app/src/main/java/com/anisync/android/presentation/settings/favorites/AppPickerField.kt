package com.anisync.android.presentation.settings.favorites

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.dp
import java.text.Normalizer

/**
 * Search field for an installed app: type a few letters and up to five matches appear right below. No long list.
 * [apps] is label to package; [selected] is the chosen package or empty.
 */
@Composable
fun AppPickerField(
    apps: List<Pair<String, String>>,
    selected: String,
    label: String,
    onPick: (label: String, pkg: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val chosen = apps.firstOrNull { it.second == selected }?.first
    var query by rememberSaveable(selected) { mutableStateOf(chosen ?: "") }
    var focused by remember { mutableStateOf(false) }
    val needle = fold(query)
    val matches = if (!focused || query == chosen) emptyList()
    else apps.filter { needle.isEmpty() || fold(it.first).contains(needle) }.sortedBy { !fold(it.first).startsWith(needle) }.take(5)
    Column(modifier) {
        OutlinedTextField(
            value = query, onValueChange = { query = it }, singleLine = true, label = { Text(label) },
            leadingIcon = { Icon(Icons.Outlined.Search, null) },
            trailingIcon = { if (chosen != null && query == chosen) Icon(Icons.Filled.CheckCircle, null, tint = MaterialTheme.colorScheme.primary) },
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
        )
        if (matches.isNotEmpty()) {
            Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = Modifier.padding(top = 6.dp).fillMaxWidth()) {
                Column {
                    matches.forEach { (name, pkg) ->
                        Text(
                            name, style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.fillMaxWidth().clickable { onPick(name, pkg); query = name }.padding(horizontal = 18.dp, vertical = 14.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun fold(s: String): String =
    Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").trim()
