package com.anisync.android.presentation.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.iris.ui.motion.IrisMotion
import com.anisync.android.R

/**
 * Iris is working: a small ring and, when the app knows it, the [step] in a word ("Homework"). No bubble, because nobody says it
 * (docs/DESIGN.md, section 4). It stands where the answer will be, or below what is already written of it.
 */
@Composable
fun WorkLine(step: String?, modifier: Modifier = Modifier) {
    val spoken = if (step == null) stringResource(R.string.step_working) else stringResource(R.string.step_working_on, step)
    Row(
        modifier.heightIn(min = 32.dp).padding(horizontal = 12.dp).clearAndSetSemantics { contentDescription = spoken },
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        // grows with the type beside it
        val ring = Modifier.size(with(LocalDensity.current) { 14.sp.toDp() })
        val color = MaterialTheme.colorScheme.primary
        val track = color.copy(alpha = 0.24f)
        // With Android's animations removed the ring stands still, as an open ring and not as whatever the animation ends with.
        // It turns at the calm level too: it is no decoration but says that something is being done.
        if (IrisMotion.level.moves) CircularProgressIndicator(ring, color, strokeWidth = 2.dp, trackColor = track)
        else CircularProgressIndicator({ 0.7f }, ring, color, strokeWidth = 2.dp, trackColor = track)
        if (step != null) Text(step, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
    }
}
