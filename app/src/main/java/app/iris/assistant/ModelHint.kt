package app.iris.assistant

import android.content.Context
import app.iris.agent.AgentSettings
import app.iris.agent.AiConsent
import app.iris.agent.NoModel
import app.iris.skills.localized
import com.anisync.android.R
import java.util.Locale
import org.stypox.dicio.iris.lumo.LumoPreferences

/**
 * Said once under an answer when the online AI is on but cannot help the way it used to: the chosen model can only talk, or the user has
 * not yet answered the renewed question. Each of them is said one time, whatever else changes.
 */
internal object ModelHint {
    fun next(context: Context, locale: Locale): String? {
        if (!LumoPreferences.isEnabled(context)) return null
        val (kind, text) = when {
            AiConsent.renewal(context) != null -> "renewal" to R.string.agent_hint_renewal
            else -> when (AgentSettings.noModel(context)) {
                NoModel.LUMO -> "lumo" to R.string.agent_hint_lumo
                NoModel.E2EE -> "e2ee" to R.string.agent_hint_e2ee
                NoModel.NO_TOOLS -> "no-tools" to R.string.agent_hint_no_tools
                NoModel.OFF, NoModel.SETUP, null -> return null
            }
        }
        val prefs = context.applicationContext.getSharedPreferences("iris-hints", Context.MODE_PRIVATE)
        if (prefs.getBoolean(kind, false)) return null
        prefs.edit().putBoolean(kind, true).apply()
        return context.localized(locale).getString(text)
    }
}
