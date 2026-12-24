package com.anisync.android.presentation.onboarding

import android.Manifest
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.iris.agent.KeyState
import app.iris.agent.NoModel
import app.iris.local.RingAccess
import app.iris.local.RingObstacle
import com.anisync.android.R
import com.anisync.android.presentation.components.orion.OrionCtaButton
import com.anisync.android.presentation.onboarding.components.OnboardingBody
import com.anisync.android.presentation.onboarding.components.OnboardingHeadline
import com.anisync.android.presentation.onboarding.components.OnboardingNote
import com.anisync.android.presentation.onboarding.components.onboardingColumn
import com.anisync.android.presentation.onboarding.components.onboardingMargin
import com.anisync.android.presentation.settings.SettingsGroup
import com.anisync.android.presentation.settings.SettingsItem
import com.anisync.android.presentation.settings.SettingsSectionLabel
import com.anisync.android.presentation.settings.ai.AiProviderUiState
import com.anisync.android.presentation.settings.ai.providerName
import org.stypox.dicio.iris.lumo.LumoSession
import org.stypox.dicio.iris.provider.CloudProviderId

/** One line of the last page: [works], or what keeps it from working in [detail]; a tap goes to where it is set. */
internal class SetupRow(val title: Int, val works: Boolean, val detail: String, val onOpen: () -> Unit)

/** The last page: what works, what is off or still open, and what Iris can use besides. */
@Composable
internal fun DonePage(state: OnboardingUiState, ai: AiProviderUiState, onOpen: (OnboardingTarget) -> Unit, onRing: () -> Unit, onFinish: () -> Unit, onResume: () -> Unit = {}) {
    val context = LocalContext.current
    val microphone = rememberPermissionAsk(Manifest.permission.RECORD_AUDIO)
    var obstacles by remember { mutableStateOf(RingAccess(context).obstacles()) }
    var assistant by remember { mutableStateOf(isAssistant(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { obstacles = RingAccess(context).obstacles(); assistant = isAssistant(context); onResume() }
    DoneStep(
        listOf(
            aiRow(ai) { onOpen(OnboardingTarget.AI) },
            listenRow(state, microphone.granted) { if (microphone.granted) onOpen(OnboardingTarget.SPEECH) else microphone.ask() },
            speakRow(state) { onOpen(OnboardingTarget.VOICE) },
            ringRow(obstacles, onRing),
            SetupRow(R.string.setup_assistant, assistant, stringResource(if (assistant) R.string.setup_assistant_on else R.string.setup_assistant_off)) { openAssistantChoice(context) },
        ),
        onFinish,
    ) {
        val calendar = rememberPermissionAsk(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
        val contacts = rememberPermissionAsk(Manifest.permission.READ_CONTACTS)
        // asking for this permission never places a call; Iris calls only after "call X" was said
        val call = rememberPermissionAsk(Manifest.permission.CALL_PHONE)
        // these three are asked for here, because no card in the chat asks for them when they are missing
        PermissionCard(Icons.Outlined.CalendarMonth, stringResource(R.string.onb_perm_calendar), stringResource(R.string.onb_perm_calendar_desc), calendar.granted, refused = calendar.refused, onAllow = calendar.ask)
        PermissionCard(Icons.Outlined.Contacts, stringResource(R.string.services_contacts), stringResource(R.string.onb_perm_contacts_desc), contacts.granted, refused = contacts.refused, onAllow = contacts.ask)
        PermissionCard(Icons.Outlined.Call, stringResource(R.string.onb_done_call), stringResource(R.string.onb_perm_call_desc), call.granted, refused = call.refused, onAllow = call.ask)
        SettingsGroup {
            SettingsItem(stringResource(R.string.setup_services), { onOpen(OnboardingTarget.SERVICES) }, icon = Icons.Outlined.Extension, subtitle = stringResource(R.string.setup_services_desc),
                trailingContent = { Icon(Icons.AutoMirrored.Outlined.ArrowForward, null) })
        }
    }
}

@Composable
internal fun DoneStep(rows: List<SetupRow>, onFinish: () -> Unit, offers: @Composable () -> Unit = {}) {
    val margin = onboardingMargin()
    val title = stringResource(R.string.setup_done_title)
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = margin).semantics { paneTitle = title }) {
        Column(Modifier.weight(1f).onboardingColumn().verticalScroll(rememberScrollState()).padding(top = 32.dp, bottom = 8.dp)) {
            OnboardingHeadline(title)
            OnboardingBody(stringResource(R.string.setup_done_body), Modifier.padding(top = 8.dp))
            // two groups with a name each, so that nothing hangs on a colour or an icon
            Rows(R.string.setup_done_works, rows.filter { it.works })
            Rows(R.string.setup_done_open, rows.filterNot { it.works })
            SettingsSectionLabel(stringResource(R.string.setup_done_more))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { offers() }
            OnboardingNote(stringResource(R.string.onb_done_note), Modifier.padding(top = 16.dp))
        }
        OrionCtaButton(stringResource(R.string.onb_done_cta), onFinish, Modifier.onboardingColumn().padding(top = 8.dp, bottom = 16.dp))
    }
}

@Composable
private fun Rows(label: Int, rows: List<SetupRow>) {
    if (rows.isEmpty()) return
    SettingsSectionLabel(stringResource(label))
    SettingsGroup {
        rows.forEach { SettingsItem(stringResource(it.title), it.onOpen, icon = if (it.works) Icons.Outlined.CheckCircle else Icons.Outlined.RemoveCircleOutline, subtitle = it.detail) }
    }
}

@Composable
private fun aiRow(ai: AiProviderUiState, onOpen: () -> Unit): SetupRow {
    val lumo by LumoSession.connection.collectAsStateWithLifecycle()
    val problem = aiProblem(ai, lumo.pageReady)
    return SetupRow(R.string.onb_done_ai, problem == null, if (problem != null) stringResource(problem) else providerName(ai.provider), onOpen)
}

/** Why the online AI does not answer, or why nobody knows yet whether it does; null: it does. What is wrong with the key says more than that something is missing. */
private fun aiProblem(ai: AiProviderUiState, lumoSignedIn: Boolean): Int? {
    if (ai.noModel == NoModel.OFF) return R.string.setup_ai_off
    if (ai.provider == CloudProviderId.LUMO) return if (lumoSignedIn) null else R.string.setup_lumo_signed_out
    val key = ai.checkOf(ai.provider)
    return when {
        key == KeyState.REFUSED -> R.string.setup_key_refused
        key == KeyState.NO_CREDIT -> R.string.setup_key_no_credit
        key == KeyState.OFFLINE -> R.string.setup_key_offline
        ai.ready -> when (key) {
            KeyState.VALID -> null
            KeyState.CHECKING -> R.string.setup_key_checking
            else -> if (ai.provider == CloudProviderId.CUSTOM && !ai.customKeySet) R.string.setup_server_unchecked else R.string.setup_key_unchecked
        }
        ai.provider == CloudProviderId.VENICE && ai.noModel == NoModel.E2EE && ai.veniceTrust.isBlank() -> R.string.venice_trust_missing
        else -> R.string.ai_mode_waits
    }
}

@Composable
private fun listenRow(state: OnboardingUiState, microphone: Boolean, onOpen: () -> Unit) = SetupRow(
    R.string.onb_done_listen, state.listenAvailable && microphone && state.listenCheck != SetupCheck.FAILED,
    stringResource(when {
        !state.listenAvailable -> R.string.speech_services_none
        !microphone -> R.string.setup_no_microphone
        else -> tested(state.listenCheck)
    }), onOpen,
)

@Composable
private fun speakRow(state: OnboardingUiState, onOpen: () -> Unit) = SetupRow(
    R.string.onb_done_speak, state.speakAvailable && state.speakCheck != SetupCheck.FAILED,
    stringResource(if (state.speakAvailable) tested(state.speakCheck) else R.string.speech_services_none), onOpen,
)

private fun tested(check: SetupCheck): Int = when (check) {
    SetupCheck.SUCCESS -> R.string.setup_test_ok
    SetupCheck.FAILED -> R.string.setup_test_failed
    else -> R.string.setup_selected_unchecked
}

@Composable
private fun ringRow(obstacles: List<RingObstacle>, onOpen: () -> Unit) = SetupRow(
    R.string.onb_done_notifications, obstacles.isEmpty(),
    stringResource(when (obstacles.firstOrNull()) {
        null -> R.string.setup_ring_ok
        RingObstacle.NOTIFICATIONS -> R.string.ring_reason_notifications
        RingObstacle.CHANNEL -> R.string.ring_reason_channel
        RingObstacle.SOUND -> R.string.ring_reason_soundless
        RingObstacle.BATTERY -> R.string.setup_ring_late
        RingObstacle.EXACT_ALARMS -> R.string.ring_reason_exact
    }), onOpen,
)
