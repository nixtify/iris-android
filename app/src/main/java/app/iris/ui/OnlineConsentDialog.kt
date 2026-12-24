package app.iris.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.iris.agent.AgentSettings
import app.iris.agent.AiConsent
import app.iris.agent.AiMode
import app.iris.agent.HiddenNames
import app.iris.skills.ContactsService
import com.anisync.android.R
import com.anisync.android.presentation.settings.components.IrisDialog
import org.stypox.dicio.iris.lumo.LumoPreferences
import org.stypox.dicio.iris.provider.CloudProviderId
import org.stypox.dicio.iris.provider.IrisCloudPreferences

/**
 * The question before anything goes to an online AI: which service, what it is sent for this [use], whom it passes that on to. [onAllow] and
 * [onRefuse] are the two buttons; [onLater] is closing the question without an answer, which allows nothing. [billed]: the yes also covers
 * that the service bills the requests.
 */
@Composable
fun OnlineConsentDialog(provider: CloudProviderId, onAllow: () -> Unit, onRefuse: () -> Unit, onLater: () -> Unit = onRefuse, again: Boolean = false, use: AiConsent.Use = AiConsent.Use.ASSISTANT,
    billed: Boolean = false) {
    val context = LocalContext.current
    val name = serviceName(provider)
    // a model that can act takes over as much as the mode says, so the question names it
    val acts = use == AiConsent.Use.ASSISTANT && AgentSettings.limit(context, provider) == null
    val hides = use == AiConsent.Use.ASSISTANT && HiddenNames.active(context, provider)
    var mode by rememberSaveable { mutableStateOf(AiMode.chosen(context)) }
    val research = IrisCloudPreferences.researchProvider(context).takeIf { use == AiConsent.Use.ASSISTANT && it != provider }
    IrisDialog(
        title = stringResource(R.string.ai_consent_title, name),
        confirmLabel = stringResource(R.string.ai_consent_allow), cancelLabel = stringResource(R.string.ai_consent_refuse), confirmEnabled = true,
        onConfirm = { if (acts) AiMode.choose(context, mode); onAllow() }, onDismiss = onLater, onCancel = onRefuse,
    ) {
        if (again) Paragraph(stringResource(R.string.ai_consent_again))
        Paragraph(stringResource(when {
            use == AiConsent.Use.RESEARCH -> R.string.ai_consent_what_research
            provider == CloudProviderId.LUMO -> R.string.ai_consent_what_lumo
            else -> R.string.ai_consent_what
        }, name))
        Paragraph(stringResource(when {
            !hides -> R.string.ai_consent_clear_text
            ContactsService(context).permitted -> R.string.ai_consent_names_hidden
            else -> R.string.ai_consent_places_hidden
        }))
        if (research != null) Paragraph(stringResource(R.string.ai_consent_research, serviceName(research)))
        // it is asked without the core, also when it is the same service
        if (hides && IrisCloudPreferences.researchProvider(context) != null) Paragraph(stringResource(R.string.ai_consent_research_names))
        if (CloudProviderId.OPENROUTER in listOf(provider, research)) Paragraph(stringResource(R.string.ai_consent_passes_openrouter))
        if (billed) Paragraph(stringResource(R.string.setup_ai_billed, name))
        if (acts) AiModeInQuestion(mode) { mode = it }
        Paragraph(stringResource(R.string.ai_consent_off))
    }
}

/**
 * Asks someone who agreed to an earlier version's text once more, when they open the conversation. Yes keeps the online AI on, no turns it off;
 * until there is an answer nothing is sent.
 */
@Composable
fun OnlineConsentRenewal() {
    val context = LocalContext.current
    var provider by rememberSaveable { mutableStateOf<CloudProviderId?>(null) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { provider = AiConsent.renewal(context) }
    provider?.let { asked ->
        OnlineConsentDialog(asked, again = true,
            onAllow = { AiConsent.giveWithResearch(context, asked); provider = null },
            onRefuse = { LumoPreferences.setEnabled(context, false); AiConsent.withdraw(context); provider = null },
            onLater = { provider = null })
    }
}

@Composable
private fun Paragraph(text: String) = Text(text, style = MaterialTheme.typography.bodyMedium)

/** The service as the question names it; a server of the user's own by its address. */
@Composable
internal fun serviceName(provider: CloudProviderId): String = when (provider) {
    CloudProviderId.OPENROUTER -> stringResource(R.string.ai_provider_openrouter)
    CloudProviderId.LUMO -> stringResource(R.string.ai_provider_lumo)
    CloudProviderId.VENICE -> stringResource(R.string.ai_provider_venice)
    CloudProviderId.CUSTOM -> {
        val address = AiConsent.ownServer(LocalContext.current)
        if (address == null) stringResource(R.string.ai_consent_own_server) else stringResource(R.string.ai_consent_own_server_at, address)
    }
}
