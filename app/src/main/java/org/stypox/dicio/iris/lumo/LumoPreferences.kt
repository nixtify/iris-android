package org.stypox.dicio.iris.lumo

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Consent, routing and desired model/mode only; never passwords or session tokens. */
object LumoPreferences {
    @Volatile var revision: Long = 0; private set
    private var store: SharedPreferences? = null
    private val _selection = MutableStateFlow("" to "")
    val desiredSelection: StateFlow<Pair<String,String>> = _selection
    private val _enabled = MutableStateFlow(false)
    val enabled: StateFlow<Boolean> = _enabled
    @Synchronized fun initialize(context: Context) {
        if (store == null) {
            store = context.applicationContext.getSharedPreferences("iris-lumo", Context.MODE_PRIVATE)
            _enabled.value = store!!.getBoolean("enabled", false)
            _selection.value = selection()
        }
    }
    fun localFirst(context: Context): Boolean { initialize(context); return store!!.getBoolean("local-first", true) }
    fun setLocalFirst(context: Context, value: Boolean) { initialize(context); store!!.edit().putBoolean("local-first", value).apply() }
    fun automaticGuestCleanup(): Boolean = store?.getBoolean("guest-cleanup", true) ?: true
    fun setAutomaticGuestCleanup(context: Context, value: Boolean) { initialize(context); store!!.edit().putBoolean("guest-cleanup", value).apply(); if (!value) setCleanupPending(false) }
    fun messageCount(): Int = store?.getInt("message-count", 0) ?: 0
    fun rememberMessageCount(value: Int) { store?.edit()?.putInt("message-count", value)?.apply() }
    fun limitedOn(): String = store?.getString("limited-on", "").orEmpty()
    fun rememberLimit(day: String) { store?.edit()?.putString("limited-on", day)?.apply() }
    fun cleanupPending(): Boolean = store?.getBoolean("cleanup-pending", false) ?: false
    fun setCleanupPending(value: Boolean) { store?.edit()?.putBoolean("cleanup-pending", value)?.apply() }
    fun selection(): Pair<String, String> = (store?.getString("model", "").orEmpty() to store?.getString("response", "").orEmpty())
    fun rememberSelection(model: String, response: String) {
        val edit = store?.edit() ?: return
        if (model in setOf("lumo-lite", "lumo-max", "apertus-15", "lumo-preview")) edit.putString("model", model)
        if (response in setOf("fast", "thinking")) edit.putString("response", response)
        edit.apply()
        _selection.value = selection()
    }
    fun setDesiredSelection(context: Context, choice: LumoChoice) {
        initialize(context)
        rememberSelection(choice.model, choice.response)
        invalidateProposals()
    }
    fun invalidateProposals() { revision++ }
    fun isEnabled(context: Context): Boolean { initialize(context); return _enabled.value }
    fun setEnabled(context: Context, value: Boolean) {
        initialize(context)
        store!!.edit().putBoolean("enabled", value).apply()
        _enabled.value = value
        if (!value) { org.stypox.dicio.iris.provider.CloudBrain.forgetConversation(); revision++; LumoSession.clearReceipt(); LumoSession.abortAll() }
    }
}
