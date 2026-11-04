package com.anisync.android.presentation.onboarding

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anisync.android.R
import com.anisync.android.presentation.onboarding.components.OnboardingBody
import com.anisync.android.presentation.onboarding.components.OnboardingColumn
import com.anisync.android.presentation.onboarding.components.OnboardingHeadline
import com.anisync.android.presentation.onboarding.components.OnboardingNote
import com.anisync.android.presentation.onboarding.components.OnboardingPrimaryButton
import com.anisync.android.presentation.onboarding.components.OnboardingStepHeader
import com.anisync.android.presentation.onboarding.components.onboardingColumn
import com.anisync.android.presentation.onboarding.components.onboardingMargin
import com.anisync.android.presentation.util.AppMotion
import com.anisync.android.ui.theme.decorativeAvatarShape
import java.util.Locale

private const val TOTAL_STEPS = 4

/**
 * First-run setup, built on AniSync's onboarding chrome (step header, headline, primary button, step
 * transitions). It asks for what Iris needs to work: a speech model, a voice, the microphone, and offers
 * the optional online AI. Every step can be skipped and finished later in Settings.
 */
@Composable
fun OnboardingScreen(
    onFinished: (OnboardingTarget?) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: OnboardingViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()

    fun granted(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    fun refresh() = viewModel.refreshPermissions(
        mic = granted(Manifest.permission.RECORD_AUDIO),
        notifications = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || granted(Manifest.permission.POST_NOTIFICATIONS),
    )
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh() }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh() }
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh() }

    var tick by androidx.compose.runtime.mutableIntStateOf(0)
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }
    val calendarLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { tick++ }
    val contactsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }
    val contactsGranted = remember(tick) { granted(Manifest.permission.READ_CONTACTS) }
    val calendarGranted = remember(tick) { granted(Manifest.permission.READ_CALENDAR) && granted(Manifest.permission.WRITE_CALENDAR) }
    val listenerGranted = remember(tick) {
        androidx.core.app.NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
    }

    BackHandler(enabled = state.step != OnboardingStep.WELCOME) { viewModel.back() }

    val finish = { viewModel.finish(); onFinished(null) }
    val finishTo = { t: OnboardingTarget -> viewModel.finish(); onFinished(t) }

    Box(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val motion = AppMotion.rememberOffsetSpatialSpec()
        AnimatedContent(
            targetState = state.step,
            transitionSpec = {
                val dir = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                (slideInHorizontally(motion) { w -> dir * w / 4 } + fadeIn(tween(200, delayMillis = 40)))
                    .togetherWith(slideOutHorizontally(motion) { w -> -dir * w / 4 } + fadeOut(tween(140)))
                    .using(SizeTransform(clip = false))
            },
            label = "OnboardingStep",
        ) { step ->
            when (step) {
                OnboardingStep.WELCOME -> WelcomeStep(onStart = viewModel::next)
                OnboardingStep.LISTEN -> StepScaffold(
                    index = 1,
                    title = stringResource(R.string.onb_listen_title),
                    body = stringResource(R.string.onb_listen_body),
                    onSkip = viewModel::next,
                    onBack = viewModel::back,
                    primaryText = stringResource(R.string.onboarding_continue),
                    onPrimary = viewModel::next,
                ) {
                    state.listenOffer?.let { o ->
                        ModelCard(
                            icon = Icons.Outlined.Mic,
                            name = o.engine.displayName,
                            sizeBytes = o.engine.sizeBytes,
                            installed = o.installed,
                            downloading = o.downloading,
                            progress = o.progress,
                            failed = o.failed,
                            onDownload = viewModel::downloadListen,
                        )
                    }
                    androidx.compose.material3.TextButton(onClick = { finishTo(OnboardingTarget.SPEECH_MODELS) }) { Text(stringResource(R.string.onb_other_models)) }
                    OnboardingNote(stringResource(R.string.onb_models_note))
                }
                OnboardingStep.SPEAK -> StepScaffold(
                    index = 2,
                    title = stringResource(R.string.onb_speak_title),
                    body = stringResource(R.string.onb_speak_body),
                    onSkip = viewModel::next,
                    onBack = viewModel::back,
                    primaryText = stringResource(R.string.onboarding_continue),
                    onPrimary = viewModel::next,
                ) {
                    val offer = state.speakOffer
                    if (offer != null) {
                        ModelCard(
                            icon = Icons.Outlined.RecordVoiceOver,
                            name = offer.engine.displayName,
                            sizeBytes = offer.engine.downloadSizeBytes,
                            installed = offer.installed,
                            downloading = offer.downloading,
                            progress = offer.progress,
                            failed = offer.failed,
                            onDownload = viewModel::downloadSpeak,
                        )
                    }
                    androidx.compose.material3.TextButton(onClick = { finishTo(OnboardingTarget.VOICE_ENGINES) }) { Text(stringResource(R.string.onb_other_models)) }
                    OnboardingNote(stringResource(R.string.onb_voice_note))
                }
                OnboardingStep.PERMISSIONS -> StepScaffold(
                    index = 3,
                    title = stringResource(R.string.onb_perm_title),
                    body = stringResource(R.string.onb_perm_body),
                    onSkip = viewModel::next,
                    onBack = viewModel::back,
                    primaryText = stringResource(R.string.onboarding_continue),
                    onPrimary = viewModel::next,
                ) {
                    PermissionCard(
                        icon = Icons.Outlined.Mic,
                        title = stringResource(R.string.onb_perm_mic),
                        desc = stringResource(R.string.onb_perm_mic_desc),
                        granted = state.micGranted,
                        onAllow = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        PermissionCard(
                            icon = Icons.Outlined.Notifications,
                            title = stringResource(R.string.onb_perm_notifications),
                            desc = stringResource(R.string.onb_perm_notifications_desc),
                            granted = state.notificationsGranted,
                            onAllow = { notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                        )
                    }
                    PermissionCard(
                        icon = Icons.Outlined.CalendarMonth,
                        title = stringResource(R.string.onb_perm_calendar),
                        desc = stringResource(R.string.onb_perm_calendar_desc),
                        granted = calendarGranted,
                        onAllow = { calendarLauncher.launch(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)) },
                    )
                    PermissionCard(
                        icon = Icons.Outlined.Contacts,
                        title = stringResource(R.string.services_contacts),
                        desc = stringResource(R.string.onb_perm_contacts_desc),
                        granted = contactsGranted,
                        onAllow = { contactsLauncher.launch(Manifest.permission.READ_CONTACTS) },
                    )
                    PermissionCard(
                        icon = Icons.Outlined.NotificationsActive,
                        title = stringResource(R.string.onb_perm_listener),
                        desc = stringResource(R.string.onb_perm_listener_desc),
                        granted = listenerGranted,
                        onAllow = { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) },
                    )
                    OnboardingNote(stringResource(R.string.onb_perm_more))
                }
                OnboardingStep.AI -> StepScaffold(
                    index = 4,
                    title = stringResource(R.string.onb_ai_title),
                    body = stringResource(R.string.onb_ai_body),
                    onSkip = viewModel::next,
                    onBack = viewModel::back,
                    primaryText = stringResource(R.string.onb_ai_later),
                    onPrimary = viewModel::next,
                ) {
                    InfoCard(Icons.Outlined.AutoAwesome, stringResource(R.string.ai_provider_openrouter), stringResource(R.string.ai_provider_openrouter_desc), stringResource(R.string.onb_ai_setup)) { finishTo(OnboardingTarget.AI) }
                    InfoCard(Icons.Outlined.AutoAwesome, stringResource(R.string.ai_provider_lumo), stringResource(R.string.ai_provider_lumo_desc), stringResource(R.string.onb_ai_setup)) { finishTo(OnboardingTarget.AI) }
                    OnboardingNote(stringResource(R.string.onb_ai_note))
                }
                OnboardingStep.DONE -> DoneStep(
                    listenReady = state.listenOffer?.installed == true,
                    speakReady = state.speakOffer?.installed == true,
                    micReady = state.micGranted,
                    onFinish = finish,
                )
            }
        }
    }
}

/** Shared layout of the middle steps: progress header, headline, body, the step's cards, primary button. */
@Composable
private fun StepScaffold(
    index: Int,
    title: String,
    body: String,
    onSkip: () -> Unit,
    onBack: () -> Unit,
    primaryText: String,
    onPrimary: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val margin = onboardingMargin()
    Column(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
        OnboardingStepHeader(
            step = index,
            total = TOTAL_STEPS,
            onSkip = onSkip,
            onBack = onBack,
            modifier = Modifier.onboardingColumn().padding(horizontal = margin).padding(top = 8.dp),
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .onboardingColumn()
                .padding(horizontal = margin)
                .padding(top = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            OnboardingHeadline(title)
            OnboardingBody(body)
            Spacer(Modifier.height(4.dp))
            content()
        }
        OnboardingPrimaryButton(
            text = primaryText,
            onClick = onPrimary,
            modifier = Modifier.onboardingColumn().padding(horizontal = margin).padding(bottom = 16.dp),
        )
    }
}

@Composable
private fun WelcomeStep(onStart: () -> Unit) {
    val margin = onboardingMargin()
    // The mark springs in, then the copy follows: one bouncy entrance, played once per visit.
    val pop = remember { Animatable(0f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessLow)) }
    Column(
        modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = margin),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier.weight(1f).onboardingColumn(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                shape = decorativeAvatarShape(),
                modifier = Modifier
                    .size(160.dp)
                    .graphicsLayer {
                        val s = 0.3f + 0.7f * pop.value
                        scaleX = s; scaleY = s
                        rotationZ = (1f - pop.value) * -40f
                    },
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Icon(Icons.Outlined.Mic, null, Modifier.size(72.dp))
                }
            }
            Spacer(Modifier.height(32.dp))
            Text(
                stringResource(R.string.onb_welcome_title),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer { alpha = pop.value },
            )
            Spacer(Modifier.height(12.dp))
            OnboardingBody(
                stringResource(R.string.onb_welcome_body),
                modifier = Modifier.graphicsLayer { alpha = pop.value },
            )
        }
        OnboardingPrimaryButton(
            text = stringResource(R.string.onb_welcome_cta),
            onClick = onStart,
            modifier = Modifier.padding(bottom = 16.dp),
        )
    }
}

@Composable
private fun DoneStep(listenReady: Boolean, speakReady: Boolean, micReady: Boolean, onFinish: () -> Unit) {
    val margin = onboardingMargin()
    Column(modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = margin)) {
        Column(
            modifier = Modifier.weight(1f).onboardingColumn(),
            verticalArrangement = Arrangement.Center,
        ) {
            OnboardingHeadline(stringResource(R.string.onb_done_title))
            Spacer(Modifier.height(8.dp))
            OnboardingBody(stringResource(R.string.onb_done_body))
            Spacer(Modifier.height(24.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusRow(stringResource(R.string.onb_done_listen), listenReady)
                StatusRow(stringResource(R.string.onb_done_speak), speakReady)
                StatusRow(stringResource(R.string.onb_done_mic), micReady)
            }
            Spacer(Modifier.height(16.dp))
            OnboardingNote(stringResource(R.string.onb_done_note))
        }
        OnboardingPrimaryButton(
            text = stringResource(R.string.onb_done_cta),
            onClick = onFinish,
            modifier = Modifier.onboardingColumn().padding(bottom = 16.dp),
        )
    }
}

@Composable
private fun StatusRow(label: String, ready: Boolean) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(
                Icons.Filled.CheckCircle, null,
                tint = if (ready) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
            )
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.titleSmall)
                Text(
                    stringResource(if (ready) R.string.onb_done_ready else R.string.onb_done_later),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ModelCard(
    icon: ImageVector,
    name: String,
    sizeBytes: Long,
    installed: Boolean,
    downloading: Boolean,
    progress: Float?,
    failed: Boolean,
    onDownload: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.extraLarge, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f)) {
                    Text(name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${(sizeBytes / 1_000_000L).coerceAtLeast(1)} MB · " + stringResource(R.string.speech_recommended),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (installed) Icon(Icons.Filled.CheckCircle, stringResource(R.string.speech_state_installed), tint = MaterialTheme.colorScheme.primary)
            }
            when {
                installed -> Text(stringResource(R.string.speech_state_installed), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                downloading -> {
                    if (progress != null) LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    else LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(stringResource(R.string.speech_state_downloading), style = MaterialTheme.typography.labelMedium)
                }
                else -> {
                    if (failed) Text(stringResource(R.string.speech_state_failed), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(onClick = onDownload) {
                        Icon(Icons.Outlined.CloudDownload, null, Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text(stringResource(R.string.speech_download))
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionCard(icon: ImageVector, title: String, desc: String, granted: Boolean, onAllow: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.extraLarge, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (granted) Icon(Icons.Filled.CheckCircle, stringResource(R.string.onb_perm_granted), tint = MaterialTheme.colorScheme.primary)
            else OutlinedButton(onClick = onAllow) { Text(stringResource(R.string.onb_perm_allow)) }
        }
    }
}

@Composable
private fun InfoCard(icon: ImageVector, title: String, body: String, action: String? = null, onAction: () -> Unit = {}) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.extraLarge, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (action != null) OutlinedButton(onClick = onAction) { Text(action) }
        }
    }
}

/** Where first-run setup hands over to: a settings page that finishes what the step only started. */
enum class OnboardingTarget { SPEECH_MODELS, VOICE_ENGINES, AI }
