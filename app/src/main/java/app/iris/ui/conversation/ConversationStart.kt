package app.iris.ui.conversation

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import app.iris.voice.SpeechChoice
import com.anisync.android.R

private const val PREFS = "iris-conversation"
private const val TOLD = "told"

/**
 * What the button that starts a conversation does: it asks for the microphone first when Iris may not use it yet, and the first time with
 * each speech recogniser it says which app gets what is spoken.
 */
@Composable
fun rememberConversationStart(start: () -> Unit, denied: () -> Unit = {}): () -> Unit {
    val context = LocalContext.current
    var asking by rememberSaveable { mutableStateOf(false) }
    val prefs = { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    val recogniser = { SpeechChoice.recognizer(context).orEmpty() }
    val tellFirst = { if (prefs().getString(TOLD, null) == recogniser()) start() else asking = true }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (granted) tellFirst() else denied() }
    if (asking) AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text(stringResource(R.string.home_conversation_start)) },
        text = { Text(stringResource(R.string.home_conversation_first, SpeechChoice.recognizerName(context))) },
        confirmButton = { TextButton(onClick = { asking = false; prefs().edit().putString(TOLD, recogniser()).apply(); start() }) { Text(stringResource(R.string.home_conversation_begin)) } },
        dismissButton = { TextButton(onClick = { asking = false }) { Text(stringResource(R.string.cancel)) } },
    )
    return {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) tellFirst()
        else permission.launch(Manifest.permission.RECORD_AUDIO)
    }
}

/** While [on], the screen does not go dark: whoever talks does not touch it. */
@Composable
fun KeepScreenOn(on: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, on) {
        if (on) view.keepScreenOn = true
        onDispose { if (on) view.keepScreenOn = false }
    }
}
