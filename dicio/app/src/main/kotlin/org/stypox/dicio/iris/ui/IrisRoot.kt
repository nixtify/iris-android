package org.stypox.dicio.iris.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.*
import app.marmalade.stt.ui.irisSttDestinations
import app.marmalade.tts.ui.irisTtsDestinations
import app.marmalade.stt.ui.Routes as SttRoutes
import app.marmalade.tts.ui.Routes as TtsRoutes
import app.marmalade.stt.ui.onboarding.OnboardingState
import app.marmalade.stt.install.InstallState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withContext
import org.dicio.skill.skill.Permission
import org.stypox.dicio.iris.IrisAssistant
import org.stypox.dicio.io.input.InputEvent
import org.stypox.dicio.io.input.SttState
import org.stypox.dicio.util.checkPermissions
import org.stypox.dicio.util.getNonGrantedSecurePermissions

@Composable
internal fun label(de: String, en: String): String = if (LocalContext.current.resources.configuration.locales[0].language == "en") en else de

private val SetupRoutes = listOf("setup", SttRoutes.Onboarding, "tts/setup", "alarms", "weather", "setup/review")

/** One host graph, one bottom bar, original settings pages embedded as destinations. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IrisRoot(iris: IrisAssistant, incoming: Intent?, onConsumed: () -> Unit, vm: IrisViewModel = hiltViewModel()) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route ?: if (iris.prefs.unifiedSetupDone) "home" else "setup"
    var wizard by rememberSaveable { mutableStateOf(!iris.prefs.unifiedSetupDone) }
    val context = LocalContext.current
    val sttTotal = remember { OnboardingState.stepsFor(context.packageManager.hasSystemFeature("android.software.voice_recognizers")).size }
    var localStt by rememberSaveable { mutableIntStateOf(1) }
    var localTts by rememberSaveable { mutableIntStateOf(1) }
    var actualSttTotal by rememberSaveable { mutableIntStateOf(sttTotal) }
    var actualTtsTotal by rememberSaveable { mutableIntStateOf(app.marmalade.tts.ui.onboarding.OnboardingStep.entries.size) }
    val progress = SetupProgress(actualSttTotal, actualTtsTotal)
    val stage = SetupRoutes.indexOf(route).coerceAtLeast(0)
    val setupVisible = wizard && route in SetupRoutes
    val page = progress.position(stage, if (stage == 1) localStt else if (stage == 2) localTts else 1)
    val rootPage = route == "home" || route == "settings"
    val sharedToolbar = rootPage || setupVisible || route in listOf("assistant", "skills", "alarms", "weather", "setup/review", "setup", SttRoutes.Onboarding, "tts/setup")
    fun gotoStage(index: Int) { iris.prefs.setupStage = index; nav.navigate(SetupRoutes[index]) { launchSingleTop = true } }
    LaunchedEffect(incoming) {
        val intent = incoming ?: return@LaunchedEffect
        val reader = app.marmalade.tts.ui.ReaderRequest.of(
            intent.getStringExtra(app.marmalade.tts.MainActivity.EXTRA_READER_URL),
            intent.getStringExtra(app.marmalade.tts.MainActivity.EXTRA_READER_SHARED_TEXT))
        val requested = intent.getStringExtra("iris.route")
        val allowed = app.marmalade.stt.ui.IrisSttPages + app.marmalade.tts.ui.IrisTtsPages + listOf("home", "settings", "setup", "weather", "alarms")
        val ringingId = intent.getIntExtra("iris.alarm.id", -1)
        if (org.stypox.dicio.iris.alarm.DatedAlarms.fired(context, ringingId)) nav.navigate("alarm/ringing/$ringingId") { launchSingleTop = true }
        else if (reader != null) nav.navigate(TtsRoutes.reader(reader.url, reader.sharedText))
        else if (requested in allowed) nav.navigate(requested!!) { launchSingleTop = true }
        else if (intent.action == Intent.ACTION_ASSIST || intent.action == Intent.ACTION_VOICE_COMMAND) nav.navigate("home") { launchSingleTop = true }
        onConsumed()
    }
    Scaffold(
        topBar = {
            if (sharedToolbar) Column {
                TopAppBar(title = { Text(if (setupVisible) label("Einrichtung", "Setup") + " · $page/${progress.total}" else when (route) {
                    "home" -> "Iris"
                    "settings" -> label("Einstellungen", "Settings")
                    "skills" -> label("Fähigkeiten", "Capabilities")
                    "alarms" -> label("Wecker", "Alarms")
                    "weather" -> label("Wetterverbindung", "Weather connection")
                    else -> label("Assistent", "Assistant")
                }) }, navigationIcon = { if (!rootPage && nav.previousBackStackEntry != null) IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, label("Zurück", "Back")) } })
                if (setupVisible) {
                    LinearProgressIndicator(progress = { page.toFloat() / progress.total }, modifier = Modifier.fillMaxWidth())
                    Text(label("Noch ${progress.total - page} Seiten", "${progress.total - page} pages remaining"), Modifier.padding(horizontal = 20.dp, vertical = 4.dp), style = MaterialTheme.typography.labelMedium)
                }
            }
        },
        bottomBar = {
            if (rootPage) NavigationBar {
                NavigationBarItem(selected = route == "home", onClick = { nav.navigate("home") { popUpTo("home") { inclusive = true }; launchSingleTop = true } }, icon = { Icon(Icons.Default.Home, null) }, label = { Text(label("Sprechen", "Talk")) })
                NavigationBarItem(selected = route == "settings", onClick = { nav.navigate("settings") { launchSingleTop = true } }, icon = { Icon(Icons.Default.Settings, null) }, label = { Text(label("Einstellungen", "Settings")) })
            }
        }
    ) { padding ->
        NavHost(nav, startDestination = if (iris.prefs.unifiedSetupDone) "home" else "setup", modifier = Modifier.padding(padding)) {
            composable("alarm/ringing/{id}") { alarmEntry ->
                val id = alarmEntry.arguments?.getString("id")?.toIntOrNull() ?: -1
                RingingAlarm(id) { nav.navigate("home") { popUpTo(nav.graph.id) { inclusive = true } } }
            }
            composable("home") { VoiceChat(vm) }
            composable("settings") {
                val count = app.marmalade.stt.ui.IrisSttPages.size + app.marmalade.tts.ui.IrisTtsPages.size + 6
                SettingsMenu(count, onOpen = { nav.navigate(it) }, onSetup = { wizard = true; gotoStage(0) })
            }
            composable("assistant") { org.stypox.dicio.settings.MainSettingsScreen(navigateToSkillSettings = { nav.navigate("skills") }, viewModel = hiltViewModel(), embedded = true) }
            composable("skills") { org.stypox.dicio.settings.SkillSettingsScreen(viewModel = hiltViewModel()) }
            composable("personality") { IrisPersonalityScreen(iris, { nav.popBackStack() }, {}, showSpeechLinks = false) }
            composable("setup") { SetupWelcome(onContinue = { wizard = true; gotoStage(1) }, onTextOnly = { wizard = false; nav.navigate("home") }) }
            composable("alarms") { AlarmSettings(onNext = if (wizard) ({ gotoStage(4) }) else null) }
            composable("weather") { WeatherSettings(onNext = if (wizard) ({ gotoStage(5) }) else null) }
            composable("setup/review") {
                val active by vm.engines.activeEngine.collectAsStateWithLifecycle()
                val modelState by remember(active.id) { vm.installer.state(active.id) }.collectAsStateWithLifecycle()
                val ttsReady by vm.ttsReady.collectAsStateWithLifecycle()
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(label("Sprache testen", "Test speech"), style = MaterialTheme.typography.headlineSmall)
                    Text(label("STT-Modell: $modelState. Stimme eingerichtet: $ttsReady.", "STT model: $modelState. Voice setup: $ttsReady."))
                    Button(onClick = { vm.speech.speak(if (vm.context.locale.language == "en") "Hello. This is Iris." else "Hallo. Hier ist Iris.") }) { Text(label("Stimme anhören", "Test voice")) }
                    Button(enabled = modelState == InstallState.Installed && ttsReady, onClick = {
                        iris.prefs.unifiedSetupDone = true; wizard = false
                        nav.navigate("home") { popUpTo(nav.graph.id) { inclusive = true } }
                    }) { Text(label("Speichern und Sprachchat starten", "Save and open voice chat")) }
                    Text(label("Berechtigungen für Wecker und Wetter sind optional. Fehlende Freigaben oder Daten werden bei der jeweiligen Frage gemeldet.", "Alarm and weather permissions are optional. Missing permissions or data are reported when needed."))
                }
            }
            irisSttDestinations(nav, onSetupFinished = { if (wizard) gotoStage(2) else nav.popBackStack() }, onProgress = { index, total -> localStt = index; actualSttTotal = total })
            irisTtsDestinations(nav, onSetupFinished = { if (wizard) gotoStage(3) else nav.popBackStack() }, onProgress = { index, total -> localTts = index; actualTtsTotal = total })
        }
    }
}

@Composable
private fun SetupWelcome(onContinue: () -> Unit, onTextOnly: () -> Unit) {
    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(label("Deine Stimme. Deine Daten.", "Your voice. Your data."), style = MaterialTheme.typography.headlineMedium)
        Text(label("Ein Ablauf: Mikrofon und Sprachmodell für STT, Stimme für TTS, optionale Weckerfreigaben, Breezy-Weather-Verbindung und ein Testsatz. Kein LLM und kein dauerhaft lauschender Dienst.", "One flow: microphone and STT model, TTS voice, optional alarm permissions, Breezy Weather connection and a speech test. No LLM or always-listening service."))
        Button(onClick = onContinue, modifier = Modifier.fillMaxWidth()) { Text(label("Einrichten", "Set up")) }
        TextButton(onClick = onTextOnly) { Text(label("Zunächst mit Text testen", "Try text first")) }
    }
}

@Composable
private fun SettingsMenu(pageCount: Int, onOpen: (String) -> Unit, onSetup: () -> Unit) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text(label("8 Bereiche · $pageCount Seiten und Unterseiten", "8 sections · $pageCount pages and subpages"), style = MaterialTheme.typography.labelLarge) }
        val groups = listOf(
            Triple("assistant", "Sprache und Assistent", "Language and assistant"),
            Triple(SttRoutes.Settings, "Spracherkennung", "Speech recognition"),
            Triple(TtsRoutes.Settings, "Stimme und Sprachausgabe", "Voice and speech output"),
            Triple("skills", "Fähigkeiten und Berechtigungen", "Capabilities and permissions"),
            Triple("personality", "Persönlichkeit", "Personality"),
            Triple("alarms", "Wecker", "Alarms"), Triple("weather", "Wetter über Breezy Weather", "Weather via Breezy Weather"))
        itemsIndexed(groups) { _, (route, de, en) -> OutlinedCard(onClick = { onOpen(route) }, modifier = Modifier.fillMaxWidth()) { Text(label(de, en), Modifier.padding(18.dp)) } }
        item { OutlinedCard(onClick = onSetup, modifier = Modifier.fillMaxWidth()) { Text(label("Einrichtung erneut öffnen", "Reopen setup"), Modifier.padding(18.dp)) } }
        item { Text(label("Weitere Originalseiten bleiben eingebettet:", "Original pages remain embedded:"), style = MaterialTheme.typography.titleSmall) }
        val extras = listOf(SttRoutes.Engines to "STT · Modelle", SttRoutes.Dictate to "Diktat", TtsRoutes.Engines to "TTS · Modelle", TtsRoutes.Voices to "Stimmen", TtsRoutes.Aliases to "Stimmprofile", TtsRoutes.Effects to "Effekte", TtsRoutes.Speak to "Text vorlesen", SttRoutes.About to "Über / Datenschutz / Lizenzen")
        itemsIndexed(extras) { _, (route, title) -> TextButton(onClick = { onOpen(route) }) { Text(title) } }
    }
}

@Composable
private fun VoiceChat(vm: IrisViewModel) {
    val context = LocalContext.current
    val log by vm.evaluator.state.collectAsStateWithLifecycle()
    val mic by vm.input.uiState.collectAsStateWithLifecycle()
    val rows = log.interactions.flatMap { it.questionsAnswers }
    val scroll = rememberLazyListState()
    var text by rememberSaveable { mutableStateOf("") }
    var permissionMessage by remember { mutableStateOf("") }
    val microphone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) vm.input.onClick(vm.evaluator::processInputEvent) else permissionMessage = "Mikrofonzugriff fehlt. Du kannst weiter tippen."
    }
    val replies = remember { Channel<Boolean>(Channel.CONFLATED) }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result -> replies.trySend(result.values.all { it }) }
    DisposableEffect(vm.evaluator, permissions) {
        vm.evaluator.permissionRequester = { requested ->
            val secure = getNonGrantedSecurePermissions(context, requested.filterIsInstance<Permission.SecurePermission>())
            val normal = requested.filterIsInstance<Permission.NormalPermission>().map { it.id }.toTypedArray()
            if (secure.isNotEmpty()) false
            else if (checkPermissions(context, *normal)) true
            else { withContext(Dispatchers.Main) { permissions.launch(normal) }; replies.receive() }
        }
        onDispose { vm.evaluator.permissionRequester = { false } }
    }
    LaunchedEffect(rows.size, log.pendingQuestion?.userInput) { if (scroll.layoutInfo.totalItemsCount > 0) scroll.animateScrollToItem(scroll.layoutInfo.totalItemsCount - 1) }
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = scroll, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (rows.isEmpty()) item { Text(label("Frag Iris nach der Uhrzeit, einem Wecker oder dem Wetter für deine gespeicherten Orte.", "Ask Iris for the time, an alarm, or weather for your saved places."), style = MaterialTheme.typography.bodyLarge) }
            itemsIndexed(rows) { _, row ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.question?.let { ChatBubble(label("Du", "You"), it, true) }
                    ChatBubble("Iris", row.answer.getSpeechOutput(vm.context), false)
                    val original = (row.answer as? SpokenOutput)?.original ?: row.answer
                    if (original !is org.stypox.dicio.io.graphical.HeadlineSpeechSkillOutput) Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) { original.GraphicalOutput(vm.context) } }
                }
            }
            log.pendingQuestion?.let { pending -> item { ChatBubble(label("Du · live", "You · live"), pending.userInput, true) } }
        }
        if (permissionMessage.isNotBlank()) Text(permissionMessage, Modifier.padding(12.dp), color = MaterialTheme.colorScheme.error)
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(text, { text = it }, label = { Text(label("Nachricht", "Message")) }, modifier = Modifier.weight(1f), maxLines = 3)
            TextButton(enabled = text.isNotBlank(), onClick = { val message = text.trim(); text = ""; vm.evaluator.processInputEvent(InputEvent.Final(listOf(message to 1f))) }) { Text(label("Senden", "Send")) }
        }
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { vm.speech.stopSpeaking() }) { Text(label("Ausgabe stoppen", "Stop speech")) }
            FilledIconButton(onClick = {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) vm.input.onClick(vm.evaluator::processInputEvent)
                else microphone.launch(Manifest.permission.RECORD_AUDIO)
            }, modifier = Modifier.size(72.dp)) { Icon(Icons.Default.Mic, label("Mikrofon starten oder stoppen", "Start or stop microphone"), Modifier.size(32.dp)) }
            Text(when (mic) { SttState.Listening -> label("Hört zu", "Listening"); is SttState.Loading -> label("Lädt", "Loading"); else -> label("Sprechen", "Speak") }, Modifier.padding(12.dp))
        }
    }
}

@Composable
private fun ChatBubble(speaker: String, text: String, user: Boolean) {
    Card(colors = CardDefaults.cardColors(containerColor = if (user) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { Text(speaker, style = MaterialTheme.typography.labelMedium); Text(text, style = MaterialTheme.typography.bodyLarge) }
    }
}
