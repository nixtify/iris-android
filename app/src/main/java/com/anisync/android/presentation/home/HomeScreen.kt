package com.anisync.android.presentation.home

import androidx.compose.animation.core.Animatable
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.gestures.scrollBy
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anisync.android.R
import com.anisync.android.presentation.components.CollapsingTopBarScaffold
import com.anisync.android.presentation.components.RoundedIconButton
import com.anisync.android.presentation.components.alert.LocalToastManager
import com.anisync.android.presentation.components.alert.ToastType
import com.anisync.android.presentation.util.LocalAppSettings
import com.anisync.android.presentation.util.rememberHapticFeedback


/**
 * Home: the voice assistant.
 *
 * The shell is AniSync's (collapsing top bar, theme, motion). The conversation floats: the message
 * list scrolls underneath a floating field on the left and a floating microphone on the right, and
 * a fade at the bottom lets the text disappear behind them.
 *
 * Nothing here pretends to be connected. Typing adds your line and a clearly labelled system line
 * that the assistant is not connected in this build; the microphone says the same.
 */
@Composable
fun HomeScreen(
    onOpenSettings: () -> Unit,
    onOpenSpeechSettings: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel(),
) {
    PauseAssistantWhenHidden(viewModel)
    val settings = LocalAppSettings.current
    val navStyle = com.anisync.android.data.NavBarStyle.FLOATING
    val cornerRadius = 28f
    val toasts = LocalToastManager.current
    val haptic = rememberHapticFeedback()
    val noModelMsg = stringResource(R.string.home_mic_no_model)
    val noSpeechMsg = stringResource(R.string.home_mic_no_speech)
    val noPermissionMsg = stringResource(R.string.home_mic_no_permission)
    val failedMsg = stringResource(R.string.home_mic_failed)
    val context = androidx.compose.ui.platform.LocalContext.current
    val listening by viewModel.listening.collectAsStateWithLifecycle()
    val onProblem: (HomeViewModel.ListenProblem) -> Unit = { problem ->
        when (problem) {
            HomeViewModel.ListenProblem.NoModel -> {
                toasts.showToast(ToastType.INFO, message = noModelMsg)
                onOpenSpeechSettings()
            }
            HomeViewModel.ListenProblem.NoSpeech -> toasts.showToast(ToastType.INFO, message = noSpeechMsg)
            is HomeViewModel.ListenProblem.Failed -> {
                app.iris.log.IrisLog.w("Speech", "listen failed: ${problem.message}")
                toasts.showToast(ToastType.ERROR, message = failedMsg)
            }
        }
    }
    val micPermission = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.toggleListening(onProblem)
        else toasts.showToast(ToastType.ERROR, message = noPermissionMsg)
    }

    val lines = viewModel.lines
    val heard by viewModel.heard.collectAsStateWithLifecycle()
    val voiceSession by viewModel.voiceSession.collectAsStateWithLifecycle()
    val glance by viewModel.glance.collectAsStateWithLifecycle()
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) { viewModel.refreshGlance(); viewModel.replanLocalEntries() }
    val draft = viewModel.draft
    val greeting = remember {
        val lang = if (java.util.Locale.getDefault().language == "de") "de" else "en"
        org.stypox.dicio.iris.agent.PersonaDefaults.pack(lang)
            .render(org.stypox.dicio.iris.agent.Situation.SMALLTALK_GREETING, emptyMap())
            ?: if (lang == "de") "Hallo, ich bin Iris." else "Hello, I am Iris."
    }
    LaunchedEffect(Unit) { viewModel.ensureWelcome(greeting) }
    val ideasEnabled = viewModel.ideasEnabled
    val showIdeas = ideasEnabled && !voiceSession && !viewModel.awaitingAnswer && lines.lastOrNull()?.text != "…"
    if (viewModel.localLibraryOpen) LocalLibrarySheet(initialKind = viewModel.localLibraryKind, onDismiss = { viewModel.localLibraryOpen = false })
    val density = androidx.compose.ui.platform.LocalDensity.current
    // Measured height of the floating controls (incl. keyboard): the list keeps its end clear of it.
    var controlsPx by remember { mutableStateOf(0) }
    val controlsDp = with(density) { controlsPx.toDp() }
    var thoughtsPx by remember { mutableStateOf(0) }
    val thoughtsDp = if (showIdeas) with(density) { thoughtsPx.toDp() } else 0.dp
    val listState = rememberLazyListState()

    // The bar's bottom inset (navigation bar or, with the keyboard, the keyboard), spring-animated.
    val navInset = androidx.compose.foundation.layout.WindowInsets.Companion.navigationBars
        .asPaddingValues().calculateBottomPadding()
    val barInset = floatingBottomInsetWithKeyboard()
    val extraDp = (barInset - navInset).coerceAtLeast(0.dp)
    val extraPx = with(density) { extraDp.toPx() }
    val imeVisible = androidx.compose.foundation.layout.WindowInsets.Companion.ime.getBottom(density) > 0

    // The conversation only follows the keyboard when it was scrolled to its end when the keyboard
    // opened. Otherwise (top, middle, short content) nothing about the list changes: the keyboard
    // simply covers part of it, like in any chat app.
    var following by remember { mutableStateOf(true) }
    LaunchedEffect(imeVisible) {
        following = if (imeVisible) !listState.canScrollForward else true
    }
    // Extra end padding only while following, and a matching scroll so the newest line rides up.
    val listPad = (if (following) controlsDp else controlsDp - extraDp) + thoughtsDp
    LaunchedEffect(Unit) {
        var last = 0f
        snapshotFlow { extraPx }.collect { now ->
            val d = now - last
            last = now
            if (following && d != 0f) listState.scrollBy(d)
        }
    }

    // Floating controls enter one after the other with a springy overshoot.
    // Plain graphicsLayer transforms (no AnimatedVisibility): nothing clips the overshoot or the
    // shadow, so the bar no longer slides "under an invisible edge" while it settles.
    val bounceOn by LocalAppSettings.current.bouncyAnimations.collectAsStateWithLifecycle()
    val bounce = { d: Float -> if (bounceOn) d else 1f }
    val composerIn = remember { Animatable(0f) }
    val micIn = remember { Animatable(0f) }
    // Plays every time the screen is resumed (first start, back from Settings, app reopened, and also after a
    // short trip to the home screen or app switcher that only paused the activity):
    // hidden again whenever it stops being resumed, replayed on the next resume.
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
            try {
                composerIn.snapTo(0f)
                micIn.snapTo(0f)
                launch { composerIn.animateTo(1f, spring(bounce(0.62f), Spring.StiffnessMedium)) }
                delay(110)
                micIn.animateTo(1f, spring(bounce(0.58f), Spring.StiffnessMedium))
                // Stay here until the screen stops being resumed, so the reset below runs only then.
                kotlinx.coroutines.awaitCancellation()
            } finally {
                kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                    composerIn.snapTo(0f)
                    micIn.snapTo(0f)
                }
            }
        }
    }

    // Newest line sits at index 0 (reverse layout), so the list rides up with the keyboard frame by
    // frame instead of jumping; only a new line needs a scroll.
    LaunchedEffect(lines.size, lines.lastOrNull()?.id) {
        if (lines.isNotEmpty()) listState.animateScrollToItem((listState.layoutInfo.totalItemsCount - 1).coerceAtLeast(lines.lastIndex))
    }

    val send = {
        val text = viewModel.draft.trim()
        if (text.isNotEmpty()) {
            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
            app.iris.log.IrisLog.d("Home", "send chars=${text.length}")
            viewModel.send(text)
        }
    }

    CollapsingTopBarScaffold(
        title = stringResource(R.string.app_name),
        onBackClick = null,
        modifier = modifier.background(MaterialTheme.colorScheme.background),
        containerColor = Color.Transparent,
        scrolledContainerColor = Color.Transparent,
        scrollableState = listState,
        pinnedTitle = true,
        actions = {
            IconButton(onClick = { viewModel.localLibraryOpen = true }) {
                Icon(Icons.Outlined.Checklist, stringResource(R.string.local_library))
            }
            IconButton(onClick = { viewModel.showIdeas(!ideasEnabled) }) {
                Icon(Icons.Outlined.AutoAwesome, stringResource(if (ideasEnabled) R.string.local_hide_suggestions else R.string.local_show_suggestions),
                    tint = if (ideasEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onOpenSettings) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = stringResource(R.string.settings),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
        },
    ) { topContentPadding ->
        Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = topContentPadding + 8.dp,
                    start = 16.dp,
                    end = 16.dp,
                    // Room for the floating controls, so the last line can scroll clear of them.
                    bottom = listPad + 24.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                glance?.takeIf { it.weather != null || it.events != null || it.nextAlarm != null }?.let { g -> item(key = "glance") { com.anisync.android.presentation.home.cards.GlanceCard(g, Modifier.animateItem()) } }
                items(lines, key = { it.id }) { line -> ConversationItem(line, viewModel, Modifier.animateItem()) }
            }

            // Text fades out behind the controls instead of being cut off by them.
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(controlsDp + 40.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, MaterialTheme.colorScheme.background)
                        )
                    )
            )

            // Fade that starts behind the title and settings icon (both are drawn above it), so
            // the text dissolves before it reaches them instead of ending at a hard edge.
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(topContentPadding + 32.dp)
                    .background(
                        Brush.verticalGradient(
                            0f to MaterialTheme.colorScheme.background,
                            0.45f to MaterialTheme.colorScheme.background.copy(alpha = 0.92f),
                            1f to Color.Transparent,
                        )
                    )
            )

            androidx.compose.animation.AnimatedVisibility(
                visible = showIdeas,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = controlsDp),
                enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.slideInVertically { it / 3 },
                exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.slideOutVertically { it / 2 },
            ) {
                CommandThoughts(draft, bounceOn,
                    onPick = { text -> haptic.performHapticFeedback(HapticFeedbackType.Confirm); viewModel.send(text) },
                    onDismiss = { viewModel.showIdeas(false) },
                    modifier = Modifier.onSizeChanged { thoughtsPx = it.height })
            }

            FloatingControls(
                style = navStyle,
                cornerRadius = cornerRadius,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .onSizeChanged { controlsPx = it.height },
                bottomInset = barInset,
                composer = { m ->
                    FloatingComposer(
                        text = if (voiceSession) heard else draft,
                        voiceActive = voiceSession,
                        voiceReady = listening,
                        onTextChange = { viewModel.draft = it },
                        onSend = send,
                        style = navStyle,
                        cornerRadius = cornerRadius,
                        modifier = m.graphicsLayer {
                            translationY = (1f - composerIn.value) * 140.dp.toPx()
                        },
                    )
                },
                mic = { m ->
                    FloatingMicButton(
                        listening = listening,
                        modifier = m.graphicsLayer {
                            val p = micIn.value
                            val sc = 0.5f + 0.5f * p
                            scaleX = sc; scaleY = sc
                            alpha = (p * 4f).coerceIn(0f, 1f)
                        },
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                            val granted = androidx.core.content.ContextCompat.checkSelfPermission(
                                context, android.Manifest.permission.RECORD_AUDIO
                            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                            if (granted) viewModel.toggleListening(onProblem)
                            else micPermission.launch(android.Manifest.permission.RECORD_AUDIO)
                        },
                    )
                },
            )
        }
    }
}
