package app.iris.tasks

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.anisync.android.R
import com.anisync.android.presentation.components.orion.OrionAccent
import com.anisync.android.presentation.components.orion.orionTonal

/** The colours of a list. [key] is what the core stores. The colour is for shapes and signs, never for text: some are too light for that. */
enum class TaskColor(val key: String, val accent: Color, @StringRes val label: Int) {
    NONE("", Color(0xFF808080), R.string.tasks_color_none),
    RED("red", OrionAccent.Red, R.string.tasks_color_red),
    ORANGE("orange", OrionAccent.Orange, R.string.tasks_color_orange),
    YELLOW("yellow", OrionAccent.Yellow, R.string.tasks_color_yellow),
    GREEN("green", OrionAccent.Green, R.string.tasks_color_green),
    TEAL("teal", OrionAccent.Teal, R.string.tasks_color_teal),
    SKY("sky", OrionAccent.Sky, R.string.tasks_color_sky),
    BLUE("blue", OrionAccent.Blue, R.string.tasks_color_blue),
    PURPLE("purple", OrionAccent.Purple, R.string.tasks_color_purple),
    PINK("pink", OrionAccent.Pink, R.string.tasks_color_pink);

    companion object {
        /** A key this version does not know, from a newer one, is shown as no colour. */
        fun of(key: String): TaskColor = entries.find { it.key == key } ?: NONE
    }
}

/** The colour of a list to choose from. The name of the chosen one stands above, because a colour alone does not say what it is. */
@Composable
fun TaskColorChoice(chosen: TaskColor, onChoose: (TaskColor) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Every circle says its own name and whether it is chosen.
        Text(
            stringResource(R.string.tasks_color_chosen, stringResource(chosen.label)), style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.clearAndSetSemantics {},
        )
        FlowRow(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(8.dp), maxItemsInEachRow = 5) {
            TaskColor.entries.forEach { color -> Dot(color, color == chosen) { onChoose(color) } }
        }
    }
}

@Composable
private fun Dot(color: TaskColor, chosen: Boolean, onChoose: () -> Unit) {
    val (container, sign) = orionTonal(color.accent)
    val name = stringResource(color.label)
    Box(
        Modifier.size(48.dp).clip(CircleShape).selectable(chosen, role = Role.RadioButton, onClick = onChoose)
            .then(if (chosen) Modifier.border(2.dp, sign, CircleShape) else Modifier)
            .semantics { contentDescription = name }.testTag("color-${color.key.ifEmpty { "none" }}"),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.padding(6.dp).size(36.dp).background(sign, CircleShape), contentAlignment = Alignment.Center) {
            if (chosen) Icon(Icons.Outlined.Check, null, tint = container)
        }
    }
}
