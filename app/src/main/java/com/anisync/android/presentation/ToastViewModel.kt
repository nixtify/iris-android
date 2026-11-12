package com.anisync.android.presentation

import androidx.lifecycle.ViewModel
import com.anisync.android.presentation.components.alert.ToastManager
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/** Gives the root composable the app-wide [ToastManager] singleton. */
@HiltViewModel
class ToastViewModel @Inject constructor(val toastManager: ToastManager) : ViewModel()
