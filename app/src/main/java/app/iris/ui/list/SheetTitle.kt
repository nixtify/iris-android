package app.iris.ui.list

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** What a window at the bottom is about. The window itself has 16 dp at its sides. */
@Composable
internal fun SheetTitle(text: String) =
    Text(text, Modifier.padding(start = 8.dp, top = 8.dp, bottom = 12.dp).semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
