package app.iris.agent

import android.content.SharedPreferences
import app.iris.agent.AgentSettings.Mode

/**
 * Brings what earlier versions stored about the online AI into today's form. Each step runs once; [KEY] keeps how far this phone is.
 * A new install has nothing to bring over and only notes the version.
 */
internal object AiSettingsMigration {
    const val VERSION = 1
    private const val KEY = "settings-version"

    private const val LEVEL = "ai-level"
    private const val MODEL = "venice-model"
    /** The model Iris used at Venice until version 1 when the user had picked none. */
    private const val EARLIER_DEFAULT = "e2ee-gemma-4-26b-a4b-uncensored-p"

    fun run(store: SharedPreferences) {
        if (store.getInt(KEY, 0) >= VERSION) return
        store.edit().apply {
            // the slider "AI use" with its four steps became four modes; whoever never moved it gets the default
            if (store.contains(LEVEL)) putString("ai-mode", modeOf(store.getInt(LEVEL, 2)).id)
            remove(LEVEL)
            // a switch of an even earlier version, without effect since
            remove("cloud-first")
            // approving its runtime was a decision for this encrypted model: it does not turn into one without encryption by itself
            if (!store.contains(MODEL) && !store.getString("venice-trust-$EARLIER_DEFAULT", "").isNullOrBlank()) putString(MODEL, EARLIER_DEFAULT)
            putInt(KEY, VERSION)
        }.apply()
    }

    /** The mode that does what the step did. */
    private fun modeOf(level: Int): Mode = when (level) { 1, 2 -> Mode.BALANCED; 3 -> Mode.AI_FIRST; else -> Mode.MOSTLY_AI }
}
