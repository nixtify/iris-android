package com.anisync.android.presentation.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * Only the conversation in front may record or speak. [worksOn]: what the model is at goes on out of sight; otherwise that ends too. Pending
 * local dialog data stays in Assistant.
 */
@Composable
fun PauseAssistantWhenHidden(viewModel: HomeViewModel, worksOn: Boolean) {
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, viewModel) {
        fun hide() = if (worksOn) viewModel.goOutOfSight() else viewModel.pauseInteraction(covered = true)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) hide()
            if (event == Lifecycle.Event.ON_RESUME) viewModel.lookAgain()
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer); hide() }
    }
}
