package com.anisync.android.presentation.settings

import androidx.compose.foundation.background
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.key

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialShapes
import com.anisync.android.presentation.components.orion.OrionAccent
import com.anisync.android.presentation.components.orion.OrionBento
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Mood
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Update
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.VolunteerActivism
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Star
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.platform.LocalContext
import com.anisync.android.BuildConfig
import com.anisync.android.R
import app.iris.ui.motion.IrisMotion
import com.anisync.android.presentation.util.LocalAppSettings
import com.anisync.android.ui.theme.decorativeAvatarShape
import com.anisync.android.ui.theme.resolveDarkTheme

private data class CategoryData(
    val key: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val onClick: () -> Unit
)

/**
 * Main Settings hub screen featuring modern expressive card layouts with search.
 */
@Composable
fun SettingsScreen(
    onCategorySelected: (SettingsCategory) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    // The category open in the two-pane detail (expanded list-detail), or null on compact / before a
    // selection. Its card shows the Material 3 selected state.
    selectedCategory: SettingsCategory? = null,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.onAction(SettingsAction.RefreshCacheSize) }
    SettingsHub(onCategorySelected, onBackClick, uiState.cacheSize, modifier, selectedCategory)
}

@Composable
internal fun SettingsHub(onCategorySelected: (SettingsCategory) -> Unit, onBackClick: () -> Unit, cacheSize: String,
    modifier: Modifier = Modifier, selectedCategory: SettingsCategory? = null) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    SettingsScreenScaffold(
        title = stringResource(R.string.settings),
        onBackClick = onBackClick,
        modifier = modifier,
    ) {

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text(stringResource(R.string.search_settings)) },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(
                            Icons.Default.Clear,
                            contentDescription = stringResource(R.string.clear_search)
                        )
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            shape = RoundedCornerShape(24.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = Color.Transparent,
            ),
            singleLine = true
        )

        val allCategories = listOf(
            CategoryData(
                key = "general",
                title = stringResource(R.string.settings_general),
                subtitle = stringResource(R.string.settings_general_desc),
                icon = Icons.Outlined.Settings,
                onClick = { onCategorySelected(SettingsCategory.General) }
            ),
            CategoryData(
                key = "lookandfeel",
                title = stringResource(R.string.settings_look_and_feel),
                subtitle = stringResource(R.string.settings_look_and_feel_desc),
                icon = Icons.Outlined.Palette,
                onClick = { onCategorySelected(SettingsCategory.LookAndFeel) }
            ),
            CategoryData(
                key = "speech",
                title = stringResource(R.string.speech_title),
                subtitle = stringResource(R.string.speech_desc),
                icon = Icons.Outlined.Mic,
                onClick = { onCategorySelected(SettingsCategory.SpeechRecognition) }
            ),
            CategoryData(
                key = "voice",
                title = stringResource(R.string.voice_title),
                subtitle = stringResource(R.string.voice_desc),
                icon = Icons.Outlined.RecordVoiceOver,
                onClick = { onCategorySelected(SettingsCategory.VoiceOutput) }
            ),
            CategoryData(
                key = "ai",
                title = stringResource(R.string.ai_title),
                subtitle = stringResource(R.string.ai_desc),
                icon = Icons.Outlined.AutoAwesome,
                onClick = { onCategorySelected(SettingsCategory.AiProvider) }
            ),
            CategoryData(
                key = "services",
                title = stringResource(R.string.services_title),
                subtitle = stringResource(R.string.services_desc),
                icon = Icons.Outlined.Extension,
                onClick = { onCategorySelected(SettingsCategory.Services) }
            ),
            CategoryData(
                key = "persona",
                title = stringResource(R.string.persona_title),
                subtitle = stringResource(R.string.persona_desc),
                icon = Icons.Outlined.Mood,
                onClick = { onCategorySelected(SettingsCategory.Persona) }
            ),
            CategoryData(
                key = "memory",
                title = stringResource(R.string.memory_title),
                subtitle = stringResource(R.string.memory_desc),
                icon = Icons.Outlined.Psychology,
                onClick = { onCategorySelected(SettingsCategory.Memory) }
            ),
            CategoryData(
                key = "favorites",
                title = stringResource(R.string.fav_title),
                subtitle = stringResource(R.string.fav_desc),
                icon = Icons.Outlined.Star,
                onClick = { onCategorySelected(SettingsCategory.Favorites) }
            ),
            CategoryData(
                key = "storage",
                title = stringResource(R.string.settings_storage),
                subtitle = stringResource(R.string.settings_storage_subtitle, cacheSize),
                icon = Icons.Outlined.Storage,
                onClick = { onCategorySelected(SettingsCategory.Storage) }
            ),
            CategoryData(
                key = "about",
                title = stringResource(R.string.settings_about),
                subtitle = stringResource(R.string.settings_version, "${BuildConfig.VERSION_NAME} · Build #${BuildConfig.BUILD_NUMBER}"),
                icon = Icons.Outlined.Info,
                onClick = { onCategorySelected(SettingsCategory.About) }
            ),
        )

        val filteredCategories = if (searchQuery.isBlank()) {
            allCategories
        } else {
            allCategories.filter {
                it.title.contains(searchQuery, ignoreCase = true) ||
                        it.subtitle.contains(searchQuery, ignoreCase = true)
            }
        }

        if (filteredCategories.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.no_settings_found),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            // Three groups: the assistant itself, what it can do, and the app around it. Each group is laid out as the bento of
            // Orion ui/Settings.kt Hub (one wide tile, a tall one beside two small ones, one wide); a search lays the matches out two across.
            @Composable fun Slot(category: CategoryData, modifier: Modifier, compact: Boolean = false) {
                val look = settingsLook(category.key)
                OrionBento(category.title, category.subtitle, category.icon, look.accent, look.shape, category.onClick, modifier, compact,
                    selected = selectedCategory != null && category.key == selectedCategory.cardKey(), sharedKey = "settings-${category.key}")
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (searchQuery.isNotBlank()) filteredCategories.chunked(2).forEach { pair ->
                    Row(Modifier.height(132.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { Slot(it, Modifier.weight(1f).fillMaxHeight(), compact = true) }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                } else listOf(
                    R.string.settings_group_assistant to listOf("general", "speech", "voice", "ai", "persona", "memory"),
                    R.string.settings_group_skills to listOf("services", "favorites"),
                    R.string.settings_group_app to listOf("lookandfeel", "storage", "about"),
                ).forEach { (label, keys) ->
                    val slots = keys.mapNotNull { key -> filteredCategories.firstOrNull { it.key == key } }
                    if (slots.isEmpty()) return@forEach
                    SettingsSectionLabel(stringResource(label))
                    Slot(slots[0], Modifier.fillMaxWidth().height(156.dp))
                    when (slots.size) {
                        1 -> {}
                        2 -> Slot(slots[1], Modifier.fillMaxWidth().height(140.dp))
                        3 -> Row(Modifier.height(132.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Slot(slots[1], Modifier.weight(1f).fillMaxHeight(), compact = true)
                            Slot(slots[2], Modifier.weight(1f).fillMaxHeight(), compact = true)
                        }
                        else -> {
                            Row(Modifier.height(268.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Slot(slots[1], Modifier.weight(1f).fillMaxHeight())
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Slot(slots[2], Modifier.fillMaxWidth().weight(1f), compact = true)
                                    Slot(slots[3], Modifier.fillMaxWidth().weight(1f), compact = true)
                                }
                            }
                            slots.drop(4).forEach { Slot(it, Modifier.fillMaxWidth().height(140.dp)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ExpressiveCategoryItem(
    title: String,
    subtitle: String,
    icon: ImageVector,
    customColors: Pair<Color, Color>,
    onClick: () -> Unit,
    shape: androidx.compose.ui.graphics.Shape,
    selected: Boolean = false,
    badge: (@Composable () -> Unit)? = null
) {
    val glow by LocalAppSettings.current.settingsGlow.collectAsStateWithLifecycle()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed && IrisMotion.level.moves) .985f else 1f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "settings-press")
    Surface(
        onClick = onClick, interactionSource = interaction,
        border = androidx.compose.foundation.BorderStroke(.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = .25f)),
        shape = shape,
        // The settings cards are a connected group, so the open category is shown with a filled tonal
        // container (Material 3 selected list item) rather than an outline ring, which would look wrong
        // tracing one segment of the joined block.
        color = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        contentColor = if (selected) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 88.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .background(Brush.horizontalGradient(listOf(customColors.first.copy(alpha = glow), Color.Transparent)))
                .padding(18.dp)
                .fillMaxWidth()
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(56.dp)
                    .clip(decorativeAvatarShape())
                    .background(customColors.first)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = customColors.second,
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = title,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = LocalContentColor.current,
                        maxLines = 1,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    badge?.invoke()
                }
                Text(
                    text = subtitle,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium,
                    color = LocalContentColor.current.copy(alpha = 0.65f),
                    maxLines = 2
                )
            }
            Spacer(Modifier.width(8.dp))
            Surface(shape = RoundedCornerShape(12.dp), color = customColors.first.copy(alpha = .55f)) {
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.padding(5.dp).size(18.dp), tint = customColors.second)
            }
        }
    }
}

/** Maps a [SettingsCategory] to the [CategoryData.key] of its card, so the open category's card can
 *  show the selected state in the two-pane list-detail layout. (App Links has no category — never
 *  selected.) */
private fun SettingsCategory.cardKey(): String = when (this) {
    SettingsCategory.SpeechRecognition -> "speech"
    SettingsCategory.VoiceOutput -> "voice"
    SettingsCategory.AiProvider -> "ai"
    SettingsCategory.Services -> "services"
    SettingsCategory.Persona -> "persona"
    SettingsCategory.Memory -> "memory"
    SettingsCategory.Favorites -> "favorites"
    SettingsCategory.General -> "general"
    SettingsCategory.LookAndFeel -> "lookandfeel"
    SettingsCategory.Storage -> "storage"
    SettingsCategory.About -> "about"
}

@Composable
private fun getCategoryColors(key: String): Pair<Color, Color> {
    val c = MaterialTheme.colorScheme
    return when (key) {
        "speech", "voice", "ai" -> c.primaryContainer to c.onPrimaryContainer
        "services", "memory", "favorites" -> c.tertiaryContainer to c.onTertiaryContainer
        else -> c.secondaryContainer to c.onSecondaryContainer
    }
}
