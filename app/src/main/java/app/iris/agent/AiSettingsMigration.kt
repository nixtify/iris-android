package app.iris.agent

import android.content.SharedPreferences
import app.iris.agent.AgentSettings.Mode
import org.stypox.dicio.iris.provider.VeniceClient

/**
 * Brings what earlier versions stored about the online AI into today's form. Each step runs once; [KEY] keeps how far this phone is.
 * A new install has nothing to bring over and only notes the version.
 */
internal object AiSettingsMigration {
    const val VERSION = 2
    private const val KEY = "settings-version"

    private const val LEVEL = "ai-level"
    private const val MODEL = "venice-model"
    /** The model Iris used at Venice until version 1 when the user had picked none. */
    private const val EARLIER_DEFAULT = "e2ee-gemma-4-26b-a4b-uncensored-p"

    fun run(store: SharedPreferences) {
        val before = store.getInt(KEY, 0)
        if (before >= VERSION) return
        if (before < 1) modes(store)
        if (before < 2) thinking(store)
        store.edit().putInt(KEY, VERSION).apply()
    }

    private fun modes(store: SharedPreferences) = store.edit().apply {
        // the slider "AI use" with its four steps became four modes; whoever never moved it gets the default
        if (store.contains(LEVEL)) putString("ai-mode", modeOf(store.getInt(LEVEL, 2)).id)
        remove(LEVEL)
        // a switch of an even earlier version, without effect since
        remove("cloud-first")
        // approving its runtime was a decision for this encrypted model: it does not turn into one without encryption by itself
        if (!store.contains(MODEL) && !store.getString("venice-trust-$EARLIER_DEFAULT", "").isNullOrBlank()) putString(MODEL, EARLIER_DEFAULT)
    }.apply()

    /**
     * Until version 2 each model at Venice had a value of its own. The one of the assistant's model becomes the setting; "" was the model's own
     * way. A research model keeps its value where it is. Whoever never set one gets the default, off, as before.
     */
    private fun thinking(store: SharedPreferences) {
        val model = store.getString(MODEL, null) ?: VeniceClient.DEFAULT_MODEL
        val old = store.getString("venice-reasoning-$model", null) ?: return
        val levels = store.getString("venice-efforts-$model", "").orEmpty().split(',')
        store.edit().putString("thinking", when (old) { "" -> Thinking.ON; in levels -> old; else -> Thinking.OFF }).apply()
    }

    /** The mode that does what the step did. */
    private fun modeOf(level: Int): Mode = when (level) { 1, 2 -> Mode.BALANCED; 3 -> Mode.AI_FIRST; else -> Mode.MOSTLY_AI }
}
