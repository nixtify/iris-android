package org.stypox.dicio.iris.ui

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.stypox.dicio.iris.alarm.DatedAlarms
import org.stypox.dicio.iris.weather.WeatherStore
import org.stypox.dicio.iris.weather.BreezyReceiver
import java.time.*

@Composable
private fun resumeVersion(): Int {
    var tick by remember { mutableIntStateOf(0) }; val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) { val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) tick++ }; lifecycle.addObserver(observer); onDispose { lifecycle.removeObserver(observer) } }
    return tick
}
@Composable
fun AlarmSettings(onNext: (() -> Unit)? = null) {
    val context = LocalContext.current; val tick = resumeVersion()
    var refresh by remember { mutableIntStateOf(0) }
    val ready = remember(tick, refresh) { DatedAlarms.ready(context) }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh++ }
    val am = context.getSystemService(AlarmManager::class.java)
    val nm = context.getSystemService(NotificationManager::class.java)
    LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text(label("Einmalige, datierte Wecker laufen über Android. Kein dauerhafter Dienst. Für einen hörbaren Alarm bei gesperrtem Gerät sind diese Freigaben erforderlich.", "One-shot dated alarms use Android. No persistent service. These permissions are required for an audible alarm while locked.")) }
        item { Text(label("Freigaben bereit: $ready", "Permissions ready: $ready")) }
        if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) item { Button(onClick = { context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))) }) { Text(label("Genaue Alarme erlauben", "Allow exact alarms")) } }
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) item { Button(onClick = {
            if (Build.VERSION.SDK_INT >= 33) permissions.launch(Manifest.permission.POST_NOTIFICATIONS)
            else context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
        }) { Text(label("Benachrichtigungen erlauben", "Allow notifications")) } }
        if (Build.VERSION.SDK_INT >= 34 && !nm.canUseFullScreenIntent()) item { Button(onClick = { context.startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${context.packageName}"))) }) { Text(label("Vollbildalarme erlauben", "Allow full-screen alarms")) } }
        DatedAlarms.scheduled(context).entries.sortedBy { it.value }.forEach { (id, time) -> item {
            Row(Modifier.fillMaxWidth()) {
                Text(Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalDateTime().toString(), Modifier.weight(1f))
                TextButton(onClick = { DatedAlarms.dismiss(context, id); refresh++ }) { Text(label("Löschen", "Delete")) }
            }
        } }
        item { Text(label("Zum Testen: Stelle einen Wecker eine Minute in der Zukunft und sperre das Telefon. Tonlautstärke und Nicht-stören-Regeln hängen von Android ab. Geräteprüfung steht noch aus.", "Test with an alarm one minute ahead and lock the phone. Volume and Do Not Disturb are controlled by Android. Device verification is pending.")) }
        if (onNext != null) item { Button(onClick = onNext) { Text(label("Weiter (optional)", "Continue (optional)")) } }
    }
}
@Composable
fun WeatherSettings(onNext: (() -> Unit)? = null) {
    val context = LocalContext.current; val tick = resumeVersion()
    var refresh by remember { mutableIntStateOf(0) }
    val p = WeatherStore.prefs(context)
    DisposableEffect(p) { val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> refresh++ }; p.registerOnSharedPreferenceChangeListener(listener); onDispose { p.unregisterOnSharedPreferenceChangeListener(listener) } }
    val enabled = remember(tick, refresh) { WeatherStore.enabled(context) }
    val cities = remember(tick, refresh) { WeatherStore.places(context) }
    var zone by remember { mutableStateOf(p.getString("zone", ZoneId.systemDefault().id).orEmpty()) }
    var status by remember { mutableStateOf("") }
    LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text(label("Iris ruft keinen Wetterdienst ab. Breezy Weather liefert die Daten über seine Gadgetbridge-Weitergabe. Paris muss dort als Ort gespeichert sein.", "Iris does not call a weather service. Breezy Weather supplies data through Gadgetbridge sharing. Paris must be saved there.")) }
        item { Row { Text(label("Wetterdaten empfangen", "Receive weather data"), Modifier.weight(1f)); Switch(checked = enabled, onCheckedChange = { WeatherStore.setEnabled(context, it); refresh++ }) } }
        item { Text(label("Danach in Breezy Weather die Gadgetbridge-Weitergabe aktivieren, Iris als Empfänger wählen und die gespeicherten Orte aktualisieren. Ohne diese Einrichtung kann Iris keine Vorhersage liefern.", "Then enable Gadgetbridge sharing in Breezy Weather, select Iris as recipient and refresh your saved places. Iris cannot provide a forecast without this setup.")) }
        item { Button(onClick = {
            val launch = context.packageManager.getLaunchIntentForPackage("org.breezyweather")
            if (launch != null) context.startActivity(launch) else context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://f-droid.org/packages/org.breezyweather/")))
        }) { Text(label("Breezy Weather öffnen / installieren", "Open / install Breezy Weather")) } }
        item { Text(label("Empfangene Orte: ", "Received places: ") + cities.joinToString { it.name }.ifEmpty { "—" }) }
        item { Text(label("Mehr als sechs Stunden alte Daten werden nicht als aktuelle Vorhersage vorgelesen. Fehlt ein Ort oder ein Tag, sagt Iris das ausdrücklich.", "Data older than six hours is not read as current. Missing places or dates are reported explicitly.")) }
        item { OutlinedTextField(zone, { zone = it }, label = { Text(label("Zeitzone der Wetterorte", "Weather location timezone")) }, modifier = Modifier.fillMaxWidth()) }
        item { Text(label("Das Gadgetbridge-Format enthält keine Zeitzone. Für Paris z. B. Europe/Paris. Verwende Orte derselben Zeitzone oder stelle diese vor einer Anfrage passend ein.", "The Gadgetbridge format has no timezone. For Paris use Europe/Paris. Use places in one timezone or adjust this before querying."), style = MaterialTheme.typography.bodySmall) }
        item { OutlinedButton(onClick = { status = try { val valid = ZoneId.of(zone); p.edit().putString("zone", valid.id).apply(); "Gespeichert / Saved" } catch (_: Exception) { "Ungültige Zeitzone / Invalid timezone" } }) { Text(label("Zeitzone speichern", "Save timezone")) }; Text(status) }
        item { org.stypox.dicio.skills.weather.WeatherInfo.renderSettings() }
        if (onNext != null) item { Button(onClick = onNext) { Text(label("Weiter (optional)", "Continue (optional)")) } }
    }
}
