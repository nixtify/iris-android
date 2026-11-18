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
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.AddCircle
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.RecordVoiceOver
import com.anisync.android.presentation.components.orion.*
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

private const val TOTAL_STEPS = 5

/**
 * First-run setup, built on AniSync's onboarding chrome (step header, headline, primary button, step
 * transitions). It asks for what Iris needs to work: a speech model, a voice, the microphone, and offers
 * the optional online AI. Every step can be skipped and finished later in Settings.
 */
@Composable
fun OnboardingScreen(
    onFinished: (OnboardingTarget?) -> Unit,
    /** Opens a settings page from the welcome flow WITHOUT ending it: going back returns to the step the user was on. */
    onOpen: (OnboardingTarget) -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: OnboardingViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val models: com.anisync.android.presentation.settings.speech.SpeechRecognitionViewModel = hiltViewModel()
    val modelState by models.state.collectAsStateWithLifecycle()
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { viewModel.stopChecks() } }

    fun granted(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    fun refresh() = viewModel.refreshPermissions(
        mic = granted(Manifest.permission.RECORD_AUDIO),
        notifications = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || granted(Manifest.permission.POST_NOTIFICATIONS),
    )
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh(); viewModel.refresh() }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh() }
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh() }

    var asked by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(listOf<String>()) }
    fun request(permission: String, launch: () -> Unit) {
        var owner: android.content.Context? = context
        while (owner is android.content.ContextWrapper && owner !is android.app.Activity) owner = owner.baseContext
        val activity = owner as? android.app.Activity
        if (permission in asked && !granted(permission) && activity != null && !androidx.core.app.ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)) {
            runCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${context.packageName}"))) }
        } else {
            if (permission !in asked) asked = asked + permission
            launch()
        }
    }

    var tick by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }
    val calendarLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { tick++ }
    val contactsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }
    val callLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }
    val contactsGranted = remember(tick) { granted(Manifest.permission.READ_CONTACTS) }
    val callGranted = remember(tick) { granted(Manifest.permission.CALL_PHONE) }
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
                    RecognizerSetup(state, modelState, viewModel::chooseRecognizer, { viewModel.resetInputCheck(); models.setLanguage(it) },
                        models::download, models::cancelDownload, { viewModel.resetInputCheck(); onOpen(OnboardingTarget.BUILT_IN_MODELS) },
                        viewModel::testInput, { request(Manifest.permission.RECORD_AUDIO) { micLauncher.launch(Manifest.permission.RECORD_AUDIO) } })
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
                    val phrase = stringResource(R.string.setup_test_phrase)
                    SpeakerSetup(state, viewModel::chooseEngine, {
                        viewModel.resetOutputCheck()
                        runCatching { context.startActivity(android.content.Intent("com.android.settings.TTS_SETTINGS")) }
                            .recoverCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_SETTINGS)) }
                    }, { viewModel.testOutput(phrase) })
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
                        onAllow = { request(Manifest.permission.RECORD_AUDIO) { micLauncher.launch(Manifest.permission.RECORD_AUDIO) } },
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        PermissionCard(
                            icon = Icons.Outlined.Notifications,
                            title = stringResource(R.string.onb_perm_notifications),
                            desc = stringResource(R.string.onb_perm_notifications_desc),
                            granted = state.notificationsGranted,
                            onAllow = { request(Manifest.permission.POST_NOTIFICATIONS) { notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) } },
                        )
                    }
                    PermissionCard(
                        icon = Icons.Outlined.CalendarMonth,
                        title = stringResource(R.string.onb_perm_calendar),
                        desc = stringResource(R.string.onb_perm_calendar_desc),
                        granted = calendarGranted,
                        onAllow = { request(if (!granted(Manifest.permission.READ_CALENDAR)) Manifest.permission.READ_CALENDAR else Manifest.permission.WRITE_CALENDAR) { calendarLauncher.launch(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)) } },
                    )
                    PermissionCard(
                        icon = Icons.Outlined.Contacts,
                        title = stringResource(R.string.services_contacts),
                        desc = stringResource(R.string.onb_perm_contacts_desc),
                        granted = contactsGranted,
                        onAllow = { request(Manifest.permission.READ_CONTACTS) { contactsLauncher.launch(Manifest.permission.READ_CONTACTS) } },
                    )
                    // Asking for the permission never places a call; Iris only calls after "call X" is said.
                    PermissionCard(
                        icon = Icons.Outlined.Call,
                        title = stringResource(R.string.onb_perm_call),
                        desc = stringResource(R.string.onb_perm_call_desc),
                        granted = callGranted,
                        onAllow = { request(Manifest.permission.CALL_PHONE) { callLauncher.launch(Manifest.permission.CALL_PHONE) } },
                    )
                    PermissionCard(
                        icon = Icons.Outlined.NotificationsActive,
                        title = stringResource(R.string.onb_perm_listener),
                        desc = stringResource(R.string.onb_perm_listener_desc),
                        granted = listenerGranted,
                        onAllow = { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) },
                    )
                    val assistantReady = remember(tick) {
                        if (Build.VERSION.SDK_INT >= 29) context.getSystemService(android.app.role.RoleManager::class.java)?.isRoleHeld(android.app.role.RoleManager.ROLE_ASSISTANT) == true
                        else android.provider.Settings.Secure.getString(context.contentResolver, "assistant")?.substringBefore('/') == context.packageName
                    }
                    PermissionCard(Icons.Outlined.AutoAwesome, stringResource(R.string.setup_assistant), stringResource(R.string.setup_assistant_detail), assistantReady) {
                        // The system's page "Digital assistant app": pick Iris there. (The role-request dialog gave no result on several phones.)
                        val pages = listOf(android.provider.Settings.ACTION_VOICE_INPUT_SETTINGS, android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS, android.provider.Settings.ACTION_SETTINGS)
                        for (page in pages) { if (runCatching { context.startActivity(android.content.Intent(page).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) break }
                    }
                    if (Build.VERSION.SDK_INT >= 31) {
                        val exactReady = remember(tick) { app.iris.local.ReminderScheduler(context).exactAllowed() }
                        PermissionCard(Icons.Outlined.NotificationsActive, stringResource(R.string.setup_exact), stringResource(R.string.setup_exact_detail), exactReady) {
                            runCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, android.net.Uri.parse("package:${context.packageName}"))) }
                        }
                    }
                    OnboardingNote(stringResource(R.string.onb_perm_more))
                }
                OnboardingStep.SERVICES -> StepScaffold(
                    index = 4,
                    title = stringResource(R.string.onb_services_title),
                    body = stringResource(R.string.onb_services_body),
                    onSkip = viewModel::next,
                    onBack = viewModel::back,
                    primaryText = stringResource(R.string.onboarding_continue),
                    onPrimary = viewModel::next,
                ) {
                    com.anisync.android.presentation.settings.services.ServicesCompact()
                }
                OnboardingStep.AI -> StepScaffold(
                    index = 5,
                    title = stringResource(R.string.onb_ai_title),
                    body = stringResource(R.string.onb_ai_body),
                    onSkip = viewModel::next,
                    onBack = viewModel::back,
                    primaryText = stringResource(R.string.onb_ai_later),
                    onPrimary = viewModel::next,
                ) {
                    // The same settings as Settings, AI assistant, in short form: what stays on the phone, then the live rows.
                    InfoCard(Icons.Outlined.PhoneAndroid, stringResource(R.string.onb_ai_local_title), stringResource(R.string.onb_ai_local_desc))
                    InfoCard(Icons.Outlined.Search, stringResource(R.string.onb_ai_browser_title), stringResource(R.string.onb_ai_browser_desc))
                    com.anisync.android.presentation.settings.ai.AiProviderCompact(onOpenLumoSignIn = { onOpen(OnboardingTarget.LUMO_SIGN_IN) })
                    OnboardingNote(stringResource(R.string.onb_ai_note))
                }
                OnboardingStep.DONE -> DoneStep(
                    others = run {
                        val on = stringResource(R.string.onb_done_on); val off = stringResource(R.string.onb_done_off)
                        remember(tick) {
                            fun row(label: Int, ready: Boolean) = Triple(context.getString(label), ready, if (ready) on else off)
                            val assistant = if (Build.VERSION.SDK_INT >= 29) context.getSystemService(android.app.role.RoleManager::class.java)?.isRoleHeld(android.app.role.RoleManager.ROLE_ASSISTANT) == true
                                else android.provider.Settings.Secure.getString(context.contentResolver, "assistant")?.substringBefore('/') == context.packageName
                            listOf(
                                row(R.string.onb_done_notifications, state.notificationsGranted || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU),
                                row(R.string.onb_done_call, callGranted),
                                row(R.string.onb_done_assistant, assistant),
                                row(R.string.onb_done_weather, org.stypox.dicio.iris.weather.WeatherStore.enabled(context)),
                                row(R.string.onb_done_tasks, app.iris.skills.TasksChoice.enabled(context)),
                                row(R.string.onb_done_school, app.iris.skills.UntisService(context).configured),
                                row(R.string.onb_done_ai, org.stypox.dicio.iris.provider.IrisCloudPreferences.openRouterConsent(context)),
                            )
                        }
                    },
                    listenReady = state.listenAvailable,
                    speakReady = state.speakAvailable,
                    micReady = state.micGranted,
                    listenCheck = state.listenCheck, speakCheck = state.speakCheck,
                    onFinish = finish,
                )
            }
        }
    }
}

/** Shared layout of the middle steps: progress header, headline, body, the step's cards, primary button. */
@Composable
internal fun StepScaffold(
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
                .padding(top = 24.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            OnboardingHeadline(title)
            OnboardingBody(body)
            Spacer(Modifier.height(4.dp))
            content()
        }
        OrionCtaButton(
            text = primaryText,
            onClick = onPrimary,
            modifier = Modifier.onboardingColumn().padding(horizontal = margin).padding(top = 8.dp, bottom = 16.dp),
        )
    }
}

/** The first page. Layout after Orion ui/Sheets.kt WelcomeSheet: a morphing hero, a centred headline, the points as one tight group, one action. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun WelcomeStep(onStart: () -> Unit) {
    val margin = onboardingMargin()
    val motion by com.anisync.android.presentation.util.LocalAppSettings.current.bouncyAnimations.collectAsStateWithLifecycle()
    var shape by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    LaunchedEffect(motion) { while (motion) { kotlinx.coroutines.delay(2200); shape++ } }
    val points = listOf(
        Triple(Icons.Outlined.Mic, R.string.welcome_voice_title, R.string.welcome_voice_body),
        Triple(Icons.Outlined.NotificationsActive, R.string.welcome_day_title, R.string.welcome_day_body),
        Triple(Icons.Outlined.AutoAwesome, R.string.welcome_choice_title, R.string.welcome_choice_body),
    )
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = margin)) {
        Column(
            Modifier.weight(1f).onboardingColumn().verticalScroll(rememberScrollState()).padding(top = 24.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            OrionMorphBlob(
                listOf(androidx.compose.material3.MaterialShapes.Cookie9Sided, androidx.compose.material3.MaterialShapes.Cookie12Sided, androidx.compose.material3.MaterialShapes.SoftBurst, androidx.compose.material3.MaterialShapes.Flower),
                shape, 152.dp, MaterialTheme.colorScheme.surfaceContainerHigh,
            ) { Image(painterResource(R.drawable.ic_launcher_foreground), stringResource(R.string.a11y_app_icon), Modifier.size(132.dp)) }
            Text(stringResource(R.string.onb_welcome_title), Modifier.padding(top = 20.dp).orionReveal(0), style = MaterialTheme.typography.displaySmallEmphasized, textAlign = TextAlign.Center)
            Text(stringResource(R.string.onb_welcome_body), Modifier.padding(top = 8.dp).orionReveal(1), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            Column(Modifier.padding(top = 20.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(androidx.compose.material3.ListItemDefaults.SegmentedGap)) {
                points.forEachIndexed { index, (icon, title, body) ->
                    androidx.compose.material3.SegmentedListItem(
                        shapes = androidx.compose.material3.ListItemDefaults.segmentedShapes(index, points.size),
                        modifier = Modifier.orionReveal(2 + index),
                        colors = androidx.compose.material3.ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        verticalAlignment = Alignment.CenterVertically,
                        leadingContent = { OrionTonalIcon(icon, container = MaterialTheme.colorScheme.primaryContainer, content = MaterialTheme.colorScheme.onPrimaryContainer) },
                        supportingContent = { Text(stringResource(body)) },
                    ) { Text(stringResource(title), style = MaterialTheme.typography.titleMedium) }
                }
            }
        }
        OrionCtaButton(text = stringResource(R.string.onb_welcome_cta), onClick = onStart, icon = Icons.AutoMirrored.Outlined.ArrowForward, modifier = Modifier.onboardingColumn().padding(bottom = 16.dp))
    }
}

@Composable
internal fun DoneStep(listenReady: Boolean, speakReady: Boolean, micReady: Boolean, listenCheck: SetupCheck = SetupCheck.IDLE, speakCheck: SetupCheck = SetupCheck.IDLE, others: List<Triple<String, Boolean, String>> = emptyList(), onFinish: () -> Unit) {
    val margin = onboardingMargin()
    Column(modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = margin)) {
        Column(
            modifier = Modifier.weight(1f).onboardingColumn().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.Center,
        ) {
            OnboardingHeadline(stringResource(R.string.onb_done_title))
            Spacer(Modifier.height(8.dp))
            OnboardingBody(stringResource(R.string.onb_done_body))
            Spacer(Modifier.height(24.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusRow(stringResource(R.string.onb_done_listen), listenCheck == SetupCheck.SUCCESS, stringResource(when {
                    listenCheck == SetupCheck.SUCCESS -> R.string.setup_test_ok
                    listenCheck == SetupCheck.FAILED -> R.string.setup_test_failed
                    listenReady -> R.string.setup_selected_unchecked
                    else -> R.string.onb_done_later
                }))
                StatusRow(stringResource(R.string.onb_done_speak), speakCheck == SetupCheck.SUCCESS, stringResource(when {
                    speakCheck == SetupCheck.SUCCESS -> R.string.setup_test_ok
                    speakCheck == SetupCheck.FAILED -> R.string.setup_test_failed
                    speakReady -> R.string.setup_selected_unchecked
                    else -> R.string.onb_done_later
                }))
                StatusRow(stringResource(R.string.onb_done_mic), micReady, stringResource(if (micReady) R.string.onb_perm_granted else R.string.onb_done_later))
                // What the later steps set up: one line each, so the end of setup says where everything stands.
                others.forEach { (label, on, detail) -> StatusRow(label, on, detail) }
            }
            Spacer(Modifier.height(16.dp))
            OnboardingNote(stringResource(R.string.onb_done_note))
        }
        OrionCtaButton(
            text = stringResource(R.string.onb_done_cta),
            onClick = onFinish,
            modifier = Modifier.onboardingColumn().padding(bottom = 16.dp),
        )
    }
}

@Composable
private fun StatusRow(label: String, ready: Boolean, detail: String? = null) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(
                Icons.Filled.CheckCircle, null,
                tint = if (ready) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
            )
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.titleSmall)
                Text(
                    detail ?: stringResource(if (ready) R.string.onb_done_ready else R.string.onb_done_later),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun PermissionCard(icon: ImageVector, title: String, desc: String, granted: Boolean, onAllow: () -> Unit) {
    OrionGroupItem(0, 1, selected = granted, onClick = if (granted) null else onAllow) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(if (granted) Icons.Filled.CheckCircle else Icons.Outlined.AddCircle, stringResource(if (granted) R.string.onb_perm_granted else R.string.onb_perm_allow), Modifier.size(24.dp))
        }
    }
}

@Composable
private fun InfoCard(icon: ImageVector, title: String, body: String, action: String? = null, onAction: () -> Unit = {}) {
    OrionGroupItem(0, 1, onClick = if (action != null) onAction else null) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (action != null) Icon(Icons.AutoMirrored.Outlined.ArrowForward, action, Modifier.size(24.dp))
        }
    }
}

/** Where first-run setup hands over to: a settings page that finishes what the step only started. */
enum class OnboardingTarget { SPEECH_MODELS, VOICE_ENGINES, BUILT_IN_MODELS, AI, LUMO_SIGN_IN }
