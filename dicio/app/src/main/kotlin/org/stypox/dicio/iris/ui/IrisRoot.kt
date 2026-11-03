package org.stypox.dicio.iris.ui

import org.stypox.dicio.iris.lumo.*
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.background

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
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

private val SetupRoutes = listOf("setup", "iris/stt-setup", "tts/setup", "setup/review")

/** One host graph, one bottom bar, original settings pages embedded as destinations. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IrisRoot(iris: IrisAssistant, incoming: Intent?, onConsumed: () -> Unit, vm: IrisViewModel = hiltViewModel()) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route ?: if (iris.prefs.unifiedSetupDone) "home" else "setup"
    var wizard by rememberSaveable { mutableStateOf(!iris.prefs.unifiedSetupDone) }
    val context = LocalContext.current
    remember(context) { LumoPreferences.initialize(context) }
    val cloudEnabled by LumoPreferences.enabled.collectAsStateWithLifecycle()
    DisposableEffect(vm) { LumoSession.configure { vm.evaluator.lumoConfiguration() }; onDispose { LumoSession.configure(null) } }
    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val sttTotal = 2
    var localStt by rememberSaveable { mutableIntStateOf(1) }
    var localTts by rememberSaveable { mutableIntStateOf(1) }
    var actualSttTotal by rememberSaveable { mutableIntStateOf(sttTotal) }
    var actualTtsTotal by rememberSaveable { mutableIntStateOf(app.marmalade.tts.ui.onboarding.IrisTtsSetupSteps.size) }
    val progress = SetupProgress(actualSttTotal, actualTtsTotal)
    val stage = SetupRoutes.indexOf(route).coerceAtLeast(0)
    val setupVisible = wizard && route in SetupRoutes
    val page = progress.position(stage, if (stage == 1) localStt else if (stage == 2) localTts else 1)
    val rootPage = route == "home" || route == "settings"
    val sharedToolbar = rootPage || setupVisible || route in listOf("assistant", "skills", "alarms", "weather", "setup/review", "setup", "iris/stt-setup", "tts/setup", "iris/stt-settings", "iris/tts-settings", "about", "test-tools", "custom-actions", "lumo", "lumo-web", SttRoutes.Settings, TtsRoutes.Settings)
    fun gotoStage(index: Int) { iris.prefs.setupStage = index; nav.navigate(SetupRoutes[index]) { launchSingleTop = true } }
    fun openRoot(destination: String) {
        wizard = false
        nav.navigate(destination) { popUpTo(nav.graph.id); launchSingleTop = true }
    }
    BackHandler(enabled = route == "settings") { openRoot("home") }
    BackHandler(enabled = route == "lumo-web") { if (!LumoSession.goBack()) nav.popBackStack() }
    LaunchedEffect(route, wizard) {
        if (wizard && stage > 0) iris.prefs.setupStage = stage
    }
    LaunchedEffect(incoming) {
        val intent = incoming ?: return@LaunchedEffect
        val reader = app.marmalade.tts.ui.ReaderRequest.of(
            intent.getStringExtra(app.marmalade.tts.MainActivity.EXTRA_READER_URL),
            intent.getStringExtra(app.marmalade.tts.MainActivity.EXTRA_READER_SHARED_TEXT))
        val requested = when (val incomingRoute = intent.getStringExtra("iris.route")) {
            SttRoutes.Onboarding -> "iris/stt-setup"
            SttRoutes.Settings -> "iris/stt-settings"
            TtsRoutes.Settings -> "iris/tts-settings"
            else -> incomingRoute
        }
        val allowed = app.marmalade.stt.ui.IrisSttPages + app.marmalade.tts.ui.IrisTtsPages + listOf("home", "settings", "setup", "weather", "alarms", "iris/stt-setup", "iris/stt-settings", "iris/tts-settings")
        val ringingId = intent.getIntExtra("iris.alarm.id", -1)
        if (org.stypox.dicio.iris.alarm.DatedAlarms.fired(context, ringingId)) nav.navigate("alarm/ringing/$ringingId") { launchSingleTop = true }
        else if (reader != null) nav.navigate(TtsRoutes.reader(reader.url, reader.sharedText))
        else if (requested == "home" || requested == "settings") openRoot(requested)
        else if (requested in allowed) nav.navigate(requested!!) { launchSingleTop = true }
        else if (intent.action == Intent.ACTION_ASSIST || intent.action == Intent.ACTION_VOICE_COMMAND) openRoot("home")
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
                    "iris/stt-setup" -> label("Spracherkennung einrichten", "Set up speech recognition")
                    "tts/setup" -> label("Stimme einrichten", "Set up a voice")
                    "iris/stt-settings" -> label("Spracherkennung", "Speech recognition")
                    "iris/tts-settings" -> label("Stimme und Sprachausgabe", "Voice and speech output")
                    "about" -> label("Über Iris", "About Iris")
                    "lumo", "lumo-web" -> label("KI / Lumo", "AI / Lumo")
                    "custom-actions" -> label("Eigene Aktionen", "My actions")
                    "test-tools" -> label("Testwerkzeuge", "Test tools")
                    else -> label("Sprache und Design", "Language and appearance")
                }) }, navigationIcon = { if (!rootPage && nav.previousBackStackEntry != null) IconButton(onClick = { backDispatcher?.onBackPressed() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, label("Zurück", "Back")) } }, actions = { if (route == "lumo-web") IconButton(onClick = { openRoot("home") }) { Icon(Icons.Default.Home, label("Zum Iris-Sprachchat", "Return to Iris chat")) } })
                if (setupVisible) {
                    LinearProgressIndicator(progress = { page.toFloat() / progress.total }, modifier = Modifier.fillMaxWidth())
                    Text(label("Noch ${progress.total - page} Seiten", "${progress.total - page} pages remaining"), Modifier.padding(horizontal = 20.dp, vertical = 4.dp), style = MaterialTheme.typography.labelMedium)
                }
            }
        },
        bottomBar = {
            if (rootPage) NavigationBar {
                NavigationBarItem(selected = route == "home", onClick = { if (route != "home") openRoot("home") }, icon = { Icon(Icons.Default.Home, null) }, label = { Text(label("Sprechen", "Talk")) })
                NavigationBarItem(selected = route == "settings", onClick = { if (route != "settings") openRoot("settings") }, icon = { Icon(Icons.Default.Settings, null) }, label = { Text(label("Einstellungen", "Settings")) })
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).clipToBounds()) {
        NavHost(nav, startDestination = if (iris.prefs.unifiedSetupDone) "home" else "setup", modifier = Modifier.fillMaxSize().zIndex(if (route == "lumo-web") -1f else 1f).background(MaterialTheme.colorScheme.background)) {
            composable("alarm/ringing/{id}") { alarmEntry ->
                val id = alarmEntry.arguments?.getString("id")?.toIntOrNull() ?: -1
                RingingAlarm(id) { nav.navigate("home") { popUpTo(nav.graph.id) { inclusive = true } } }
            }
            composable("home") { VoiceChat(vm, onLumo = { LumoSession.cancel(); nav.navigate("lumo") }) }
            composable("lumo") { IrisLumoSettings(onConnect = { LumoSession.cancel(); nav.navigate("lumo-web") }, onLogin = { LumoSession.openLogin(); nav.navigate("lumo-web") }) }
            composable("lumo-web") { }
            composable("settings") {
                SettingsMenu( onOpen = { nav.navigate(it) }, onSetup = { wizard = true; if (iris.prefs.unifiedSetupDone) iris.prefs.setupStage = 0; nav.navigate("setup") { launchSingleTop = true } })
            }
            composable("assistant") { org.stypox.dicio.settings.MainSettingsScreen(navigateToSkillSettings = { nav.navigate("skills") }, viewModel = hiltViewModel(), embedded = true, appearanceContent = { IrisAppearanceSettings() }) }
            composable("iris/stt-setup") { IrisSttSetup(vm,
                onFinished = { if (wizard) gotoStage(2) else nav.popBackStack() },
                onProgress = { index, total -> localStt = index; actualSttTotal = total },
                onOpenLicense = { nav.navigate(SttRoutes.licenseText(it)) }) }
            composable("iris/stt-settings") { IrisRecognitionSettings(onModels = { nav.navigate(SttRoutes.Engines) }) }
            composable("iris/tts-settings") { IrisOutputSettings(
                onVoices = { nav.navigate(TtsRoutes.Voices) }, onModels = { nav.navigate(TtsRoutes.Engines) },
                onPerformance = { nav.navigate(TtsRoutes.AdvancedSettings) }) }
            composable("about") { IrisInfoSettings(onSttLicenses = { nav.navigate(SttRoutes.Licenses) }, onTtsLicenses = { nav.navigate(TtsRoutes.Licenses) }) }
            composable("custom-actions") { IrisUserActions() }
            composable("test-tools") { Column(Modifier.fillMaxSize().verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                app.marmalade.stt.ui.screen.IrisSttDeveloperSettings(onOpenBenchmark = { nav.navigate(SttRoutes.Benchmark) })
                TextButton(onClick = { nav.navigate(TtsRoutes.Benchmark) }) { Text(label("TTS-Benchmark", "TTS benchmark")) }
            } }
            composable("skills") { org.stypox.dicio.settings.SkillSettingsScreen(viewModel = hiltViewModel()) }
            composable("personality") { IrisPersonalityScreen(iris, { nav.popBackStack() }, {}, showSpeechLinks = false) }
            composable("setup") { SetupWelcome(resumable = iris.prefs.setupStage > 0, onContinue = { wizard = true; gotoStage(iris.prefs.setupStage.coerceAtLeast(1)) }, onTextOnly = { openRoot("home") }) }
            composable("alarms") { AlarmSettings() }
            composable("weather") { WeatherSettings() }
            composable("setup/review") {
                val active by vm.engines.activeEngine.collectAsStateWithLifecycle()
                val modelState by remember(active.id) { vm.installer.state(active.id) }.collectAsStateWithLifecycle()
                val ttsReady by vm.ttsReady.collectAsStateWithLifecycle()
                LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    item { Text(label("Sprache testen", "Test speech"), style = MaterialTheme.typography.headlineSmall) }
                    item { Text(label("Spracherkennung: ", "Speech recognition: ") + installStateLabel(modelState)) }
                    item { Text(if (ttsReady) label("Stimm-Einrichtung abgeschlossen", "Voice setup completed") else label("Bitte zuerst eine Stimme einrichten", "Please set up a voice first")) }
                    item { OutlinedButton(onClick = { nav.navigate(SttRoutes.Engines) }) { Text(label("STT-Modell auswählen", "Choose STT model")) } }
                    item { OutlinedButton(onClick = { nav.navigate(TtsRoutes.Voices) }) { Text(label("Stimme auswählen", "Choose voice")) } }
                    item { Button(enabled = ttsReady, onClick = { vm.speech.speak(if (vm.context.locale.language == "en") "Hello. This is Iris." else "Hallo. Hier ist Iris.") }) { Text(label("Stimme anhören", "Test voice")) } }
                    item { Button(enabled = modelState == InstallState.Installed && ttsReady, onClick = {
                        iris.prefs.unifiedSetupDone = true; wizard = false
                        openRoot("home")
                    }) { Text(label("Speichern und Sprachchat starten", "Save and open voice chat")) } }
                    item { Text(label("Berechtigungen für Wecker und Wetter sind optional. Fehlende Freigaben oder Daten werden bei der jeweiligen Frage gemeldet.", "Alarm and weather permissions are optional. Missing permissions or data are reported when needed.")) }
                }
            }
            irisSttDestinations(nav, onOpenSetup = { nav.navigate("iris/stt-setup") { launchSingleTop = true } },
                settingsContent = { IrisRecognitionSettings(onModels = { nav.navigate(SttRoutes.Engines) }) })
            irisTtsDestinations(nav, onSetupFinished = { if (wizard) gotoStage(3) else nav.popBackStack() }, onProgress = { index, total -> localTts = index; actualTtsTotal = total },
                settingsContent = { IrisOutputSettings(onVoices = { nav.navigate(TtsRoutes.Voices) },
                    onModels = { nav.navigate(TtsRoutes.Engines) }, onPerformance = { nav.navigate(TtsRoutes.AdvancedSettings) }) })
        }
        if (cloudEnabled) IrisLumoHost(showPage = route == "lumo-web", modifier = Modifier.fillMaxSize().zIndex(0f))
        }
    }
}

@Composable
private fun SetupWelcome(resumable: Boolean, onContinue: () -> Unit, onTextOnly: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(label("Deine Stimme. Deine Daten.", "Your voice. Your data."), style = MaterialTheme.typography.headlineMedium)
        Text(label("Ein Ablauf: Mikrofon und Sprachmodell für STT, Stimme für TTS und ein Testsatz. Wecker und Wetter kannst du später nach Bedarf freigeben. Lumo kannst du später optional aktivieren. Kein dauerhaft lauschender Dienst.", "One flow: microphone and STT model, TTS voice and a speech test. Set up alarms and weather later when needed. Enable Lumo separately if wanted. No always-listening service."))
        Button(onClick = onContinue, modifier = Modifier.fillMaxWidth()) { Text(if (resumable) label("Einrichtung fortsetzen", "Continue setup") else label("Einrichten", "Set up")) }
        TextButton(onClick = onTextOnly) { Text(label("Zunächst mit Text testen", "Try text first")) }
    }
}

@Composable
private fun SettingsMenu(onOpen: (String) -> Unit, onSetup: () -> Unit) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text(label("10 Bereiche · Iris-Einstellungen", "10 sections · Iris settings"), style = MaterialTheme.typography.labelLarge) }
        val groups = listOf(
            Triple("assistant", "Sprache und Design", "Language and appearance"),
            Triple("iris/stt-settings", "Spracherkennung", "Speech recognition"),
            Triple("iris/tts-settings", "Stimme und Sprachausgabe", "Voice and speech output"),
            Triple("skills", "Fähigkeiten und Berechtigungen", "Capabilities and permissions"),
            Triple("lumo", "KI / Lumo · optional", "AI / Lumo · optional"),
            Triple("personality", "Persönlichkeit", "Personality"),
            Triple("custom-actions", "Eigene Aktionen", "My actions"),
            Triple("alarms", "Wecker", "Alarms"), Triple("weather", "Wetter über Breezy Weather", "Weather via Breezy Weather"),
            Triple("about", "Über Iris und Lizenzen", "About Iris and licenses"))
        itemsIndexed(groups) { _, (route, de, en) -> OutlinedCard(onClick = { onOpen(route) }, modifier = Modifier.fillMaxWidth()) { Text(label(de, en), Modifier.padding(18.dp)) } }
        item { TextButton(onClick = onSetup) { Text(label("Einrichtung erneut öffnen", "Reopen setup")) } }
        if (org.stypox.dicio.BuildConfig.DEBUG) item { TextButton(onClick = { onOpen("test-tools") }) { Text(label("Testwerkzeuge", "Test tools")) } }
    }
}

@Composable
private fun VoiceChat(vm: IrisViewModel, onLumo: () -> Unit) {
    val context = LocalContext.current
    val log by vm.evaluator.state.collectAsStateWithLifecycle()
    val mic by vm.input.uiState.collectAsStateWithLifecycle()
    val speech by vm.speech.phase.collectAsStateWithLifecycle()
    val music by org.stypox.dicio.iris.music.MusicRecognition.phase.collectAsStateWithLifecycle()
    val lumo by LumoSession.phase.collectAsStateWithLifecycle()
    val lumoSeconds by LumoSession.elapsedSeconds.collectAsStateWithLifecycle()
    val lumoContext by LumoSession.conversationInfo.collectAsStateWithLifecycle()
    val cloudEnabled by LumoPreferences.enabled.collectAsStateWithLifecycle()
    val rows = log.interactions.flatMap { it.questionsAnswers }
    val scroll = rememberLazyListState()
    var text by rememberSaveable { mutableStateOf("") }
    var permissionMessage by remember { mutableStateOf("") }
    val denied = label("Mikrofonzugriff fehlt. Du kannst weiter tippen.", "Microphone access is missing. You can keep typing.")
    val transcribing = mic == SttState.Listening || mic is SttState.Loading
    val musicActive = music != org.stypox.dicio.iris.music.MusicPhase.IDLE
    val activeMic = transcribing || musicActive
    val evaluating = log.pendingQuestion != null && !activeMic
    val microphone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) { permissionMessage = ""; vm.input.onClick(vm.evaluator::processInputEvent) } else permissionMessage = denied
    }
    val replies = remember { Channel<Boolean>(Channel.CONFLATED) }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result -> replies.trySend(result.isNotEmpty() && result.values.all { it }) }
    DisposableEffect(vm.evaluator, permissions) {
        vm.evaluator.permissionRequester = { requested ->
            val secure = getNonGrantedSecurePermissions(context, requested.filterIsInstance<Permission.SecurePermission>())
            val normal = requested.filterIsInstance<Permission.NormalPermission>().map { it.id }.toTypedArray()
            if (secure.isNotEmpty()) false
            else if (checkPermissions(context, *normal)) true
            else { withContext(Dispatchers.Main) { permissions.launch(normal) }; replies.receive() }
        }
        onDispose { vm.evaluator.permissionRequester = { false }; replies.trySend(false) }
    }
    LaunchedEffect(rows.size, log.pendingQuestion?.userInput) {
        val count = rows.size + (if (cloudEnabled) 1 else 0) + (if (rows.isEmpty()) 1 else 0) + (if (log.pendingQuestion != null) 1 else 0)
        if (count > 0) scroll.animateScrollToItem(count - 1)
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = scroll, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (cloudEnabled) item { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(if (lumoContext.limited) label("Lumo · Limit erreicht", "Lumo · usage limit reached") else "Lumo · Cloud", style = MaterialTheme.typography.labelMedium)
                TextButton(onClick = onLumo) { Text(label("Verbindung", "Connection")) }
            } }
            if (rows.isEmpty()) item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(label("Womit kann ich helfen?", "How can I help?"), style = MaterialTheme.typography.headlineSmall)
                    Text(label("Tippe auf das Mikrofon oder schreibe eine Nachricht.", "Tap the microphone or write a message."))
                }
            }
            itemsIndexed(rows) { _, row ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.question?.let { ChatBubble(label("Du", "You"), it, true) }
                    val spoken = row.answer.getSpeechOutput(vm.context)
                    if (spoken.isNotBlank()) ChatBubble("Iris", spoken, false)
                    val original = (row.answer as? SpokenOutput)?.original ?: row.answer
                    if (original is org.stypox.dicio.iris.music.MusicResultOutput || original !is org.stypox.dicio.io.graphical.HeadlineSpeechSkillOutput) Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) { original.GraphicalOutput(vm.context) } }
                }
            }
            log.pendingQuestion?.let { pending -> item { ChatBubble(if (transcribing) label("Du · live", "You · live") else label("Du", "You"), pending.userInput, true) } }
        }
        if (permissionMessage.isNotBlank()) Text(permissionMessage, Modifier.padding(12.dp), color = MaterialTheme.colorScheme.error)
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(text, { text = it }, label = { Text(label("Nachricht", "Message")) }, modifier = Modifier.weight(1f), maxLines = 3)
            TextButton(enabled = text.isNotBlank() && !evaluating, onClick = { val message = text.trim(); text = ""; vm.evaluator.processInputEvent(InputEvent.Final(listOf(message to 1f))) }) { Text(label("Senden", "Send")) }
        }
        Column(Modifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                FilledIconButton(onClick = {
                    if (lumo != LumoPhase.IDLE) LumoSession.cancelForNewInput()
                    if (musicActive) org.stypox.dicio.iris.music.MusicRecognition.cancel()
                    else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) { permissionMessage = ""; vm.input.onClick(vm.evaluator::processInputEvent) }
                    else microphone.launch(Manifest.permission.RECORD_AUDIO)
                }, modifier = Modifier.size(72.dp)) { Icon(if (activeMic) Icons.Default.Stop else Icons.Default.Mic, if (activeMic) label("Aufnahme beenden", "Stop recording") else label("Mikrofon starten", "Start microphone"), Modifier.size(32.dp)) }
                if (lumo != LumoPhase.IDLE) TextButton(onClick = { LumoSession.cancel() }) { Text(label("Anfrage stoppen", "Stop request")) }
                if (speech != org.stypox.dicio.iris.speech.SpeechPhase.IDLE) TextButton(onClick = { vm.speech.stopSpeaking() }) { Text(label("Antwort stoppen", "Stop reply")) }
            }
            Text(when {
                mic == SttState.Listening -> label("Hört zu · erneut tippen zum Beenden", "Listening · tap again to stop")
                mic is SttState.Loading -> label("Spracherkennung wird vorbereitet", "Preparing speech recognition")
                music == org.stypox.dicio.iris.music.MusicPhase.RECORDING -> label("Hört Musik · tippen zum Abbrechen", "Listening to music · tap to cancel")
                music == org.stypox.dicio.iris.music.MusicPhase.FINGERPRINT -> label("Berechnet den Musik-Fingerabdruck", "Computing music fingerprint")
                music == org.stypox.dicio.iris.music.MusicPhase.NETWORK -> label("Fragt Shazam", "Requesting Shazam")
                lumoContext.preparing -> label("Lumo wird vorbereitet", "Preparing Lumo")
                lumo == LumoPhase.PREPARING -> label("Verbindet mit Lumo · ${lumoSeconds}s", "Connecting to Lumo · ${lumoSeconds}s")
                lumo == LumoPhase.WAITING -> label("Wartet auf Lumo · ${lumoSeconds}s", "Waiting for Lumo · ${lumoSeconds}s")
                evaluating -> label("Anfrage wird verarbeitet", "Processing request")
                speech == org.stypox.dicio.iris.speech.SpeechPhase.SPEAKING -> label("Iris spricht", "Iris is speaking")
                speech == org.stypox.dicio.iris.speech.SpeechPhase.PREPARING -> label("Sprachausgabe wird vorbereitet", "Preparing speech output")
                else -> label("Tippen und sprechen", "Tap and speak")
            }, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun ChatBubble(speaker: String, text: String, user: Boolean) {
    Card(colors = CardDefaults.cardColors(containerColor = if (user) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { Text(speaker, style = MaterialTheme.typography.labelMedium); Text(text, style = MaterialTheme.typography.bodyLarge) }
    }
}

@Composable
private fun installStateLabel(state: InstallState): String = when (state) {
    InstallState.Installed -> label("Modell bereit", "Model ready")
    InstallState.NotInstalled -> label("Kein Modell installiert", "No model installed")
    is InstallState.Downloading -> label("Download läuft", "Downloading")
    is InstallState.Paused -> label("Download pausiert", "Download paused")
    is InstallState.Failed -> label("Download fehlgeschlagen", "Download failed")
    is InstallState.Corrupt -> label("Modelldateien müssen geprüft werden", "Model files need attention")
}
