package org.stypox.dicio.iris.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import org.stypox.dicio.iris.actions.SearchPrefs
import org.stypox.dicio.iris.actions.SearchProvider

@Composable
fun IrisSearchSettings() {
    val context=LocalContext.current
    var selected by remember { mutableStateOf(SearchPrefs.get(context)) }
    Column(Modifier.padding(16.dp)) {
        Text(label("Suchmaschine", "Search engine"),style=MaterialTheme.typography.titleMedium)
        Text(label("Suchanfragen werden im Browser an diesen Anbieter übergeben.", "Search queries are handed to this provider in your browser."))
        SearchProvider.entries.forEach { provider -> Row(Modifier.fillMaxWidth().clickable { SearchPrefs.set(context,provider);selected=provider },verticalAlignment=Alignment.CenterVertically) {
            RadioButton(selected==provider,onClick={SearchPrefs.set(context,provider);selected=provider});Text(provider.label)
        } }
    }
}
