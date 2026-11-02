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
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import org.stypox.dicio.iris.weather.BreezyData

@Composable
private fun resumeVersion(): Int {
    var tick by remember { mutableIntStateOf(0) }; val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) { val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) tick++ }; lifecycle.addObserver(observer); onDispose { lifecycle.removeObserver(observer) } }
    return tick
}
@Composable
fun AlarmSettings(onNext: (() -> Unit)? = null) {
    val context=LocalContext.current;val tick=resumeVersion()
    var refresh by remember { mutableIntStateOf(0) };var status by remember { mutableStateOf("") }
    val clockPackage=org.stypox.dicio.iris.classic.AlarmActions.GOOGLE_CLOCK
    val installed=remember(tick) { runCatching { context.packageManager.getPackageInfo(clockPackage,0) }.isSuccess }
    val legacy=remember(tick,refresh) { DatedAlarms.scheduled(context) }
    val fmt=DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM,FormatStyle.SHORT).withLocale(context.resources.configuration.locales[0])
    LazyColumn(contentPadding=PaddingValues(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        item { Text(label("Weckeranbieter: Google Uhr", "Alarm provider: Google Clock"),style=MaterialTheme.typography.titleMedium) }
        item { Text(if(installed) label("Google Uhr ist installiert.","Google Clock is installed.") else label("Bitte Google Uhr installieren. Iris verwendet für neue Wecker keinen stillen internen Ersatz.","Please install Google Clock. Iris does not silently substitute internal alarms.")) }
        item { Text(label("Android kann die nächste Uhrzeit übergeben und den nächsten Systemwecker melden. Alle gespeicherten Wecker siehst du in Google Uhr. Einmalige Datumsangaben außerhalb der nächsten Vorkommnis sind über diese Schnittstelle nicht möglich.","Android can pass the next occurrence of a time and report the next system alarm. All stored alarms are shown in Google Clock. Arbitrary one-shot dates cannot be represented through this interface.")) }
        item { Button(onClick={
            try { context.startActivity(Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS).setPackage(clockPackage).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            catch(_:android.content.ActivityNotFoundException) { status=if(context.resources.configuration.locales[0].language=="en") "Google Clock is unavailable." else "Google Uhr ist nicht verfügbar." }
            catch(_:SecurityException) { status=if(context.resources.configuration.locales[0].language=="en") "Android refused the request." else "Android hat die Übergabe verweigert." }
        }) { Text(label("Google-Uhr-Wecker öffnen","Open Google Clock alarms")) } }
        if(status.isNotBlank()) item { Text(status,color=MaterialTheme.colorScheme.error) }
        item { Text(label("Alarmton, Schlummern und Weckerbenachrichtigungen richtest du in Google Uhr ein. Iris benötigt dafür keine eigene Vollbildalarm-Freigabe.","Configure alarm sound, snooze and alarm notifications in Google Clock. Iris does not need its own full-screen alarm permission for this.")) }
        if(legacy.isNotEmpty()) {
            item { Text(label("Bestehende Iris-Wecker aus der vorherigen Testfassung", "Existing Iris alarms from the previous test build"),style=MaterialTheme.typography.titleMedium) }
            item { Text(label("Diese bleiben erhalten. Neue Sprachbefehle werden an Google Uhr übergeben; alte Iris-Wecker bei Bedarf hier entfernen.","These are preserved. New voice requests go to Google Clock; remove legacy Iris alarms here if needed.")) }
            legacy.entries.sortedBy { it.value }.forEach { (id,time) -> item { Row(Modifier.fillMaxWidth()) {
                Text(Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).format(fmt),Modifier.weight(1f))
                TextButton(onClick={DatedAlarms.dismiss(context,id);refresh++}) { Text(label("Löschen","Delete")) }
            } } }
        }
        if(onNext!=null)item { Button(onClick=onNext) { Text(label("Weiter","Continue")) } }
    }
}

@Composable
fun WeatherSettings(onNext: (() -> Unit)? = null) {
    val context = LocalContext.current; val tick = resumeVersion()
    var refresh by remember { mutableIntStateOf(0) }
    val locale = context.resources.configuration.locales[0]
    val dateFormat = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).withLocale(locale)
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
        item { Text(label("Empfangene Orte", "Received places"), style = MaterialTheme.typography.titleMedium) }
        if (cities.isEmpty()) item { Text(label("Noch keine Daten empfangen. Aktiviere die Weitergabe in Breezy Weather und aktualisiere einen gespeicherten Ort.", "No data received yet. Enable sharing in Breezy Weather and refresh a saved place.")) }
        cities.forEach { city -> item {
            OutlinedCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(city.name, style = MaterialTheme.typography.titleMedium)
                Text(label("Datenstand: ", "Updated: ") + Instant.ofEpochSecond(city.timestamp).atZone(ZoneId.systemDefault()).format(dateFormat))
                Text(if (BreezyData.fresh(city,Instant.now())) label("Daten innerhalb des Frischefensters", "Data is within the freshness window") else label("Bitte in Breezy Weather aktualisieren", "Please refresh in Breezy Weather"))
                Text(label("${city.hourly.count { it.kelvin != null }} Temperatur-Stundenwerte", "${city.hourly.count { it.kelvin != null }} hourly temperature readings"))
            } }
        } }
        if (cities.isNotEmpty()) item { OutlinedButton(onClick = { p.edit().remove("payload").remove("received").apply() }) { Text(label("Empfangene Daten löschen", "Clear received data")) } }
        item { Text(label("Iris nutzt Tageswerte und vollständige Reihen von Stundenwerten. Mehr als sechs Stunden alte Daten und fehlende Zeiträume werden ausdrücklich gemeldet.", "Iris uses daily data and complete sets of hourly readings. Data older than six hours and missing periods are reported explicitly.")) }
        item { OutlinedTextField(zone, { zone = it }, label = { Text(label("Zeitzone der Wetterorte", "Weather location timezone")) }, modifier = Modifier.fillMaxWidth()) }
        item { Text(label("Das Gadgetbridge-Format enthält keine Zeitzone. Für Paris z. B. Europe/Paris. Verwende Orte derselben Zeitzone oder stelle diese vor einer Anfrage passend ein.", "The Gadgetbridge format has no timezone. For Paris use Europe/Paris. Use places in one timezone or adjust this before querying."), style = MaterialTheme.typography.bodySmall) }
        item { OutlinedButton(onClick = { status = try { val valid = ZoneId.of(zone); p.edit().putString("zone", valid.id).apply(); if (locale.language == "en") "Saved" else "Gespeichert" } catch (_: Exception) { if (locale.language == "en") "Invalid timezone" else "Ungültige Zeitzone" } }) { Text(label("Zeitzone speichern", "Save timezone")) }; Text(status) }
        item { org.stypox.dicio.skills.weather.WeatherInfo.renderSettings() }
        if (onNext != null) item { Button(onClick = onNext) { Text(label("Weiter (optional)", "Continue (optional)")) } }
    }
}
