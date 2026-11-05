package com.anisync.android.overlay

import android.content.Intent
import android.speech.RecognitionService
import android.speech.SpeechRecognizer

/**
 * Only here because Android asks every digital assistant to name a recognition service in its voice interaction
 * declaration; without it the system may not accept Iris as the assistant. It does NOT recognise speech for other apps
 * and always answers with an error. Iris listens through its own speech module inside the overlay.
 */
class IrisRecognitionStub : RecognitionService() {
    override fun onStartListening(recognizerIntent: Intent?, listener: Callback?) {
        runCatching { listener?.error(SpeechRecognizer.ERROR_CLIENT) }
    }
    override fun onCancel(listener: Callback?) = Unit
    override fun onStopListening(listener: Callback?) = Unit
}
