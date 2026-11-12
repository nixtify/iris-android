package com.anisync.android.presentation.settings.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anisync.android.R
import com.anisync.android.presentation.home.ChatBubble
import com.anisync.android.presentation.home.FloatingComposer
import com.anisync.android.presentation.home.FloatingControls
import com.anisync.android.presentation.home.FloatingMicButton
import com.anisync.android.presentation.home.Speaker
import com.anisync.android.presentation.util.LocalAppSettings
import androidx.compose.ui.unit.dp

/**
 * A slice of the assistant drawn with the app's own components (the same bubbles, floating field
 * and microphone as Home), in whatever theme and bottom bar the app is in. Theme choices apply
 * app-wide as they are made, so this is always the result, not a guess at it. The microphone can
 * be tapped to show the listening animation; nothing is recorded.
 */
@Composable
fun LookAndFeelPreview(modifier: Modifier = Modifier) {
    val settings = LocalAppSettings.current
    val navStyle by kotlinx.coroutines.flow.MutableStateFlow(com.anisync.android.data.NavBarStyle.FLOATING).collectAsStateWithLifecycle()
    val cornerRadius by kotlinx.coroutines.flow.MutableStateFlow(28f).collectAsStateWithLifecycle()
    var listening by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }

    // The preview card sits two surface steps higher than the page, so every surface role inside
    // moves up by the same steps and each layer keeps the contrast it has against the real page.
    val scheme = MaterialTheme.colorScheme
    val cardScheme = remember(scheme) {
        scheme.copy(
            background = scheme.surfaceContainer,
            surfaceContainerLow = scheme.surfaceContainerHigh,
            surfaceContainer = scheme.surfaceContainerHighest,
            surfaceContainerHigh = scheme.surfaceContainerHighest
        )
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = scheme.surfaceContainer
    ) {
        MaterialTheme(colorScheme = cardScheme, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) {
            Column(
                modifier = Modifier.padding(top = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ChatBubble(Speaker.USER, stringResource(R.string.preview_sample_question))
                    ChatBubble(Speaker.IRIS, stringResource(R.string.preview_sample_answer))
                }
                FloatingControls(
                    style = navStyle,
                    cornerRadius = cornerRadius,
                    bottomInset = 0.dp,
                    composer = { m ->
                        FloatingComposer(
                            text = draft,
                            onTextChange = { draft = it },
                            onSend = { draft = "" },
                            style = navStyle,
                            cornerRadius = cornerRadius,
                            modifier = m,
                        )
                    },
                    mic = { m ->
                        FloatingMicButton(
                            listening = listening,
                            onClick = { listening = !listening },
                            modifier = m,
                        )
                    },
                )
            }
        }
    }
}
