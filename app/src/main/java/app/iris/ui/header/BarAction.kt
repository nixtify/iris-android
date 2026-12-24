package app.iris.ui.header

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.vector.ImageVector

/** A symbol in a bar, with the word TalkBack says for it. */
class BarAction(val icon: ImageVector, @param:StringRes val label: Int, val enabled: Boolean = true, val run: () -> Unit)
