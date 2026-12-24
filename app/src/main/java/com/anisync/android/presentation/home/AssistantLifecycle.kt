package com.anisync.android.presentation.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/** Only the foreground conversation may record, answer or speak. Pending local dialog data stays in Assistant. */
@Composable
fun PauseAssistantWhenHidden(viewModel: HomeViewModel) {
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) viewModel.pauseInteraction(covered = true)
            if (event == Lifecycle.Event.ON_RESUME) viewModel.lookAgain()
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer); viewModel.pauseInteraction(covered = true) }
    }
}
