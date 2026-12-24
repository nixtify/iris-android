package com.anisync.android.presentation.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.iris.ui.motion.IrisMotion
import com.anisync.android.R
import com.anisync.android.presentation.settings.ai.AiProviderViewModel

/** A page outside of setup that one of its rows leads to; going back returns to the page of setup it was opened from. */
enum class OnboardingTarget { AI, LUMO_SIGN_IN, SPEECH, VOICE, SERVICES }

/**
 * Setup in five pages: welcome, the online AI, listening and speaking, ringing, and what works at the end. It runs at the first start and can
 * be opened again from the settings; it shows and changes the same stored choices as they do.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun OnboardingScreen(
    onFinished: () -> Unit,
    onOpen: (OnboardingTarget) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: OnboardingViewModel = hiltViewModel(),
    aiViewModel: AiProviderViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val ai by aiViewModel.state.collectAsStateWithLifecycle()
    DisposableEffect(Unit) { onDispose { viewModel.stopChecks() } }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    BackHandler(enabled = state.step.previous != null) { viewModel.back() }

    val moves = IrisMotion.level.moves
    val travel = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    val fade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val next = stringResource(R.string.onboarding_continue)
    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        AnimatedContent(
            state.step, label = "setup",
            transitionSpec = {
                val direction = if (targetState >= initialState) 1 else -1
                val enter = if (moves) slideInHorizontally(travel) { direction * it / 4 } + fadeIn(fade) else fadeIn(fade)
                val exit = if (moves) slideOutHorizontally(travel) { -direction * it / 4 } + fadeOut(fade) else fadeOut(fade)
                enter togetherWith exit using SizeTransform(clip = false)
            },
        ) { step ->
            when (step) {
                OnboardingStep.WELCOME -> WelcomeStep(viewModel::next)
                OnboardingStep.AI -> AiPage(ai, aiViewModel, viewModel::next, viewModel::back) { onOpen(OnboardingTarget.LUMO_SIGN_IN) }
                OnboardingStep.SPEECH -> StepScaffold(2, stringResource(R.string.setup_speech_title), stringResource(R.string.setup_speech_body), viewModel::back, next, viewModel::next) {
                    SpeechPage(state, viewModel)
                }
                OnboardingStep.RING -> StepScaffold(3, stringResource(R.string.setup_ring_title), stringResource(R.string.setup_ring_body), viewModel::back, next, viewModel::next) {
                    RingPage()
                }
                OnboardingStep.DONE -> DonePage(state, ai, onOpen, onRing = { viewModel.go(OnboardingStep.RING) }, onFinish = { viewModel.finish(); onFinished() }, onResume = aiViewModel::resume)
            }
        }
    }
}
