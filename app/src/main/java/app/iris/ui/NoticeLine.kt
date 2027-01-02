package app.iris.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.unit.dp
import com.anisync.android.R
import com.anisync.android.presentation.home.Line

/**
 * A notice as docs/DESIGN.md has it: one line on its own surface, not a bubble, because nobody said it. It says why the phone answers, or
 * which topic Iris has taken up, and takes that back.
 */
@Composable
internal fun NoticeLine(line: Line) {
    line.rebuilt?.let { return app.iris.draft.RebuiltLine(it) }
    val taken = line.taken
    val back = line.takeBack
    Surface(
        Modifier.widthIn(max = ChatMeasures.MaxWidth).testTag("notice"), color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant, shape = RoundedCornerShape(16.dp),
    ) {
        val words = if (taken == null) line.text else stringResource(R.string.topic_goes_on, taken.title ?: stringResource(R.string.topic_untitled))
        // large type on a narrow phone leaves no room for a button beside the words
        val beside = LocalConfiguration.current.screenWidthDp >= 360 * LocalDensity.current.fontScale
        Column(Modifier.padding(end = if (back == null) 0.dp else 4.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Icon(if (taken == null) Icons.Outlined.CloudOff else Icons.Outlined.Forum, null, Modifier.size(20.dp))
                Text(words, Modifier.weight(1f).padding(top = 8.dp, bottom = 8.dp, end = if (back == null || !beside) 16.dp else 0.dp), style = MaterialTheme.typography.bodyMedium.copy(hyphens = Hyphens.Auto))
                if (back != null && beside) Back(back)
            }
            if (back != null && !beside) Back(back, Modifier.align(Alignment.End))
        }
    }
}

@Composable
private fun Back(onClick: () -> Unit, modifier: Modifier = Modifier) = TextButton(onClick, modifier) { Text(stringResource(R.string.local_undo)) }
