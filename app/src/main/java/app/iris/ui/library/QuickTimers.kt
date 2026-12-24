package app.iris.ui.library

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.iris.local.EntryKind
import com.anisync.android.R
import com.anisync.android.presentation.components.orion.orionBleed
import com.anisync.android.presentation.components.orion.orionTonal
import com.anisync.android.presentation.home.heroLook

/** The lengths the quick timer offers, in minutes. Anything else is set with the add button. */
internal val QuickMinutes = listOf(1, 3, 5, 10, 15, 30, 60)
private val Edge = 16.dp

/** A timer in one touch: each chip starts one of its length. The row runs to the edges of the screen and scrolls sideways. */
@Composable
internal fun QuickTimers(modifier: Modifier = Modifier, onStart: (Int) -> Unit) {
    // The page's own accent, so the chips belong to the header above them.
    val (ground, ink) = orionTonal(heroLook(EntryKind.TIMER).first)
    Row(
        modifier.orionBleed(Edge).fillMaxWidth().testTag("quick-timers").horizontalScroll(rememberScrollState()).padding(horizontal = Edge),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        QuickMinutes.forEach { minutes ->
            val spoken = pluralStringResource(R.plurals.timer_start_duration, minutes, minutes)
            SuggestionChip(
                onClick = { onStart(minutes) },
                label = { Text(stringResource(R.string.local_timer_minutes, minutes), Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.labelLarge, maxLines = 1) },
                modifier = Modifier.heightIn(min = 40.dp).semantics { contentDescription = spoken }.testTag("quick-timer-$minutes"),
                colors = SuggestionChipDefaults.suggestionChipColors(containerColor = ground, labelColor = ink), border = null,
            )
        }
    }
}
