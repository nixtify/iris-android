package app.iris.ui.chat

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.iris.ui.motion.IrisMotion
import com.anisync.android.R

private enum class Shows { NOTHING, SEND, STOP, TALK }

/**
 * The button at the end of the message field, always in the same place. What is typed can be sent, also while Iris works; when nothing is,
 * her work can be stopped. Without either, a conversation without hands can be started there.
 */
@Composable
fun SendOrStop(onSend: (() -> Unit)?, onStop: (() -> Unit)?, modifier: Modifier = Modifier, onTalk: (() -> Unit)? = null) {
    val moves = IrisMotion.level.moves
    val fade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val spring = IrisMotion.bouncySpring<Float>(0.6f)
    Box(modifier.size(44.dp), contentAlignment = Alignment.Center) {
        AnimatedContent(
            targetState = when { onSend != null -> Shows.SEND; onStop != null -> Shows.STOP; onTalk != null -> Shows.TALK; else -> Shows.NOTHING },
            transitionSpec = { if (moves) (scaleIn(spring) + fadeIn()) togetherWith (scaleOut() + fadeOut()) else fadeIn(fade) togetherWith fadeOut(fade) },
            contentAlignment = Alignment.Center, label = "send-or-stop",
        ) { shows ->
            when (shows) {
                Shows.NOTHING -> Box(Modifier.size(40.dp))
                Shows.TALK -> IconButton(onClick = { onTalk?.invoke() }, Modifier.size(40.dp)) { Icon(Icons.Outlined.Forum, stringResource(R.string.home_conversation_start), Modifier.size(22.dp), MaterialTheme.colorScheme.primary) }
                Shows.SEND -> FilledIconButton(onClick = { onSend?.invoke() }, Modifier.size(40.dp)) { Icon(Icons.AutoMirrored.Filled.Send, stringResource(R.string.home_send), Modifier.size(20.dp)) }
                Shows.STOP -> FilledIconButton(onClick = { onStop?.invoke() }, Modifier.size(40.dp)) { Icon(Icons.Filled.Stop, stringResource(R.string.home_stop), Modifier.size(24.dp)) }
            }
        }
    }
}
