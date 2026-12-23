package com.anisync.android.presentation.settings.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Swipe a row to the left to delete it (the trash icon stays available as well). [of] names the entry of the row, unique in its
 * list: a swiped row ends with its entry. Without it the next entry would move into the row, which still counts as swiped, and be
 * deleted too. It is deleted once the finger is off and the row is out, so pulling it back keeps it.
 */
@Composable
fun SwipeToDelete(of: Any, onDelete: () -> Unit, content: @Composable () -> Unit) = key(of) {
    val state = rememberSwipeToDismissBoxState()
    SwipeToDismissBox(
        modifier = Modifier.clip(MaterialTheme.shapes.large),
        state = state,
        enableDismissFromStartToEnd = false,
        onDismiss = { onDelete() },
        backgroundContent = {
            Box(Modifier.fillMaxSize().background(if (state.dismissDirection == SwipeToDismissBoxValue.Settled) androidx.compose.ui.graphics.Color.Transparent else MaterialTheme.colorScheme.errorContainer).padding(end = 24.dp), contentAlignment = Alignment.CenterEnd) {
                Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.onErrorContainer)
            }
        },
        content = { content() },
    )
}
