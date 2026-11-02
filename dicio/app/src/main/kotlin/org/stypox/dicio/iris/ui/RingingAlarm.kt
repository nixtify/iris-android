package org.stypox.dicio.iris.ui

import android.app.Activity
import android.media.AudioAttributes
import android.media.RingtoneManager
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.stypox.dicio.iris.alarm.DatedAlarms

/** Ring only while the explicitly triggered alarm page is visible; no persistent audio service. */
@Composable
fun RingingAlarm(id: Int, onClose: () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(id, lifecycle) {
        val ringtone = if (DatedAlarms.fired(context, id)) RingtoneManager.getRingtone(context, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)) else null
        ringtone?.audioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
        ringtone?.isLooping = true
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && DatedAlarms.fired(context, id)) ringtone?.play()
            if (event == Lifecycle.Event.ON_STOP) ringtone?.stop()
        }
        lifecycle.addObserver(observer)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) ringtone?.play()
        onDispose { lifecycle.removeObserver(observer); ringtone?.stop() }
    }
    Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label("Iris · Wecker", "Iris · Alarm"), style = MaterialTheme.typography.headlineLarge)
        Button(onClick = {
            DatedAlarms.dismiss(context, id)
            (context as? Activity)?.setShowWhenLocked(false)
            (context as? Activity)?.setTurnScreenOn(false)
            onClose()
        }, modifier = Modifier.padding(top = 32.dp)) { Text(label("Wecker beenden", "Stop alarm")) }
    }
}
