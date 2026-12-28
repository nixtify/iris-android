package app.iris.agent

import android.content.Context
import org.stypox.dicio.iris.provider.IrisCloudPreferences

/**
 * How much the assistant's model thinks before it answers. One setting, whichever model is chosen; the core turns it into what a request
 * says, with what Venice's catalog lists for the model. Other providers are told nothing. The research model has a setting of its own.
 */
object Thinking {
    /** Only about hard requests, and then as little as the model allows. */
    const val AUTO = "auto"
    /** The default, until a measurement shows that [AUTO] answers better. */
    const val OFF = "off"
    /** As the model does it by itself. */
    const val ON = "on"

    /** The setting: [AUTO], [OFF], [ON] or a level. */
    fun chosen(context: Context): String = IrisCloudPreferences.thinking(context)

    /** What can be chosen for the assistant's model at Venice; empty when it cannot think, or thinks behind its encryption where nobody can tell it. */
    fun choices(context: Context): List<String> {
        val model = IrisCloudPreferences.veniceModel(context)
        if (!IrisCloudPreferences.veniceCanThink(context, model)) return emptyList()
        val levels = IrisCloudPreferences.veniceEfforts(context, model).filter { it != "none" }
        // a model with levels is set by them; an "on" from before it was chosen stays in sight
        val on = listOf(ON).filter { levels.isEmpty() || chosen(context) == ON }
        return listOf(AUTO, OFF) + on + levels
    }

    fun choose(context: Context, value: String) {
        require(value in choices(context))
        IrisCloudPreferences.setThinking(context, value, lost = "")
    }

    /** The level that was set and that the model does not have; "" when nothing was lost. Thinking is off since, until the user chooses again. */
    fun lost(context: Context): String = IrisCloudPreferences.lostThinking(context)

    /**
     * After the model or what the catalog says about it changed: a level it does not have turns into [OFF], and [lost] names it. A model
     * that cannot think has no setting to show that in and is told nothing: the level waits for the next one that can.
     */
    fun settle(context: Context) {
        val model = IrisCloudPreferences.veniceModel(context)
        if (!IrisCloudPreferences.veniceCanThink(context, model)) return
        val levels = IrisCloudPreferences.veniceEfforts(context, model)
        val now = chosen(context)
        if (now !in listOf(AUTO, OFF, ON) && now !in levels) turnOff(context, now)
        else if (lost(context) in levels) IrisCloudPreferences.setThinking(context, now, lost = "")
    }

    /** The model does not have [level]. When the user has chosen something else in the meantime, that stays. */
    fun turnOff(context: Context, level: String) { if (chosen(context) == level) IrisCloudPreferences.setThinking(context, OFF, lost = level) }

    /** The setting for a plain text request outside a conversation, in the words of `complete_plain`: "" sends nothing. [hard]: worth thinking about. */
    fun forText(context: Context, hard: Boolean): String {
        val model = IrisCloudPreferences.veniceModel(context)
        if (!IrisCloudPreferences.veniceCanThink(context, model)) return ""
        val levels = IrisCloudPreferences.veniceEfforts(context, model)
        return when (val chosen = chosen(context)) {
            ON -> ""
            AUTO -> if (!hard) OFF else IrisCloudPreferences.EFFORTS.firstOrNull { it != "none" && it in levels }.orEmpty()
            else -> chosen.takeIf { it in levels } ?: OFF
        }
    }
}
