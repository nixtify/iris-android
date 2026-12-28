package app.iris.capabilities.research

import android.content.Context
import app.iris.agent.AiConsent
import app.iris.capabilities.Capability
import app.iris.capabilities.HostArgs
import app.iris.capabilities.HostResult
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlin.time.Duration.Companion.minutes
import org.json.JSONObject
import org.stypox.dicio.iris.provider.CloudBrain
import org.stypox.dicio.iris.provider.IrisCloudPreferences

/** A question of knowledge to the research AI. It gets the bare question, no memory and no conversation, and needs a yes of its own. */
internal class ResearchAsk @Inject constructor(@ApplicationContext private val context: Context) : Capability {
    override val action = "research.ask"
    override val endsWithTurn = true
    /** Every research AI has a shorter limit of its own; Lumo's page may have to open first. */
    override val limit = 3.minutes

    override suspend fun run(args: HostArgs): HostResult {
        val provider = IrisCloudPreferences.researchProvider(context) ?: return HostResult.Failed(HostResult.Code.UNAVAILABLE)
        if (!AiConsent.givenForResearch(context, provider)) return HostResult.Failed(HostResult.Code.DENIED)
        return try {
            HostResult.Ok(JSONObject().put("answer", CloudBrain.research(context, args.required("question"), args.locale.language)))
        } catch (e: Exception) {
            if (CloudBrain.notSetUp(e)) HostResult.Failed(HostResult.Code.UNAVAILABLE) else throw e
        }
    }
}
