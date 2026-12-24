package app.iris.capabilities.joke

import app.iris.capabilities.Capability
import app.iris.capabilities.HostArgs
import app.iris.capabilities.HostResult
import javax.inject.Inject
import org.json.JSONObject
import org.stypox.dicio.iris.agent.PersonaDefaults
import org.stypox.dicio.iris.agent.Situation

/** One of Iris's own jokes, for whoever tells it. */
internal class JokeTell @Inject constructor() : Capability {
    override val action = "joke.tell"
    override val endsWithTurn = true

    override suspend fun run(args: HostArgs): HostResult =
        PersonaDefaults.pack(if (args.locale.language == "de") "de" else "en").render(Situation.SMALLTALK_JOKE, emptyMap())
            ?.let { HostResult.Ok(JSONObject().put("text", it)) } ?: HostResult.Failed(HostResult.Code.FAILED)
}
