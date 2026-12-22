package app.iris.agent

import android.content.Context
import app.iris.agent.AgentSettings.Mode
import org.stypox.dicio.iris.provider.IrisCloudPreferences

/**
 * The mode the user chose under "AI assistant": who answers, the online AI or the phone. Before anybody chooses it is "Only AI". It
 * only counts once there is a yes and a model that can act ([AgentSettings.mode]).
 */
object AiMode {
    /** What the settings offer, in this order. [Mode.LOCAL] is the switched-off online AI, not a choice of its own. */
    val choices = listOf(Mode.ONLY_AI, Mode.MOSTLY_AI, Mode.AI_FIRST, Mode.BALANCED)

    fun chosen(context: Context): Mode = IrisCloudPreferences.mode(context).let { id -> choices.firstOrNull { it.id == id } } ?: Mode.ONLY_AI

    fun choose(context: Context, mode: Mode) {
        require(mode in choices)
        IrisCloudPreferences.setMode(context, mode.id)
    }
}
