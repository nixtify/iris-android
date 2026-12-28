package app.iris.capabilities.flashlight

import android.content.Context
import app.iris.assistant.ChatCard
import app.iris.assistant.StatusKind
import app.iris.capabilities.Capability
import app.iris.capabilities.HostArgs
import app.iris.capabilities.HostResult
import app.iris.skills.SystemService
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import org.stypox.dicio.iris.agent.PersonaDefaults
import org.stypox.dicio.iris.agent.Situation

/** Switches the flashlight. Success means that Android accepted it. */
internal class FlashlightSet @Inject constructor(@ApplicationContext private val context: Context) : Capability {
    override val action = "flashlight.set"

    override suspend fun run(args: HostArgs): HostResult {
        val system = SystemService(context)
        val on = args.flag("on")
        if (!system.hasFlashlight()) return HostResult.Failed(HostResult.Code.UNAVAILABLE)
        if (!system.setFlashlight(on)) return HostResult.Failed(HostResult.Code.UNAVAILABLE)
        val label = PersonaDefaults.pack(args.locale.language).render(if (on) Situation.FLASHLIGHT_ON else Situation.FLASHLIGHT_OFF, emptyMap()).orEmpty()
        return HostResult.Ok(cards = listOf(ChatCard.Status(if (on) StatusKind.FLASHLIGHT_ON else StatusKind.FLASHLIGHT_OFF, label)))
    }
}
