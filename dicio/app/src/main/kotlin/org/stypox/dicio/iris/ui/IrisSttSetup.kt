package org.stypox.dicio.iris.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.marmalade.stt.install.InstallState
import kotlinx.coroutines.launch

/** Iris: microphone and the original Marmalade model manager, without keyboard/system-service roles. */
@Composable
fun IrisSttSetup(vm: IrisViewModel, onFinished: () -> Unit, onProgress: (Int, Int) -> Unit, onOpenLicense: (String) -> Unit) {
    val context = LocalContext.current
    fun permitted() = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    var granted by remember { mutableStateOf(permitted()) }
    var page by rememberSaveable { mutableIntStateOf(if (granted) 2 else 1) }
    var denied by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) { granted = permitted(); if (!granted) page = 1 } }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it; denied = !it; if (it) page = 2
    }
    BackHandler(page == 2) { page = 1 }
    LaunchedEffect(page) { onProgress(page, 2) }
    val active by vm.engines.activeEngine.collectAsStateWithLifecycle()
    val installed by remember(active.id) { vm.installer.state(active.id) }.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        if (page == 1) Column(Modifier.weight(1f).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(label("Mikrofon erlauben", "Allow microphone"), style = MaterialTheme.typography.headlineSmall)
            Text(label("Iris hört nur nach Antippen des Mikrofonknopfs zu. Keine Tastatur und kein System-Sprachdienst nötig.", "Iris listens when you tap the microphone. No keyboard or system speech-service setup needed."))
            Button(onClick = { if (permitted()) { granted = true; page = 2 } else permission.launch(Manifest.permission.RECORD_AUDIO) }) { Text(label("Mikrofon freigeben und weiter", "Allow microphone and continue")) }
            if (denied) TextButton(onClick = { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))) }) { Text(label("App-Berechtigungen öffnen", "Open app permissions")) }
        } else {
            Box(Modifier.weight(1f)) { app.marmalade.stt.ui.screen.EnginesScreen(embedded = true, onOpenLicense = onOpenLicense) }
            if (error) Text(label("Einrichtung konnte nicht gespeichert werden. Bitte erneut versuchen.", "Could not save setup. Please retry."), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp))
            Button(enabled = granted && installed == InstallState.Installed && !saving, onClick = {
                saving = true
                scope.launch {
                    try { vm.sttSetup.setDone(); onFinished() }
                    catch (e: java.io.IOException) { error = true }
                    finally { saving = false }
                }
            }, modifier = Modifier.fillMaxWidth().padding(16.dp)) { Text(label("Modell bereit · Weiter zur Stimme", "Model ready · Continue to voice")) }
        }
    }
}
