package org.stypox.dicio.iris.nlu

import android.content.Context

/** Beta switch: let the small intent network decide instead of the keyword rules. On by default (net-first); switching it off brings back the old keyword rules as a legacy fallback. A local setting, not a server flag. */
object NluPrefs {
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("iris-nlu", Context.MODE_PRIVATE)
    fun netOnly(c: Context): Boolean = prefs(c).getBoolean("net_only", true)
    fun setNetOnly(c: Context, value: Boolean) { prefs(c).edit().putBoolean("net_only", value).apply() }
}
