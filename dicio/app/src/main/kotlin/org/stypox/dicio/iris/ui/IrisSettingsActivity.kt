package org.stypox.dicio.iris.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dagger.hilt.android.AndroidEntryPoint
import org.stypox.dicio.iris.IrisAssistant
import org.stypox.dicio.iris.agent.PersonaPack
import org.stypox.dicio.iris.agent.PersonaPrompt
import org.stypox.dicio.iris.agent.PersonaStyle
import org.stypox.dicio.ui.theme.AppTheme
import javax.inject.Inject

/** Iris settings: links to the original Marmalade STT/TTS setup, and personalities (built-in styles + imported files). */
// Iris: old settings deep links now enter the common host rather than a second screen shell.
class IrisSettingsActivity : android.app.Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startActivity(Intent(this, org.stypox.dicio.MainActivity::class.java).putExtra("iris.route", "settings"))
        finish()
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun IrisPersonalityScreen(iris: IrisAssistant, onBack: () -> Unit, open: (Class<*>) -> Unit, showSpeechLinks: Boolean = true) {
    val prefs = iris.prefs
    val context = LocalContext.current
    var style by remember { mutableStateOf(prefs.style) }
    var refresh by remember { mutableStateOf(0) }
    var selected by remember { mutableStateOf(prefs.personaPackId) }
    var importText by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    val packs = remember(refresh) { iris.personas.all() }

    fun import(raw: String) {
        when (val r = PersonaPack.parse(raw)) {
            is PersonaPack.Parsed.Ok -> {
                iris.personas.save(r.pack); prefs.personaPackId = r.pack.id; selected = r.pack.id; importText = ""; refresh++
                message = "Importiert und ausgewählt: ${r.pack.name} (${r.pack.responses.values.sumOf { it.size }} Vorlagen)."
            }
            is PersonaPack.Parsed.Invalid -> message = "Nicht importiert:\n" + r.problems.joinToString("\n") { "• $it" } +
                "\n\nSchick diese Meldung der KI mit dem Satz „Behebe das und gib nur das JSON aus“."
        }
    }
    val fileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = try { context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } } catch (e: Exception) { null }
            if (text == null || text.length > 500_000) message = "Die Datei konnte nicht gelesen werden oder ist zu groß." else import(text)
        }
    }

    Scaffold(topBar = { TopAppBar(title = { Text("Iris – Sprache und Persönlichkeit") }, navigationIcon = { OutlinedButton(onClick = onBack) { Text("Zurück") } }) }) { pad ->
        LazyColumn(Modifier.padding(pad).padding(horizontal = 16.dp).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (showSpeechLinks) {
            item { Text("Sprache und Stimme", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 12.dp)) }
            item {
                Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Modelle, Stimmen, Engines und Einstellungen verwaltest du in den original Marmalade-Oberflächen, die in dieser App enthalten sind. Lade dort ein Spracherkennungs-Modell (z. B. Parakeet) und eine deutsche Stimme herunter.", style = MaterialTheme.typography.bodyMedium)
                    Button(onClick = { open(app.marmalade.stt.MainActivity::class.java) }, Modifier.fillMaxWidth()) { Text("Spracherkennung (Marmalade STT)") }
                    Button(onClick = { open(app.marmalade.tts.MainActivity::class.java) }, Modifier.fillMaxWidth()) { Text("Sprachausgabe (Marmalade TTS)") }
                } }
            }
            }
            item { Text("Persönlichkeit", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 12.dp)) }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Eingebaute Stile (kurze Bestätigungen nach erledigten Aktionen)", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PersonaStyle.entries.forEach { s ->
                            FilterChip(selected = selected == null && style == s, onClick = { style = s; prefs.style = s; selected = null; prefs.personaPackId = null }, label = { Text(s.label) })
                        }
                    }
                    if (packs.isNotEmpty()) {
                        Text("Importierte Persönlichkeiten (ganze Sätze mit echten Werten)", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            packs.forEach { k -> FilterChip(selected = selected == k.id, onClick = { selected = k.id; prefs.personaPackId = k.id }, label = { Text(k.name) }) }
                        }
                        packs.firstOrNull { it.id == selected }?.let { k ->
                            Text(k.description, style = MaterialTheme.typography.bodySmall)
                            OutlinedButton(onClick = { iris.personas.delete(k.id); prefs.personaPackId = null; selected = null; refresh++; message = "Gelöscht: ${k.name}" }) { Text("Diese Persönlichkeit löschen") }
                        }
                    }
                }
            }
            item { Text("Neue Persönlichkeit importieren", style = MaterialTheme.typography.titleMedium) }
            item {
                Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("1. Vorlage kopieren und in eine KI deiner Wahl einfügen, dahinter beschreiben, wie Iris sein soll. 2. Antwort der KI hier einfügen oder als Datei wählen.", style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(onClick = {
                        (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Iris Persönlichkeit", PersonaPrompt.TEMPLATE))
                        message = "Vorlage kopiert. In die KI einfügen und deine Wunsch-Persönlichkeit hinten ergänzen."
                    }, Modifier.fillMaxWidth()) { Text("Vorlage für die KI kopieren") }
                    OutlinedTextField(importText, { importText = it }, label = { Text("JSON der KI hier einfügen") }, modifier = Modifier.fillMaxWidth(), minLines = 4, maxLines = 10)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { import(importText) }, enabled = importText.isNotBlank()) { Text("Prüfen und importieren") }
                        OutlinedButton(onClick = { fileLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }) { Text("Datei wählen") }
                    }
                    if (message.isNotEmpty()) Text(message, style = MaterialTheme.typography.bodyMedium)
                } }
            }
            item { Text("Iris arbeitet ohne KI-Modell: Befehle laufen sofort über Dicio. Wetterdaten kommen aus der eingerichteten Breezy-Weather-Verbindung. Wecker werden an die Uhr-App übergeben; Iris sagt ehrlich, ob Android den Wecker bestätigt hat.", style = MaterialTheme.typography.bodySmall) }
        }
    }
}
