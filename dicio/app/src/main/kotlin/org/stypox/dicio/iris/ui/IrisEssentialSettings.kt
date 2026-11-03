package org.stypox.dicio.iris.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.marmalade.stt.ui.screen.SettingsViewModel

/** Only settings used by Iris; upstream standalone screens remain available in source. */
@Composable
fun IrisAppearanceSettings(vm: SettingsViewModel = hiltViewModel()) {
    val appearance by vm.appearance.collectAsStateWithLifecycle()
    appearance?.let { app.marmalade.stt.ui.screen.AppearanceSection(it, vm::setThemeMode, vm::setThemePreset) }
}

@Composable
fun IrisRecognitionSettings(onModels: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val prefs by vm.speech.collectAsStateWithLifecycle()
    val failed by vm.saveFailed.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label("Spracherkennung", "Speech recognition"), style = MaterialTheme.typography.headlineSmall)
        Text(label("Die Erkennung folgt der Iris-Sprache. Das Modell muss diese Sprache unterstützen.", "Recognition follows the Iris language. Choose a model supporting that language."))
        OutlinedButton(onClick = onModels) { Text(label("Modelle auswählen und verwalten", "Choose and manage models")) }
        prefs?.let { p -> app.marmalade.stt.ui.screen.EndOfSpeechSection(
            assistantOnly = true, prefs = p, onKeyboardEndChange = vm::setKeyboardEnd,
            onAppsEndChange = vm::setAppsEnd, onMinSilenceChange = vm::setMinSilenceSeconds,
            onPatienceChange = vm::setPatience, onEndWordsChange = vm::setEndWords) }
        if (failed) Text(label("Einstellung konnte nicht gespeichert werden.", "Could not save setting."), color = MaterialTheme.colorScheme.error)
    }
}

@Composable
fun IrisOutputSettings(onVoices: () -> Unit, onModels: () -> Unit, onPerformance: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(label("Stimme und Sprachausgabe", "Voice and speech output"), style = MaterialTheme.typography.headlineSmall)
        Text(label("Iris verwendet die ausgewählte lokale Stimme. Eine Änderung der Android-Standardstimme ist nicht erforderlich.", "Iris uses the selected local voice. Changing Android's default voice is unnecessary."))
        OutlinedButton(onClick = onVoices) { Text(label("Stimme auswählen und anhören", "Choose and preview voice")) }
        OutlinedButton(onClick = onModels) { Text(label("TTS-Modelle und Aussprache", "TTS models and pronunciation")) }
        OutlinedButton(onClick = onPerformance) { Text(label("Leistung und Laufzeit", "Performance and runtime")) }
    }
}

@Composable
fun IrisInfoSettings(onSttLicenses: () -> Unit, onTtsLicenses: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var showMusicLicense by remember { mutableStateOf(false) }
    var licenseFile by remember { mutableStateOf("audile-songrecfp.txt") }
    if (showMusicLicense) {
        val license = remember(licenseFile) { context.assets.open("iris_licenses/$licenseFile").bufferedReader().use { it.readText() } }
        AlertDialog(onDismissRequest = { showMusicLicense = false },
            title = { Text(if (licenseFile == "audile-songrecfp.txt") "Audile / SongRec · GPL-3.0+" else if (licenseFile.startsWith("rust-")) "Rust · Open-source licenses" else "Lumo / AndroidX WebKit") },
            text = { androidx.compose.foundation.text.selection.SelectionContainer { Text(license, Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) } },
            confirmButton = { TextButton(onClick = { showMusicLicense = false }) { Text(label("Schließen", "Close")) } })
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Iris", style = MaterialTheme.typography.headlineSmall)
        Text(label("Lokaler Sprachassistent mit Dicio, Marmalade STT und Marmalade TTS. Optionaler Lumo-Cloudmodus. Wetterdaten werden nur aus deiner Breezy-Verbindung gelesen.", "Local assistant using Dicio, Marmalade STT and Marmalade TTS. Optional Lumo cloud mode. Weather comes only from your Breezy connection."))
        Text("GPL-3.0 · https://github.com/madebycli/Iris")
        OutlinedButton(onClick = onSttLicenses) { Text(label("Dicio / STT: Lizenzen", "Dicio / STT: licenses")) }
        OutlinedButton(onClick = onTtsLicenses) { Text(label("TTS: Lizenzen", "TTS: licenses")) }
        OutlinedButton(onClick = { licenseFile = "audile-songrecfp.txt"; showMusicLicense = true }) { Text(label("Musikerkennung: Quellnachweis und Lizenz", "Music recognition: source and license")) }
        OutlinedButton(onClick = { licenseFile = "rust-dependencies.txt"; showMusicLicense = true }) { Text(label("Rust-Abhängigkeiten: Lizenzen", "Rust dependencies: licenses")) }
        OutlinedButton(onClick = { licenseFile = "lumo-integration.txt"; showMusicLicense = true }) { Text(label("Lumo-Anbindung: Quellen und Lizenzen", "Lumo integration: sources and licenses")) }
        OutlinedButton(onClick = { licenseFile = "rust-runtime.txt"; showMusicLicense = true }) { Text(label("Rust-Laufzeit: Lizenz", "Rust runtime: license")) }
    }
}
