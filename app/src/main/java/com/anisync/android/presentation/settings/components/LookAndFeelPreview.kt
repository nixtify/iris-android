package com.anisync.android.presentation.settings.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * A slice of the assistant drawn with real Material components, in whatever theme the app is in.
 * Theme choices apply app-wide as they are made, so this is always the result, not a guess at it.
 * (AniSync draws its Library here; the card and surface-step logic are unchanged.)
 */
@Composable
fun LookAndFeelPreview(modifier: Modifier = Modifier) {
    var selected by remember { mutableIntStateOf(0) }
    val filters = listOf("Today", "Calendar", "Timetable")

    val scheme = MaterialTheme.colorScheme
    val cardScheme = remember(scheme) {
        scheme.copy(
            background = scheme.surfaceContainer,
            surfaceContainerLow = scheme.surfaceContainerHigh,
            surfaceContainer = scheme.surfaceContainerHighest,
            surfaceContainerHigh = scheme.surfaceContainerHighest
        )
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = scheme.surfaceContainer
    ) {
        MaterialTheme(colorScheme = cardScheme, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    filters.forEachIndexed { index, label ->
                        FilterChip(
                            selected = selected == index,
                            onClick = { selected = index },
                            label = { Text(label) }
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "What is on my calendar tomorrow?",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(16.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Two appointments. The first starts at nine.",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(16.dp)
                    )
                }
                FloatingActionButton(onClick = {}) {
                    Icon(Icons.Outlined.Mic, contentDescription = null)
                }
            }
        }
    }
}
