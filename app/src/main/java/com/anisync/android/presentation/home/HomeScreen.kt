package com.anisync.android.presentation.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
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

private data class Line(val speaker: Speaker, val text: String)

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
    modifier: Modifier = Modifier,
) {
    val settings = LocalAppSettings.current
    val navStyle by settings.navBarStyle.collectAsStateWithLifecycle()
    val cornerRadius by settings.navBarCornerRadius.collectAsStateWithLifecycle()
    val toasts = LocalToastManager.current
    val haptic = rememberHapticFeedback()
    val notConnected = stringResource(R.string.home_not_connected_reply)
    val micNotConnected = stringResource(R.string.home_mic_not_connected)
    val welcome = stringResource(R.string.home_not_ported)

    val lines = remember { mutableStateListOf(Line(Speaker.SYSTEM, welcome)) }
    var draft by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()

    // Floating controls enter one after the other with a springy overshoot.
    var composerIn by remember { mutableStateOf(false) }
    var micIn by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        composerIn = true
        kotlinx.coroutines.delay(110)
        micIn = true
    }

    LaunchedEffect(lines.size) {
        if (lines.isNotEmpty()) listState.animateScrollToItem(lines.lastIndex)
    }

    val send = {
        val text = draft.trim()
        if (text.isNotEmpty()) {
            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
            app.iris.log.IrisLog.d("Home", "send chars=${text.length}")
            lines += Line(Speaker.USER, text)
            lines += Line(Speaker.SYSTEM, notConnected)
            draft = ""
        }
    }

    CollapsingTopBarScaffold(
        title = stringResource(R.string.app_name),
        onBackClick = null,
        modifier = modifier,
        scrollableState = listState,
        actions = {
            RoundedIconButton(
                icon = Icons.Outlined.Settings,
                contentDescription = stringResource(R.string.settings),
                onClick = onOpenSettings,
            )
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
                    bottom = FloatingControlsHeight + floatingBottomInset() + 24.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(lines) { line ->
                    ChatBubble(speaker = line.speaker, text = line.text)
                }
            }

            // Text fades out behind the controls instead of being cut off by them.
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(FloatingControlsHeight + floatingBottomInset() + 40.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, MaterialTheme.colorScheme.background)
                        )
                    )
            )

            FloatingControls(
                style = navStyle,
                cornerRadius = cornerRadius,
                modifier = Modifier.align(Alignment.BottomCenter),
                composer = { m ->
                    AnimatedVisibility(
                        visible = composerIn,
                        enter = slideInVertically(spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow)) { it * 2 } + fadeIn(),
                        modifier = m,
                    ) {
                        FloatingComposer(
                            text = draft,
                            onTextChange = { draft = it },
                            onSend = send,
                            style = navStyle,
                            cornerRadius = cornerRadius,
                        )
                    }
                },
                mic = { m ->
                    AnimatedVisibility(
                        visible = micIn,
                        enter = scaleIn(spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow)) + fadeIn(),
                        modifier = m,
                    ) {
                        FloatingMicButton(
                            listening = false,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                app.iris.log.IrisLog.d("Home", "mic tapped (not connected)")
                                toasts.showToast(ToastType.INFO, message = micNotConnected)
                            },
                        )
                    }
                },
            )
        }
    }
}
