package org.stypox.dicio.iris.core

import android.content.Context
import android.content.SharedPreferences
import org.stypox.dicio.iris.agent.PersonaStyle

/** Iris settings in one app-private store. */
class IrisPrefs(context: Context) {
    private val p: SharedPreferences = context.applicationContext.getSharedPreferences("iris-ai", Context.MODE_PRIVATE)

    /** Built-in style, used when no imported personality is selected. */
    var style: PersonaStyle
        get() = PersonaStyle.from(p.getString("style", null))
        set(v) = p.edit().putString("style", v.name).apply()

    /** Id of the selected imported personality, or null for the built-in style. */
    var personaPackId: String?
        get() = p.getString("personaPack", null)
        set(v) = p.edit().putString("personaPack", v).apply()

    var onboardingShown: Boolean
        get() = p.getBoolean("onboarding", false)
        set(v) = p.edit().putBoolean("onboarding", v).apply()

    var unifiedSetupDone: Boolean
        get() = p.getBoolean("unified-setup-done", false)
        set(value) { p.edit().putBoolean("unified-setup-done", value).apply() }
    var setupStage: Int
        get() = p.getInt("setup-stage", 0).coerceIn(0, 5)
        set(value) { p.edit().putInt("setup-stage", value.coerceIn(0, 5)).apply() }
}
