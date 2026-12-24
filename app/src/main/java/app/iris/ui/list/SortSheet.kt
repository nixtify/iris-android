@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package app.iris.ui.list

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.anisync.android.R
import com.anisync.android.presentation.components.AppModalBottomSheet

/** An order as the core keeps it: by what, and whether it runs the other way around ([desc]). */
data class Sorting<K>(val by: K, val desc: Boolean)

/** One of the two directions of an order, in words that fit it: "Neueste zuerst". */
class SortWay(@param:StringRes val label: Int, val desc: Boolean)

/** Something to sort by. [ways] holds its two directions, the one it starts with first; the order of the person's own hand has none. */
class SortOption<K>(val by: K, @param:StringRes val label: Int, val ways: Pair<SortWay, SortWay>? = null) {
    internal val start get() = Sorting(by, ways?.first?.desc ?: false)
}

/** The window at the bottom that sorts a folder or a list. A choice takes effect at once, and the window stays for the direction. */
@Composable
fun <K> SortSheet(options: List<SortOption<K>>, chosen: Sorting<K>, onChoose: (Sorting<K>) -> Unit, onDismiss: () -> Unit) {
    AppModalBottomSheet(onDismiss) { SortChoices(options, chosen, onChoose) }
}

@Composable
internal fun <K> SortChoices(options: List<SortOption<K>>, chosen: Sorting<K>, onChoose: (Sorting<K>) -> Unit) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp).testTag("sort")) {
        SheetTitle(stringResource(R.string.sort_title))
        Column(Modifier.selectableGroup()) {
            options.forEach { option ->
                Row(
                    // tapping what is chosen already must not turn its direction around; the own order has none, so one that is stored there goes
                    Modifier.fillMaxWidth().heightIn(min = 52.dp).selectable(option.by == chosen.by, role = Role.RadioButton) { if (option.by != chosen.by || option.ways == null && chosen.desc) onChoose(option.start) }.padding(horizontal = 8.dp),
                    Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
                ) {
                    RadioButton(option.by == chosen.by, onClick = null)
                    Text(stringResource(option.label), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        options.firstOrNull { it.by == chosen.by }?.ways?.let { (first, second) -> Ways(listOf(first, second), chosen.desc) { onChoose(chosen.copy(desc = it)) } }
    }
}

/** Both directions next to each other, or one below the other where large type leaves no room for the words. */
@Composable
private fun Ways(ways: List<SortWay>, desc: Boolean, onWay: (Boolean) -> Unit) {
    val roomy = LocalConfiguration.current.screenWidthDp >= 360 * LocalDensity.current.fontScale
    val button = @Composable { way: SortWay, modifier: Modifier, i: Int ->
        ToggleButton(
            way.desc == desc, { onWay(way.desc) }, modifier.heightIn(min = 48.dp).semantics { role = Role.RadioButton },
            shapes = when { !roomy -> ToggleButtonDefaults.shapesFor(48.dp); i == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes(); else -> ButtonGroupDefaults.connectedTrailingButtonShapes() },
        ) { Text(stringResource(way.label), textAlign = TextAlign.Center) }
    }
    if (roomy) Row(Modifier.fillMaxWidth().padding(top = 12.dp).selectableGroup(), Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) { ways.forEachIndexed { i, way -> button(way, Modifier.weight(1f), i) } }
    else Column(Modifier.fillMaxWidth().padding(top = 12.dp).selectableGroup(), Arrangement.spacedBy(4.dp)) { ways.forEachIndexed { i, way -> button(way, Modifier.fillMaxWidth(), i) } }
}
