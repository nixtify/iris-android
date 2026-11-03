package org.stypox.dicio.iris.lumo

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Consent only. Passwords and session tokens are never read or put in SharedPreferences. */
object LumoPreferences {
    @Volatile var revision: Long = 0; private set
    private var store: SharedPreferences? = null
    private val _enabled = MutableStateFlow(false)
    val enabled: StateFlow<Boolean> = _enabled
    @Synchronized fun initialize(context: Context) {
        if (store == null) {
            store = context.applicationContext.getSharedPreferences("iris-lumo", Context.MODE_PRIVATE)
            _enabled.value = store!!.getBoolean("enabled", false)
        }
    }
    fun isEnabled(context: Context): Boolean { initialize(context); return _enabled.value }
    fun setEnabled(context: Context, value: Boolean) {
        initialize(context)
        store!!.edit().putBoolean("enabled", value).apply()
        _enabled.value = value
        if (!value) { revision++; LumoSession.clearReceipt(); LumoSession.abortAll() }
    }
}
