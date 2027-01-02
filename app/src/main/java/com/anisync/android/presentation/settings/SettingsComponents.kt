@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package com.anisync.android.presentation.settings

import com.anisync.android.presentation.components.orion.orionSpringClick
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Mood
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.res.stringResource
import com.anisync.android.R
import com.anisync.android.presentation.components.orion.OrionAccent
import com.anisync.android.presentation.components.orion.OrionPageHero
import com.anisync.android.presentation.components.orion.orionReveal
import com.anisync.android.presentation.components.orion.orionSharedBounds
import com.anisync.android.presentation.components.orion.orionTonal
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.anisync.android.presentation.components.CollapsingTopBarScaffold
import com.anisync.android.presentation.util.adaptiveReadingWidth

/** How a settings category looks on its hub tile and on its page: accent hue and shape after Orion's CATS table. */
class SettingsLook(val key: String, val title: Int, val desc: Int?, val icon: ImageVector, val accent: Color, val shape: androidx.graphics.shapes.RoundedPolygon)

private val SettingsLooks = listOf(
    SettingsLook("general", R.string.settings_general, R.string.settings_general_desc, Icons.Outlined.Settings, OrionAccent.Blue, MaterialShapes.Cookie9Sided),
    SettingsLook("lookandfeel", R.string.settings_look_and_feel, R.string.settings_look_and_feel_desc, Icons.Outlined.Palette, OrionAccent.Purple, MaterialShapes.Flower),
    SettingsLook("speech", R.string.speech_title, R.string.speech_desc, Icons.Outlined.Mic, OrionAccent.Sky, MaterialShapes.Clover4Leaf),
    SettingsLook("voice", R.string.voice_title, R.string.voice_desc, Icons.Outlined.RecordVoiceOver, OrionAccent.Orange, MaterialShapes.Sunny),
    SettingsLook("ai", R.string.ai_title, R.string.ai_desc, Icons.Outlined.AutoAwesome, OrionAccent.Green, MaterialShapes.Gem),
    SettingsLook("services", R.string.services_title, R.string.services_desc, Icons.Outlined.Extension, OrionAccent.Pink, MaterialShapes.Cookie6Sided),
    SettingsLook("integrations", R.string.integrations_title, R.string.integrations_desc, Icons.Outlined.Hub, OrionAccent.Indigo, MaterialShapes.Clover8Leaf),
    SettingsLook("persona", R.string.persona_title, R.string.persona_desc, Icons.Outlined.Mood, OrionAccent.Fuchsia, MaterialShapes.Puffy),
    SettingsLook("memory", R.string.memory_title, R.string.memory_desc, Icons.Outlined.Psychology, OrionAccent.Teal, MaterialShapes.Pentagon),
    SettingsLook("favorites", R.string.fav_title, R.string.fav_desc, Icons.Outlined.Star, OrionAccent.Yellow, MaterialShapes.SoftBurst),
    SettingsLook("storage", R.string.settings_storage, null, Icons.Outlined.Storage, OrionAccent.Indigo, MaterialShapes.Cookie12Sided),
    SettingsLook("about", R.string.settings_about, null, Icons.Outlined.Info, OrionAccent.Cyan, MaterialShapes.Cookie4Sided),
)

fun settingsLook(key: String): SettingsLook = SettingsLooks.first { it.key == key }

/** The accent of the settings page on screen; section labels and icons take their tone from it (Orion's LocalAccent). */
val LocalSettingsAccent = compositionLocalOf<Color?> { null }

/**
 * A settings page, laid out like Orion ui/Settings.kt Page: it opens on a tinted hero with a turning shape and the title in
 * display type, and everything scrolls together, hero included. A page whose title names a hub category takes that
 * category's accent, shape and description and grows out of its hub tile. A page below such a page names it in [partOf] and looks
 * like it, with a [description] of its own. Any other page gets a plain hero in the theme's colour.
 * What the page says in its [bar] comes up at the bottom edge, above the keyboard. [bottom] stays in sight below the page and keeps clear
 * of the navigation bar itself.
 */
@Composable
fun SettingsScreenScaffold(
    title: String,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    partOf: SettingsLook? = null,
    description: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    bar: SnackbarHostState? = null,
    bottom: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val category = SettingsLooks.firstOrNull { stringResource(it.title) == title }
    val look = partOf ?: category
    val desc = description ?: category?.desc?.let { stringResource(it) }.orEmpty()
    val accent = look?.accent ?: MaterialTheme.colorScheme.primary
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    CompositionLocalProvider(LocalSettingsAccent provides accent) {
        Box(modifier.orionSharedBounds(category?.let { "settings-${it.key}" }).fillMaxSize().background(MaterialTheme.colorScheme.background).imePadding()) {
            Column(Modifier.fillMaxSize()) {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(bottom = 40.dp + if (bottom == null) WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() else 0.dp),
                ) {
                    item(key = "hero") {
                        OrionPageHero(
                            look?.icon ?: Icons.Outlined.Settings, title, desc, accent,
                            look?.shape ?: MaterialShapes.Cookie9Sided, topInset = statusBar,
                        ) {
                            Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = onBackClick) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.local_back)) }
                                Spacer(Modifier.weight(1f))
                                actions()
                            }
                        }
                    }
                    item(key = "content") {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).adaptiveReadingWidth().orionReveal(1),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            content()
                        }
                    }
                }
                bottom?.invoke()
            }
            bar?.let { SnackbarHost(it, Modifier.align(Alignment.BottomCenter).navigationBarsPadding()) }
        }
    }
}

/**
 * Small section label shown above a [SettingsGroup] or a bespoke control block. Kept subtle
 * (labelLarge / primary) so groups still carry the visual weight.
 */
@Composable
fun SettingsSectionLabel(
    text: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmallEmphasized,
        color = LocalSettingsAccent.current?.let { orionTonal(it).second } ?: MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(start = 16.dp, top = 16.dp, bottom = 10.dp)
    )
}

/**
 * A grouped container for settings items using transparent layout and 2dp item gaps.
 */
@Composable
fun SettingsGroup(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp)),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        content = content
    )
}

/**
 * Base unified generic settings item that supports leading icons, titles, subtitles, and trailing elements.
 */
@Composable
fun SettingsItem(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    leadingContent: (@Composable () -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    titleBadge: (@Composable () -> Unit)? = null,
    trailingContent: @Composable () -> Unit = {}
) {
    val glow by com.anisync.android.presentation.util.LocalAppSettings.current.settingsGlow.collectAsState()
    // A segment of its group: the group's clip gives the outer corners, so the row itself needs no border and does not shrink on press.
    Surface(
        onClick = onClick, enabled = enabled,
        shape = RoundedCornerShape(4.dp),
        color = containerColor,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(MaterialTheme.colorScheme.primaryContainer.copy(alpha = glow), Color.Transparent))).padding(16.dp).fillMaxWidth()
        ) {
            if (leadingContent != null) {
                Box(modifier = Modifier.padding(end = 16.dp)) { leadingContent() }
            } else if (icon != null) {
                Box(
                    modifier = Modifier.padding(end = 14.dp).size(40.dp).clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (enabled) .55f else .2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f).padding(end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val titleColor = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                if (titleBadge == null) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = titleColor
                    )
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            color = titleColor,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        titleBadge()
                    }
                }
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    )
                }
            }
            Box(contentAlignment = Alignment.Center) {
                trailingContent()
            }
        }
    }
}

/**
 * Shared switch palette so every toggle in Settings reads the same: primary track when on, a muted
 * container track with an outlined thumb when off.
 */
@Composable
fun appSwitchColors(): SwitchColors = SwitchDefaults.colors(
    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
    checkedTrackColor = MaterialTheme.colorScheme.primary,
    uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
    uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    uncheckedBorderColor = MaterialTheme.colorScheme.outline,
)

/**
 * A settings item with a trailing switch toggle.
 */
@Composable
fun SwitchSettingsItem(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    titleBadge: (@Composable () -> Unit)? = null
) {
    SettingsItem(
        title = title,
        subtitle = subtitle,
        icon = icon,
        enabled = enabled,
        onClick = { onCheckedChange(!checked) },
        modifier = modifier,
        titleBadge = titleBadge,
        trailingContent = {
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled,
                colors = appSwitchColors()
            )
        }
    )
}

/**
 * A row that does two things: tapping the label area opens a sub-screen, while a trailing switch
 * (separated by a vertical pipe) flips a value inline. The pipe hints the row is more than a toggle.
 */
@Composable
fun SplitToggleSettingsItem(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp)),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.height(IntrinsicSize.Min),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onClick)
                    .padding(16.dp),
            ) {
                if (icon != null) {
                    Box(
                        modifier = Modifier.padding(end = 16.dp).size(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (subtitle != null) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .padding(vertical = 14.dp)
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.outlineVariant),
            )
            Box(
                modifier = Modifier.padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Switch(checked = checked, onCheckedChange = onCheckedChange, modifier = Modifier.semantics { contentDescription = title }, colors = appSwitchColors())
            }
        }
    }
}

/**
 * A settings item with a trailing radio button.
 */
@Composable
fun RadioSettingsItem(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    leadingContent: (@Composable () -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer
) {
    SettingsItem(
        title = title,
        subtitle = subtitle,
        icon = icon,
        enabled = enabled,
        onClick = onClick,
        modifier = modifier,
        leadingContent = leadingContent,
        containerColor = containerColor,
        trailingContent = {
            RadioButton(
                selected = selected,
                onClick = null,
                enabled = enabled
            )
        }
    )
}

/**
 * A clickable settings item showing the current value as its subtitle. Set [showArrow] when the row
 * opens a sub-screen — only those rows get the trailing chevron. Rows that open a bottom-sheet
 * picker leave it off, since the sheet (not a screen) is what appears.
 */
@Composable
fun SelectionSettingsItem(
    title: String,
    currentValue: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    showArrow: Boolean = false
) {
    SettingsItem(
        title = title,
        subtitle = currentValue,
        icon = icon,
        enabled = enabled,
        onClick = onClick,
        modifier = modifier,
        trailingContent = {
            if (showArrow) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                )
            }
        }
    )
}

/**
 * Empty divider bridging legacy gap structure; spacing is now handled via Arrangement.spacedBy(2.dp).
 */
@Composable
fun SettingsDivider(
    startPadding: Dp = 56.dp,
    endPadding: Dp = 20.dp
) {
    // Left intentionally empty to retain original gap spacing
}

/**
 * A row-shaped block inside a [SettingsGroup] that holds a set of [SettingsChoiceTile]s instead of a
 * single setting, so visual pickers sit in the same grouped list as the rows around them.
 */
@Composable
fun SettingsBlock(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(12.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content
        )
    }
}

/**
 * One option of a visual picker. Selected reads as a tonal container with a 2dp primary outline,
 * the treatment the old picker sheets used for their cards. [content] draws in [LocalContentColor].
 */
@Composable
fun SettingsChoiceTile(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    content: @Composable () -> Unit
) {
    val container by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        label = "ChoiceTileContainer"
    )
    val border by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        label = "ChoiceTileBorder"
    )
    Surface(
        selected = selected,
        onClick = onClick,
        shape = shape,
        color = container,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(2.dp, border),
        modifier = modifier.semantics { role = Role.RadioButton }
    ) {
        content()
    }
}
