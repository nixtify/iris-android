package org.stypox.dicio.iris.weather

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import kotlinx.coroutines.channels.awaitClose

object WeatherStore {
    fun prefs(context: Context) = context.getSharedPreferences("iris-breezy-weather", Context.MODE_PRIVATE)
    fun enabled(context: Context) = prefs(context).getBoolean("enabled", false)
    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("enabled", enabled).apply()
        context.packageManager.setComponentEnabledSetting(ComponentName(context, BreezyReceiver::class.java),
            if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
    }
    /** Emits whenever Breezy Weather's newest forecast (or the on/off switch) changes, so a visible overview can refresh itself. */
    fun changes(context: Context): kotlinx.coroutines.flow.Flow<Unit> = kotlinx.coroutines.flow.callbackFlow {
        val prefs = prefs(context)
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key -> if (key == "received" || key == "enabled" || key == "default-city") trySend(Unit) }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    fun places(context: Context) = runCatching { BreezyData.parse(prefs(context).getString("payload", "[]") ?: "[]") }.getOrDefault(emptyList())
    /** Switched on, and Breezy Weather has sent a place. */
    fun setUp(context: Context) = enabled(context) && places(context).isNotEmpty()
}

/** Passive, opt-in manifest receiver. No service, polling, network or location permission. */
class BreezyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != BreezyData.ACTION || !WeatherStore.enabled(context)) return
        val result = goAsync()
        Thread({
            try {
                val raw = intent.getByteArrayExtra("WeatherGz")?.let(BreezyData::decompress)
                    ?: intent.getStringExtra("WeatherJson") ?: return@Thread
                if (BreezyData.parse(raw).isNotEmpty()) WeatherStore.prefs(context).edit().putString("payload", raw).putLong("received", System.currentTimeMillis()).apply()
            } catch (_: Exception) { android.util.Log.w("IrisWeather", "Invalid weather broadcast ignored") }
            finally { result.finish() }
        }, "iris-weather-import").start()
    }
}
