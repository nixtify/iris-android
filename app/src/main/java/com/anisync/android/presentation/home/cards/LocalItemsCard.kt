package com.anisync.android.presentation.home.cards

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.iris.assistant.ChatCard
import com.anisync.android.R

@Composable
fun LocalItemsCard(card: ChatCard.LocalItems, onManage: () -> Unit) {
    Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(card.title, style = MaterialTheme.typography.titleMedium)
            card.items.forEach { item ->
                Column {
                    Text(item.title, style = MaterialTheme.typography.bodyLarge)
                    if (item.detail.isNotBlank()) Text(item.detail, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            TextButton(onClick = onManage) { Text(stringResource(R.string.local_manage)) }
        }
    }
}
