package com.anisync.android.presentation.home.cards

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.unit.dp
import app.iris.assistant.ChatCard
import com.anisync.android.R

@Composable
fun TasksCard(card: ChatCard.Tasks, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Surface(modifier = modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(card.title, style = MaterialTheme.typography.titleMedium)
            card.items.forEach { task ->
                Column(Modifier.fillMaxWidth().clickable {
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("content://org.tasks/tasks/${task.id}"))
                            .setPackage("org.tasks").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (_: Exception) { Toast.makeText(context, R.string.tasks_org_open_failed, Toast.LENGTH_SHORT).show() }
                }.padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(task.title, style = MaterialTheme.typography.bodyLarge)
                    listOfNotNull(task.list, task.due).filter { it.isNotBlank() }.takeIf { it.isNotEmpty() }?.let {
                        Text(it.joinToString(" · "), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (card.more > 0) Text(pluralStringResource(R.plurals.tasks_org_more, card.more, card.more), style = MaterialTheme.typography.labelMedium)
        }
    }
}
