package com.anisync.android.overlay

import android.content.Intent
import android.os.Bundle
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService

/**
 * Makes Iris selectable as the phone's digital assistant (Settings, Default apps, Digital assistant app). Then the
 * assistant gesture (power button long press, corner swipe, headset button) opens the Iris overlay over whatever app is
 * on screen, like the Google assistant does. Nothing runs in the background: the service only waits to be invoked.
 */
class IrisVoiceInteractionService : VoiceInteractionService()

class IrisSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession = IrisSession(this)
}

class IrisSession(private val service: IrisSessionService) : VoiceInteractionSession(service) {
    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        // The overlay itself is an activity (translucent, bottom aligned); it starts above the current app.
        startAssistantActivity(
            Intent(service, OverlayActivity::class.java).putExtra(OverlayActivity.EXTRA_LISTEN, true),
        )
        finish()
    }
}
