package com.anisync.android.presentation.home

import androidx.compose.animation.core.Animatable
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.ui.zIndex
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.iris.ui.earlier.rememberPullToEarlier
import app.iris.ui.header.HeaderReopen
import app.iris.ui.motion.IrisMotion
import app.iris.ui.preview.PreviewPanelSlot
import app.iris.ui.today.ChatWithToday
import app.iris.ui.today.DayPanel
import com.anisync.android.R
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
    onOpenLibrary: (app.iris.local.EntryKind) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSpeechSettings: () -> Unit,
    onOpenAiSettings: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel(),
    onOpenTopics: () -> Unit = {},
    today: app.iris.today.DayNow? = app.iris.ui.today.followToday(),
    onReadAgain: (app.iris.today.Part) -> Unit = {},
) {
    PauseAssistantWhenHidden(viewModel, worksOn = true)
    app.iris.ui.OnlineConsentRenewal()
    val settings = LocalAppSettings.current
    val navStyle = com.anisync.android.data.NavBarStyle.FLOATING
    val cornerRadius = 28f
    val toasts = LocalToastManager.current
    val haptic = rememberHapticFeedback()
    val noRecognizerMsg = stringResource(R.string.home_mic_no_recognizer)
    val noSpeechMsg = stringResource(R.string.home_mic_no_speech)
    val noPermissionMsg = stringResource(R.string.home_mic_no_permission)
    val failedMsg = stringResource(R.string.home_mic_failed)
    val context = androidx.compose.ui.platform.LocalContext.current
    val listening by viewModel.listening.collectAsStateWithLifecycle()
    val onProblem: (HomeViewModel.ListenProblem) -> Unit = { problem ->
        when (problem) {
            HomeViewModel.ListenProblem.NoRecognizer -> {
                toasts.showToast(ToastType.INFO, message = noRecognizerMsg)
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

    val heard by viewModel.heard.collectAsStateWithLifecycle()
    val voiceSession by viewModel.voiceSession.collectAsStateWithLifecycle()
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) { viewModel.replanLocalEntries() }
    val draft = viewModel.draft
    val cloudsEnabled by settings.clarificationClouds.collectAsStateWithLifecycle()
    val suggestions = if (cloudsEnabled) viewModel.suggestions else emptyList()
    val showIdeas = suggestions.isNotEmpty()
    val asked by viewModel.preview.collectAsStateWithLifecycle()
    // Never both: an answer that is a choice comes first, and the question is there again after it.
    val preview = asked.takeUnless { showIdeas }
    LaunchedEffect(viewModel) { viewModel.start.watch() }
    val topicFailed = stringResource(R.string.topics_action_failed)
    LaunchedEffect(viewModel) { viewModel.topicFailed.collect { toasts.showToast(ToastType.ERROR, message = topicFailed) } }
    val asStrip = preview != null && preview.question.id == viewModel.start.asStrip
    // Only the user opens the whole day. A question or a choice closes it, and a chat that starts empty has the header open again.
    var wholeDay by androidx.compose.runtime.saveable.rememberSaveable(viewModel.start.mark) { mutableStateOf(false) }
    val comesFirst = asked != null || showIdeas
    LaunchedEffect(comesFirst) { if (comesFirst) wholeDay = false }
    val shownDay = today.takeIf { wholeDay && !comesFirst }
    androidx.activity.compose.BackHandler(shownDay != null) { wholeDay = false }
    val openFailed = stringResource(R.string.today_open_failed)
    val opener = remember(wholeDay) { app.iris.ui.today.DayOpener(context, viewModel::openLibrary) { toasts.showToast(ToastType.ERROR, message = openFailed) } }
    // Already in the app: a library link navigates, a link to the conversation has nothing left to do.
    LaunchedEffect(viewModel.appLink) {
        val link = viewModel.appLink ?: return@LaunchedEffect
        viewModel.appLink = null
        if (link.aiSettings) onOpenAiSettings() else link.kind?.let(onOpenLibrary)
    }
    val density = androidx.compose.ui.platform.LocalDensity.current
    // Measured height of the floating controls (incl. keyboard): the list keeps its end clear of it.
    var controlsPx by remember { mutableStateOf(0) }
    val controlsDp = with(density) { controlsPx.toDp() }
    // The same without what the keyboard adds, whose inset the controls follow a frame behind.
    var controlsAtRestPx by remember { mutableStateOf(0) }
    var thoughtsPx by remember { mutableStateOf(0) }
    var panelPx by remember { mutableStateOf(0) }
    // what stands between the chat and the input bar
    val aboveBarDp = with(density) { (if (showIdeas) thoughtsPx else 0).toDp() + panelPx.toDp() }
    val listState = rememberLazyListState()
    // Whether the reader follows the newest line, shared by the list and the jump-to-latest button.
    val chatFollow = rememberChatFollow()
    val pull = rememberPullToEarlier(viewModel.earlier, listState, chatFollow)
    val scope = rememberCoroutineScope()
    LaunchedEffect(viewModel) { viewModel.topicAsked.collect { launch { chatFollow.jumpToLatest(listState) } } }

    // The bar's bottom inset (navigation bar or, with the keyboard, the keyboard), spring-animated.
    val navInset = androidx.compose.foundation.layout.WindowInsets.Companion.navigationBars
        .asPaddingValues().calculateBottomPadding()
    val barInset = floatingBottomInsetWithKeyboard()
    val extraDp = (barInset - navInset).coerceAtLeast(0.dp)
    val imeVisible = androidx.compose.foundation.layout.WindowInsets.Companion.ime.getBottom(density) > 0

    // The conversation only follows the keyboard when it was at its newest line when the keyboard
    // opened. Otherwise (top, middle, short content) nothing about the list changes: the keyboard
    // simply covers part of it, like in any chat app.
    var following by remember { mutableStateOf(true) }
    LaunchedEffect(imeVisible) {
        following = if (imeVisible) !listState.canScrollBackward else true
    }
    // Extra end padding only while following. The list is laid out from the bottom, so at its end the newest line rides up with the padding.
    val listPad = (if (following) controlsDp else controlsDp - extraDp) + aboveBarDp

    // Floating controls enter one after the other with a springy overshoot.
    // Plain graphicsLayer transforms (no AnimatedVisibility): nothing clips the overshoot or the
    // shadow, so the bar no longer slides "under an invisible edge" while it settles.
    // Without movement they fade in where they stand.
    val moves = IrisMotion.level.moves
    val composerSpring = IrisMotion.bouncySpring<Float>(0.62f)
    val micSpring = IrisMotion.bouncySpring<Float>(0.58f)
    val composerIn = remember { Animatable(0f) }
    val micIn = remember { Animatable(0f) }
    // Plays every time the screen is resumed (first start, back from Settings, app reopened, and also after a
    // short trip to the home screen or app switcher that only paused the activity):
    // hidden again whenever it stops being resumed, replayed on the next resume.
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner, IrisMotion.level) {
        lifecycleOwner.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
            try {
                composerIn.snapTo(0f)
                micIn.snapTo(0f)
                launch { composerIn.animateTo(1f, composerSpring) }
                if (moves) delay(110)
                micIn.animateTo(1f, micSpring)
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

    val send = {
        val text = viewModel.draft.trim()
        if (text.isNotEmpty()) {
            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
            app.iris.log.IrisLog.d("Home", "send chars=${text.length}")
            viewModel.send(text)
        }
    }

    val weekAsk = stringResource(R.string.glance_week_query)
    ChatWithToday(
        day = today,
        list = listState,
        follow = chatFollow,
        keyboard = imeVisible,
        bottomAtRest = with(density) { controlsAtRestPx.toDp() } + aboveBarDp + 24.dp,
        panel = preview != null && !asStrip || shownDay != null,
        reopen = HeaderReopen.AtOldest,
        pull = pull,
        start = viewModel.start.mark.takeIf { viewModel.earlier.keeps },
        onWeek = { viewModel.send(weekAsk) },
        onWholeDay = { wholeDay = true },
        locked = comesFirst,
        modifier = modifier.background(MaterialTheme.colorScheme.background),
        actions = {
            if (viewModel.keepsTopics) IconButton(onClick = onOpenTopics) { Icon(Icons.Outlined.Forum, stringResource(R.string.topics)) }
            IconButton(onClick = { viewModel.openLibrary(app.iris.local.EntryKind.REMINDER) }) {
                Icon(Icons.Outlined.NotificationsActive, stringResource(R.string.library_plans))
            }
            IconButton(onClick = { viewModel.openLibrary(app.iris.local.EntryKind.LIST_ITEM) }) {
                Icon(Icons.Outlined.Checklist, stringResource(R.string.library_notes))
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
            app.iris.ui.ConversationList(
                viewModel.lines,
                card = { ChatCardView(it, viewModel) },
                help = { WhatHelps(it, viewModel) },
                state = listState,
                follow = chatFollow,
                earlier = viewModel.earlier,
                pull = pull,
                onGoOn = viewModel::goOnWith,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = topContentPadding + 8.dp,
                    start = 16.dp,
                    end = 16.dp,
                    // Room for the floating controls, so the last line can scroll clear of them.
                    bottom = listPad + 24.dp,
                ),
            )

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

            // The thought cloud and the controls are one bottom-anchored column: the cloud sits directly on the composer's top edge
            // by layout, not by a measured height that lags behind the keyboard animation. The composer's lower edge stays at the inset
            // and a taller (multiline) composer grows upward, pushing the cloud with it.
            Column(Modifier.align(Alignment.BottomCenter).zIndex(3f)) {
                // The way back to the newest line, only while the reader has left it.
                if (!chatFollow.following && listState.canScrollBackward) {
                    androidx.compose.material3.SmallFloatingActionButton(
                        onClick = { scope.launch { chatFollow.jumpToLatest(listState) } },
                        modifier = Modifier.align(Alignment.End).padding(end = FloatingEdge, bottom = 8.dp),
                    ) {
                        Icon(Icons.Filled.KeyboardArrowDown, stringResource(R.string.home_jump_to_latest))
                    }
                }
                // One thought cloud rising from the left end of the input bar, only when Iris was not sure what was meant.
                ClarifyCloud(
                    suggestions = suggestions,
                    onPick = { offer -> haptic.performHapticFeedback(HapticFeedbackType.Confirm); viewModel.chooseSuggestion(offer) },
                    onDismiss = { viewModel.dismissSuggestions() },
                    modifier = Modifier.onSizeChanged { thoughtsPx = it.height },
                )
                val bar = androidx.compose.foundation.layout.WindowInsets.Companion.statusBars.asPaddingValues().calculateTopPadding() + app.iris.ui.today.BarHeight
                val panelRoom = with(density) { androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.height.toDp() } - bar - controlsDp
                PreviewPanelSlot(
                    preview, room = panelRoom, keyboard = imeVisible,
                    onConfirm = { haptic.performHapticFeedback(HapticFeedbackType.Confirm); viewModel.confirmQuestion(it) }, onCancel = viewModel::cancelQuestion, closed = asStrip, onOpen = viewModel.start::openQuestion,
                    view = shownDay?.let { day -> { place -> DayPanel(day, panelRoom, imeVisible, { wholeDay = false }, onReadAgain, opener::get, place) } },
                    modifier = Modifier.onSizeChanged { panelPx = it.height }.padding(horizontal = FloatingEdge),
                )

                FloatingControls(
                    style = navStyle,
                    cornerRadius = cornerRadius,
                    modifier = Modifier.onSizeChanged { controlsPx = it.height; controlsAtRestPx = it.height - with(density) { (barInset - navInset).roundToPx() } },
                    bottomInset = barInset,
                    composer = { m ->
                        FloatingComposer(
                            text = if (voiceSession) heard else draft,
                            voiceActive = voiceSession,
                            voiceReady = listening,
                            onSendNow = viewModel::sendNow,
                            onTextChange = { viewModel.draft = it },
                            onSend = send,
                            onStop = { haptic.performHapticFeedback(HapticFeedbackType.Confirm); viewModel.stop() }.takeIf { viewModel.stoppable },
                            style = navStyle,
                            cornerRadius = cornerRadius,
                            modifier = m.graphicsLayer {
                                if (moves) translationY = (1f - composerIn.value) * 140.dp.toPx() else alpha = composerIn.value
                            },
                        )
                    },
                    mic = { m ->
                        ShortcutMic(
                            onShortcut = viewModel::openShortcut, onMenuOpen = viewModel::pauseInteraction,
                            listening = listening,
                            modifier = m.graphicsLayer {
                                val p = micIn.value
                                if (!moves) { alpha = p; return@graphicsLayer }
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
}
