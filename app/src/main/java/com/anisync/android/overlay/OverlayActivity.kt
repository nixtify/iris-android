package com.anisync.android.overlay

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.iris.ui.motion.IrisMotion
import app.iris.ui.motion.ProvideMotionLevel
import app.iris.ui.preview.PanelMeasures
import app.iris.ui.preview.PreviewPanelSlot
import com.anisync.android.R
import com.anisync.android.data.AppSettings
import com.anisync.android.data.NavBarStyle
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.asPaddingValues
import com.anisync.android.presentation.home.ChatBubble
import com.anisync.android.presentation.home.ChatCardView
import com.anisync.android.presentation.home.FloatingComposer
import com.anisync.android.presentation.home.FloatingMicButton
import com.anisync.android.presentation.home.HomeViewModel
import com.anisync.android.presentation.home.Speaker
import com.anisync.android.presentation.util.LocalAppSettings
import com.anisync.android.ui.theme.AppTheme
import com.anisync.android.ui.theme.PresetPalettes
import com.anisync.android.ui.theme.ProvideDisplaySize
import com.anisync.android.ui.theme.resolveDarkTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import app.iris.assistant.AssistantInvocation

/**
 * The Iris overlay: slides up over the app you are in. A wide card with the conversation on top, below it the input pill
 * and the microphone button, both floating without a bar behind them. Tapping outside, or back, closes it. Opened by the
 * assistant gesture (see [IrisSession]) or from Settings.
 */
@AndroidEntryPoint
class OverlayActivity : ComponentActivity() {
    @Inject lateinit var appSettings: AppSettings
    private val invocation = MutableStateFlow(0L to false)

    override fun onStart() { super.onStart(); app.iris.lumo.IrisCloudForeground.start(this) }
    override fun onStop() { app.iris.lumo.IrisCloudForeground.stop(this); super.onStop() }

    private fun acceptIntent(intent: Intent) {
        val requested = if (intent.hasExtra(EXTRA_LISTEN)) intent.getBooleanExtra(EXTRA_LISTEN, false) else null
        invocation.value = (invocation.value.first + 1) to AssistantInvocation.listen(intent.action, requested)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        acceptIntent(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app.iris.log.IrisLog.i("Overlay", "opened action=${intent.action} listen=${intent.hasExtra(EXTRA_LISTEN)}")
        enableEdgeToEdge()
        // No dark strip behind the navigation bar, whichever navigation mode the phone uses.
        if (android.os.Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        acceptIntent(intent)
        setContent {
            val request by invocation.collectAsStateWithLifecycle()
            val themeMode by appSettings.themeMode.collectAsStateWithLifecycle()
            val amoled by appSettings.amoledEnabled.collectAsStateWithLifecycle()
            val paletteId by appSettings.selectedPaletteId.collectAsStateWithLifecycle()
            val customSeed by appSettings.customSeedColor.collectAsStateWithLifecycle()
            val paletteStyle by appSettings.paletteStyle.collectAsStateWithLifecycle()
            val typography by appSettings.typographyOverrides.collectAsStateWithLifecycle()
            val displaySize by appSettings.displaySize.collectAsStateWithLifecycle()
            val seed = remember(paletteId, customSeed) {
                when (paletteId) { "dynamic" -> null; "custom" -> customSeed; else -> PresetPalettes.findById(paletteId)?.seedColor }
            }
            ProvideDisplaySize(displaySize) {
                CompositionLocalProvider(LocalAppSettings provides appSettings) {
                    ProvideMotionLevel {
                        AppTheme(
                            darkTheme = themeMode.resolveDarkTheme(), dynamicColor = paletteId == "dynamic", amoled = amoled,
                            seedColor = seed, paletteStyle = paletteStyle, typographyOverrides = typography,
                        ) { OverlayScreen(listenOnOpen = request.second, invocationId = request.first, onClose = { finish() }) }
                    }
                }
            }
        }
    }

    companion object { const val EXTRA_LISTEN = "listen" }
}

@Composable
internal fun OverlayScreen(listenOnOpen: Boolean, invocationId: Long, onClose: () -> Unit, viewModel: HomeViewModel = hiltViewModel()) {
    val context = LocalContext.current
    com.anisync.android.presentation.home.PauseAssistantWhenHidden(viewModel)
    remember(context) {
        org.stypox.dicio.iris.lumo.LumoPreferences.initialize(context)
        org.stypox.dicio.iris.provider.IrisCloudPreferences.provider(context)
    }
    val cloudEnabled by org.stypox.dicio.iris.lumo.LumoPreferences.enabled.collectAsStateWithLifecycle()
    val provider by org.stypox.dicio.iris.provider.IrisCloudPreferences.provider.collectAsStateWithLifecycle()
    val research by org.stypox.dicio.iris.provider.IrisCloudPreferences.research.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        org.stypox.dicio.iris.lumo.LumoSession.configure {
            org.stypox.dicio.iris.lumo.LumoConfiguration(if (java.util.Locale.getDefault().language == "de") "de" else "en")
        }
    }
    val listening by viewModel.listening.collectAsStateWithLifecycle()
    val voiceSession by viewModel.voiceSession.collectAsStateWithLifecycle()
    val heard by viewModel.heard.collectAsStateWithLifecycle()
    val inConversation by viewModel.conversation.on.collectAsStateWithLifecycle()
    val muted by viewModel.conversation.muted.collectAsStateWithLifecycle()
    val held by viewModel.conversation.held.collectAsStateWithLifecycle()
    // muted, the screen may go dark as usual: nobody is talking to it, and leaving it ends the conversation
    app.iris.ui.conversation.KeepScreenOn(inConversation && !muted)
    val settings = LocalAppSettings.current
    val cloudChoicesEnabled by settings.clarificationClouds.collectAsStateWithLifecycle()
    val moves = IrisMotion.level.moves
    var controlsPx by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val controlsDp = with(androidx.compose.ui.platform.LocalDensity.current) { controlsPx.toDp() }
    // A shortcut or a card's manage button leads into the app itself; this window steps aside instead of stacking a page on top.
    LaunchedEffect(viewModel.appLink) {
        val link = viewModel.appLink ?: return@LaunchedEffect
        viewModel.appLink = null
        context.startActivity(com.anisync.android.MainActivity.open(context, link.kind, link.aiSettings))
        onClose()
    }
    val noModel = stringResource(R.string.home_mic_no_recognizer)
    val noSpeech = stringResource(R.string.home_mic_no_speech)
    val failed = stringResource(R.string.home_mic_failed)
    val onProblem: (HomeViewModel.ListenProblem) -> Unit = { p ->
        Toast.makeText(
            context,
            when (p) { HomeViewModel.ListenProblem.NoRecognizer -> noModel; HomeViewModel.ListenProblem.NoSpeech -> noSpeech; is HomeViewModel.ListenProblem.Failed -> failed },
            Toast.LENGTH_SHORT,
        ).show()
    }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (granted) viewModel.toggleListening(onProblem) }
    fun toggleMic() {
        if (androidx.core.content.ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) viewModel.toggleListening(onProblem)
        else micPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    val startConversation = app.iris.ui.conversation.rememberConversationStart({ viewModel.startConversation(onProblem) })

    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(invocationId) {
        shown = true
        if (listenOnOpen && !voiceSession) toggleMic()
    }

    BoxWithConstraints(
        Modifier.fillMaxSize().drawWithCache {
            val shadow = Brush.verticalGradient(
                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.12f), Color.Black.copy(alpha = 0.46f)),
                startY = size.height * 0.5f, endY = size.height,
            )
            onDrawBehind { drawRect(shadow) }
        }.navigationBarsPadding().imePadding(),
    ) {
        if (cloudEnabled && (provider == org.stypox.dicio.iris.provider.CloudProviderId.LUMO || research == org.stypox.dicio.iris.provider.CloudProviderId.LUMO)) {
            app.iris.lumo.LumoHost(showPage = false, modifier = Modifier.fillMaxSize())
        }
        // Native outside-tap layer covers the non-interactive website; only the bottom conversation takes input.
        Box(Modifier.matchParentSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClose() })
        // Leave the full control row free (68 dp button + 2 x 14 dp padding + 10 dp gap, with a little air). A taller history
        // squeezes the row, and the microphone button then gets less height than width and looks stretched.
        // The top is kept clear of the status bar and the camera cut-out, the bottom sits right above the controls.
        val topClear = androidx.compose.foundation.layout.WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding() + 8.dp
        val room = (maxHeight - 116.dp - topClear).coerceAtLeast(0.dp)
        var panelPx by remember { androidx.compose.runtime.mutableIntStateOf(0) }
        val historyHeight = (room - with(androidx.compose.ui.platform.LocalDensity.current) { panelPx.toDp() }).coerceAtLeast(0.dp)
        val ideas = if (cloudChoicesEnabled) viewModel.suggestions else emptyList()
        val asked by viewModel.preview.collectAsStateWithLifecycle()
        Column(
            // A tap beside something does not close the window. No clickable: it would make one thing of everything in it for TalkBack.
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 12.dp).pointerInput(Unit) { detectTapGestures { } },
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            AnimatedVisibility(
                visible = shown && viewModel.lines.isNotEmpty(),
                enter = if (moves) slideInVertically(IrisMotion.bouncySpring(0.8f, Spring.StiffnessMediumLow)) { it / 2 } else fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
                exit = if (moves) slideOutVertically { it / 2 } else fadeOut(MaterialTheme.motionScheme.defaultEffectsSpec()),
            ) {
                Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxWidth().heightIn(max = historyHeight)) {
                    app.iris.ui.ConversationList(viewModel.lines, androidx.compose.foundation.layout.PaddingValues(14.dp), card = { ChatCardView(it, viewModel) }, help = { com.anisync.android.presentation.home.WhatHelps(it, viewModel) })
                }
            }
            PreviewPanelSlot(
                asked.takeIf { shown && ideas.isEmpty() }, room, keyboard = WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0,
                onConfirm = viewModel::confirmQuestion, onCancel = viewModel::cancelQuestion,
                modifier = Modifier.onSizeChanged { panelPx = it.height }.padding(top = PanelMeasures.Gap),
            )
            // Controls slide up with a plain translation (without movement they fade in where they stand, before anything on them
            // turns). No fade while they slide: a fading layer is drawn into an offscreen buffer the size
            // of the row, which cut off the listening halo and the rotating mic button (and left a dark edge) while it ran.
            val controlsIn = remember { androidx.compose.animation.core.Animatable(0f) }
            val controlsSpring = IrisMotion.bouncySpring<Float>(0.75f, Spring.StiffnessMediumLow)
            LaunchedEffect(shown) { if (shown) controlsIn.animateTo(1f, controlsSpring) }
            // Vertical padding: the listening halo around the microphone reaches beyond the button.
            Row(
                // 24 dp: the rows is 68 + 48 = 116 dp tall, taller than the halo (112 dp), so even if some parent clips to the
                // row bounds the halo stays whole. The offset keeps the bar where it was with 14 dp.
                Modifier.onSizeChanged { controlsPx = it.height }.padding(vertical = 24.dp).offset(y = 10.dp).graphicsLayer {
                    if (moves) translationY = (1f - controlsIn.value) * (size.height + 160.dp.toPx()) else alpha = controlsIn.value
                },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FloatingComposer(
                    text = if (voiceSession) heard else viewModel.draft,
                    voiceActive = voiceSession,
                    voiceReady = listening,
                    onSendNow = viewModel::sendNow,
                    inConversation = inConversation,
                    muted = muted,
                    held = held,
                    onStartConversation = startConversation.takeIf { !viewModel.working },
                    onEndConversation = viewModel::endConversation,
                    onTextChange = { viewModel.draft = it },
                    onSend = { viewModel.send(viewModel.draft) },
                    onStop = viewModel::stop.takeIf { viewModel.stoppable },
                    style = NavBarStyle.FLOATING, cornerRadius = 28f,
                    modifier = Modifier.weight(1f),
                )
                com.anisync.android.presentation.home.ShortcutMic(listening = listening, muted = muted, onClick = ::toggleMic, onShortcut = viewModel::openShortcut, onMenuOpen = viewModel::pauseInteraction)
            }
        }
        com.anisync.android.presentation.home.ClarifyCloud(
            suggestions = ideas,
            onPick = viewModel::chooseSuggestion, onDismiss = viewModel::dismissSuggestions,
            modifier = Modifier.align(Alignment.BottomStart).zIndex(3f).padding(bottom = (controlsDp - 32.dp).coerceAtLeast(0.dp)),
        )

    }
}
