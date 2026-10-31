package org.stypox.dicio.iris.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.lazy.items
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.stypox.dicio.iris.IrisAssistant
import org.stypox.dicio.iris.agent.ChatTemplate
import org.stypox.dicio.iris.agent.PersonaStyle
import org.stypox.dicio.iris.core.CatalogModel
import org.stypox.dicio.iris.core.DownloadState
import org.stypox.dicio.iris.core.IrisPrefs
import org.stypox.dicio.iris.core.ModelCatalog
import org.stypox.dicio.iris.core.Runtime
import org.stypox.dicio.ui.theme.AppTheme
import javax.inject.Inject

/** One place for everything Iris specific. STT/TTS keep their full original Marmalade setup UIs. */
@AndroidEntryPoint
class IrisSettingsActivity : ComponentActivity() {
    @Inject lateinit var iris: IrisAssistant

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        iris.prefs.onboardingShown = true
        setContent { AppTheme { IrisSettingsScreen(iris, onBack = { finish() }, open = { startActivity(Intent(this, it)) }) } }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun IrisSettingsScreen(iris: IrisAssistant, onBack: () -> Unit, open: (Class<*>) -> Unit) {
    val prefs = iris.prefs
    val models = iris.models
    val scope = rememberCoroutineScope()
    val download by models.state.collectAsState()
    var refresh by remember { mutableStateOf(0) }
    var name by remember { mutableStateOf(prefs.assistantName) }
    var user by remember { mutableStateOf(prefs.userName) }
    var style by remember { mutableStateOf(prefs.style) }
    var custom by remember { mutableStateOf(prefs.customInstructions) }
    var selected by remember { mutableStateOf(prefs.selectedModel) }
    var gpu by remember { mutableStateOf(prefs.useGpu) }
    var fast by remember { mutableStateOf(prefs.fastCommands) }
    var keep by remember { mutableStateOf(prefs.keepListening) }
    var cloud by remember { mutableStateOf(prefs.cloudEnabled) }
    var cloudUrl by remember { mutableStateOf(prefs.cloudUrl) }
    var cloudKey by remember { mutableStateOf(prefs.cloudKey) }
    var cloudModel by remember { mutableStateOf(prefs.cloudModel) }
    var customTemplate by remember { mutableStateOf(prefs.customTemplate) }
    var customRuntime by remember { mutableStateOf(prefs.customRuntime) }
    var message by remember { mutableStateOf("") }
    var testing by remember { mutableStateOf(false) }
    var downloadJob by remember { mutableStateOf<Job?>(null) }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            message = "Modell wird importiert …"
            message = try { models.importCustom(uri); selected = IrisPrefs.CUSTOM_ID; prefs.selectedModel = selected; refresh++; "Eigenes Modell importiert." }
            catch (e: Exception) { "Import fehlgeschlagen: ${e.message}" }
        }
    }

    Scaffold(topBar = { TopAppBar(title = { Text("Iris – KI, Stimme, Persönlichkeit") }, navigationIcon = { OutlinedButton(onClick = onBack) { Text("Zurück") } }) }) { pad ->
        LazyColumn(Modifier.padding(pad).padding(horizontal = 16.dp).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { Section("Spracherkennung und Sprachausgabe") }
            item {
                Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Modelle, Stimmen, Engines und Einstellungen verwaltest du in den original Marmalade-Oberflächen, die in dieser App enthalten sind. Lade dort ein Spracherkennungs-Modell (z. B. Parakeet) und eine deutsche Stimme herunter.", style = MaterialTheme.typography.bodyMedium)
                    Button(onClick = { open(app.marmalade.stt.MainActivity::class.java) }, Modifier.fillMaxWidth()) { Text("Spracherkennung (Marmalade STT)") }
                    Button(onClick = { open(app.marmalade.tts.MainActivity::class.java) }, Modifier.fillMaxWidth()) { Text("Sprachausgabe (Marmalade TTS)") }
                } }
            }

            item { Section("KI-Modell (lokal)") }
            items(ModelCatalog.ALL) { m ->
                ModelCard(m, models.isInstalled(m) || refresh < 0, selected == m.id, download, models.partialBytes(m),
                    onDownload = { downloadJob = scope.launch { try { models.download(m); refresh++ } catch (_: Exception) { } } },
                    onCancel = { downloadJob?.cancel() },
                    onSelect = { selected = m.id; prefs.selectedModel = m.id; message = "Ausgewählt: ${m.name}" },
                    onDelete = { models.delete(m); refresh++ })
            }
            item {
                Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Eigenes Modell", style = MaterialTheme.typography.titleMedium)
                    Text("Eigene Datei aus dem Speicher: .litertlm (LiteRT-LM, z. B. Gemma/Qwen3) oder .task (MediaPipe). GGUF wird nicht unterstützt. Modell und Lizenz prüfst du selbst.", style = MaterialTheme.typography.bodySmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Runtime.entries.forEach { r ->
                            FilterChip(selected = customRuntime == r.name, onClick = { customRuntime = r.name; prefs.customRuntime = r.name },
                                label = { Text(if (r == Runtime.LITERT_LM) "LiteRT-LM (.litertlm)" else "MediaPipe (.task)") })
                        }
                    }
                    if (customRuntime == Runtime.MEDIAPIPE.name) {
                        Text("Prompt-Format des .task-Modells:", style = MaterialTheme.typography.labelMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ChatTemplate.entries.forEach { t ->
                                FilterChip(selected = customTemplate == t.name, onClick = { customTemplate = t.name; prefs.customTemplate = t.name }, label = { Text(t.name) })
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { importLauncher.launch(arrayOf("*/*")) }) { Text("Datei wählen") }
                        OutlinedButton(onClick = { selected = IrisPrefs.CUSTOM_ID; prefs.selectedModel = selected }, enabled = models.customFile.isFile) { Text(if (selected == IrisPrefs.CUSTOM_ID) "Ausgewählt" else "Verwenden") }
                        if (models.customFile.isFile) OutlinedButton(onClick = { models.deleteCustom(); refresh++ }) { Text("Löschen") }
                    }
                } }
            }
            item { SwitchRow("GPU verwenden (sonst CPU)", "Auf dem Pixel 9 wird keine NPU genutzt. Wenn ein Modell mit GPU nicht startet, CPU wählen.", gpu) { gpu = it; prefs.useGpu = it } }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(enabled = !testing, onClick = { scope.launch {
                        testing = true; message = "Modell wird geladen und getestet …"
                        message = withContext(Dispatchers.Default) { iris.selfTest() }
                        testing = false
                    } }, modifier = Modifier.fillMaxWidth()) { Text("Modell testen (misst die Antwortzeit)") }
                    if (message.isNotEmpty()) Text(message, style = MaterialTheme.typography.bodyMedium)
                }
            }

            item { Section("Persönlichkeit") }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it; prefs.assistantName = it }, label = { Text("Name des Assistenten") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(user, { user = it; prefs.userName = it }, label = { Text("Dein Name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    Text("Stil", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PersonaStyle.entries.forEach { s -> FilterChip(selected = style == s, onClick = { style = s; prefs.style = s }, label = { Text(s.label) }) }
                    }
                    OutlinedTextField(custom, { custom = it; prefs.customInstructions = it }, label = { Text("Eigene Anweisungen an den Charakter") },
                        supportingText = { Text("z. B. „Nenn mich Boss, sei kurz angebunden und mach trockene Witze.“ Die Sicherheitsregeln (keine erfundenen Ergebnisse) bleiben immer aktiv.") },
                        modifier = Modifier.fillMaxWidth(), minLines = 3)
                }
            }

            item { Section("Verhalten") }
            item { SwitchRow("Schnellbefehle ohne KI", "Eindeutige Befehle (Taschenlampe, Musik, Uhrzeit) laufen direkt über Dicio, ohne Wartezeit – aber ohne deine Persönlichkeit in der Antwort.", fast) { fast = it; prefs.fastCommands = it } }
            item { SwitchRow("Zuhören nach Rückfragen", "Stellt Iris eine Frage, öffnet sich das Mikrofon nach der Antwort automatisch wieder.", keep) { keep = it; prefs.keepListening = it } }
            item { OutlinedButton(onClick = { iris.agent.clearHistory(); message = "Gesprächsverlauf der KI gelöscht." }, Modifier.fillMaxWidth()) { Text("KI-Gedächtnis dieser Sitzung löschen") } }

            item { Section("Cloud-KI (optional)") }
            item {
                Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SwitchRow("Cloud-Anbieter statt lokalem Modell", "Standard ist AUS. Wenn aktiv, werden deine Eingaben und Werkzeug-Ergebnisse an den unten genannten Anbieter gesendet. Jede Cloud-Antwort ist im Chat gekennzeichnet.", cloud) { cloud = it; prefs.cloudEnabled = it }
                    OutlinedTextField(cloudUrl, { cloudUrl = it; prefs.cloudUrl = it }, label = { Text("Basis-URL (OpenAI-kompatibel)") }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                    OutlinedTextField(cloudModel, { cloudModel = it; prefs.cloudModel = it }, label = { Text("Modellname") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(cloudKey, { cloudKey = it; prefs.cloudKey = it }, label = { Text("API-Schlüssel") }, modifier = Modifier.fillMaxWidth(), singleLine = true, visualTransformation = PasswordVisualTransformation())
                } }
            }
            item { Section("Hinweise") }
            item { Text("Wecker, Kalender-Editor und Tasks.org-Aufgaben werden an die jeweilige App übergeben; Iris sagt dir ehrlich, ob etwas bestätigt ist oder du dort noch speichern musst. Wetter, Suche und Cloud-KI brauchen Internet.", style = MaterialTheme.typography.bodySmall) }
            item { androidx.compose.foundation.layout.Spacer(Modifier.padding(24.dp)) }
        }
    }
}

@Composable private fun Section(title: String) = Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 12.dp))

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) { Text(title, style = MaterialTheme.typography.titleMedium); Text(subtitle, style = MaterialTheme.typography.bodySmall) }
        Switch(checked, onChange)
    }
}

@Composable
private fun ModelCard(
    m: CatalogModel, installed: Boolean, selected: Boolean, download: DownloadState, partial: Long,
    onDownload: () -> Unit, onCancel: () -> Unit, onSelect: () -> Unit, onDelete: () -> Unit,
) {
    val running = download as? DownloadState.Running
    val thisRunning = running?.modelId == m.id
    Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(m.name, style = MaterialTheme.typography.titleMedium)
        Text("${m.sizeBytes / 1_000_000} MB · Lizenz ${m.license}", style = MaterialTheme.typography.labelMedium)
        Text(m.description, style = MaterialTheme.typography.bodySmall)
        Text("Teststand: ${m.tested}", style = MaterialTheme.typography.labelSmall)
        if (thisRunning) {
            LinearProgressIndicator(progress = { running!!.done.toFloat() / running.total }, Modifier.fillMaxWidth())
            Text("${running!!.done / 1_000_000} von ${running.total / 1_000_000} MB", style = MaterialTheme.typography.labelSmall)
        }
        (download as? DownloadState.Failed)?.takeIf { it.modelId == m.id }?.let { Text("Fehler: ${it.message}", color = MaterialTheme.colorScheme.error) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            when {
                thisRunning -> OutlinedButton(onClick = onCancel) { Text("Abbrechen") }
                installed -> {
                    Button(onClick = onSelect, enabled = !selected) { Text(if (selected) "Ausgewählt" else "Verwenden") }
                    OutlinedButton(onClick = onDelete) { Text("Löschen") }
                }
                else -> Button(onClick = onDownload, enabled = running == null) { Text(if (partial > 0) "Fortsetzen" else "Herunterladen") }
            }
        }
    } }
}
