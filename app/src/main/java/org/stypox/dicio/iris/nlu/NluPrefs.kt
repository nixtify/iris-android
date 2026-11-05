package org.stypox.dicio.iris.nlu

import android.content.Context

/** Beta switch: let the small intent network decide instead of the keyword rules. Off by default; a setting, not a feature flag from a server. */
object NluPrefs {
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("iris-nlu", Context.MODE_PRIVATE)
    fun netOnly(c: Context): Boolean = prefs(c).getBoolean("net_only", false)
    fun setNetOnly(c: Context, value: Boolean) { prefs(c).edit().putBoolean("net_only", value).apply() }
}
