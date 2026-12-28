package app.iris.ui.persona

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.iris.persona.Persona
import app.iris.persona.partChanges
import app.iris.ui.serviceName
import com.anisync.android.R
import com.anisync.android.presentation.components.orion.OrionCtaButton
import com.anisync.android.presentation.settings.SettingsGroup
import com.anisync.android.presentation.settings.SettingsItem
import com.anisync.android.presentation.settings.SettingsScreenScaffold
import com.anisync.android.presentation.settings.SettingsSectionLabel
import com.anisync.android.presentation.settings.settingsLook
import java.util.Locale

/**
 * A character before the user takes it: all of it, in every language it has, with nothing folded away or cut (docs/design/persona.md).
 * What the user does not see here they cannot judge.
 */
@Composable
internal fun PersonaPreviewScreen(preview: PersonaImport.Preview, onTake: () -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    BackHandler(onBack = onClose)
    val now = preview.now
    val old = preview.replaces?.character
    SettingsScreenScaffold(
        stringResource(if (preview.replaces == null) R.string.persona_import_take_title else R.string.persona_import_replace_title, now.name), onClose, modifier, partOf = settingsLook("persona"),
        description = stringResource(R.string.persona_import_size, dialCount(now.languages.values.first()), now.tokensMax),
        bottom = { Buttons(preview, onTake, onClose) },
    ) {
        PersonaNotice(Icons.Outlined.Info, stringResource(R.string.persona_import_warning, serviceName(preview.provider)))
        preview.replaces?.reset?.forEach { SmallPrint(stringResource(R.string.persona_import_back_to_default, it)) }
        SelectionContainer {
            androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                languages(now.languages.keys + old?.languages?.keys.orEmpty()).forEach { code ->
                    SettingsSectionLabel(stringResource(R.string.persona_import_text_in, Locale.forLanguageTag(code).displayLanguage))
                    SettingsGroup {
                        val changes = partChanges(old?.languages?.get(code), now.languages[code])
                        changes.forEach { PartItem(it, marked = old != null) }
                        now.languages[code]?.let { PartItem(stringResource(R.string.persona_section_address), addressName(it.address), old?.languages?.get(code)?.let { before -> addressName(before.address) }) }
                    }
                }
            }
        }
        SmallPrint(stringResource(R.string.persona_import_rules))
    }
}

/** What is wrong, mistake by mistake, to read and to hand to whoever wrote the text. */
@Composable
internal fun PersonaFaultsScreen(faulty: PersonaImport.Faulty, onCopy: (String) -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    BackHandler(onBack = onClose)
    val rows = faulty.faults.map { faultPlace(it) to faultText(it) }
    SettingsScreenScaffold(
        faulty.name?.let { stringResource(R.string.persona_broken_title, it) } ?: stringResource(R.string.persona_faults_title), onClose, modifier, partOf = settingsLook("persona"),
        description = pluralStringResource(R.plurals.persona_faults, rows.size, rows.size),
    ) {
        SelectionContainer { SettingsGroup { rows.forEach { (place, text) -> PartItem(place, text) } } }
        val all = rows.joinToString("\n") { (place, text) -> "$place: $text" }
        SettingsGroup {
            SettingsItem(stringResource(R.string.persona_faults_copy), { onCopy(all) }, subtitle = stringResource(R.string.persona_faults_copy_desc), icon = Icons.Outlined.ContentCopy)
        }
    }
}

@Composable
private fun Buttons(preview: PersonaImport.Preview, onTake: () -> Unit, onClose: () -> Unit) =
    Surface(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainerLow, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), shadowElevation = 3.dp) {
        val cancel: @Composable (Modifier) -> Unit = { OrionCtaButton(stringResource(R.string.persona_import_cancel), onClose, it, tonal = true) }
        val take: @Composable (Modifier) -> Unit = {
            OrionCtaButton(stringResource(if (preview.replaces == null) R.string.persona_import_take else R.string.persona_import_replace), onTake, it)
        }
        androidx.compose.foundation.layout.Column(Modifier.navigationBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when {
                preview.full -> { SmallPrint(stringResource(R.string.persona_import_full)); cancel(Modifier) }
                // two buttons beside each other would cut their words
                largeText() -> { take(Modifier); cancel(Modifier) }
                else -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { cancel(Modifier.weight(1f)); take(Modifier.weight(1f)) }
            }
        }
    }

@Composable
private fun dialCount(persona: Persona): String = pluralStringResource(R.plurals.persona_dial_count, persona.dials.size, persona.dials.size)

/** The user's own language first. */
private fun languages(codes: Set<String>): List<String> = codes.sortedWith(compareBy({ it != Locale.getDefault().language }, { it }))
