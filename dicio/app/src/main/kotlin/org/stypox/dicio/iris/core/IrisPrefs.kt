package org.stypox.dicio.iris.core

import android.content.Context
import android.content.SharedPreferences
import org.stypox.dicio.iris.agent.Persona
import org.stypox.dicio.iris.agent.PersonaStyle

/**
 * All Iris AI settings in one app-private store. Cloud settings are opt-in and default to off.
 * The API key is stored app-private (not encrypted at rest beyond Android file-based encryption).
 */
class IrisPrefs(context: Context) {
    private val p: SharedPreferences = context.applicationContext.getSharedPreferences("iris-ai", Context.MODE_PRIVATE)

    var assistantName: String
        get() = p.getString("assistantName", "Iris") ?: "Iris"
        set(v) = p.edit().putString("assistantName", v.take(40)).apply()
    var userName: String
        get() = p.getString("userName", "") ?: ""
        set(v) = p.edit().putString("userName", v.take(60)).apply()
    var style: PersonaStyle
        get() = PersonaStyle.from(p.getString("style", null))
        set(v) = p.edit().putString("style", v.name).apply()
    var customInstructions: String
        get() = p.getString("custom", "") ?: ""
        set(v) = p.edit().putString("custom", v.take(1500)).apply()

    fun persona() = Persona(assistantName, userName, style, customInstructions)

    /** Id of the selected catalog model, or [CUSTOM_ID] for an imported file. */
    var selectedModel: String
        get() = p.getString("model", ModelCatalog.DEFAULT.id) ?: ModelCatalog.DEFAULT.id
        set(v) = p.edit().putString("model", v).apply()
    var useGpu: Boolean
        get() = p.getBoolean("gpu", true)
        set(v) = p.edit().putBoolean("gpu", v).apply()

    /** Template for an imported custom model file. */
    var customTemplate: String
        get() = p.getString("customTemplate", "CHATML") ?: "CHATML"
        set(v) = p.edit().putString("customTemplate", v).apply()

    /** Runtime of an imported custom file: LITERT_LM (.litertlm) or MEDIAPIPE (.task). */
    var customRuntime: String
        get() = p.getString("customRuntime", "LITERT_LM") ?: "LITERT_LM"
        set(v) = p.edit().putString("customRuntime", v).apply()

    /** Trivial, unambiguous commands (flashlight, media keys, time) skip the language model. */
    var fastCommands: Boolean
        get() = p.getBoolean("fast", false)
        set(v) = p.edit().putBoolean("fast", v).apply()

    /** After an answer that asks a question, the microphone opens again. */
    var keepListening: Boolean
        get() = p.getBoolean("keepListening", true)
        set(v) = p.edit().putBoolean("keepListening", v).apply()

    var cloudEnabled: Boolean
        get() = p.getBoolean("cloud", false)
        set(v) = p.edit().putBoolean("cloud", v).apply()
    var cloudUrl: String
        get() = p.getString("cloudUrl", "https://api.openai.com/v1") ?: ""
        set(v) = p.edit().putString("cloudUrl", v.trim()).apply()
    var cloudKey: String
        get() = p.getString("cloudKey", "") ?: ""
        set(v) = p.edit().putString("cloudKey", v.trim()).apply()
    var cloudModel: String
        get() = p.getString("cloudModel", "") ?: ""
        set(v) = p.edit().putString("cloudModel", v.trim()).apply()

    var onboardingShown: Boolean
        get() = p.getBoolean("onboarding", false)
        set(v) = p.edit().putBoolean("onboarding", v).apply()

    companion object { const val CUSTOM_ID = "custom" }
}
