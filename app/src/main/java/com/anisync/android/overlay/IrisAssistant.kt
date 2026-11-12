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
class IrisVoiceInteractionService : VoiceInteractionService() {
    // Logged so a log file shows whether the system bound Iris as the digital assistant at all.
    override fun onReady() { super.onReady(); app.iris.log.IrisLog.i("Assistant", "voice interaction service ready (Iris is the digital assistant)") }
    override fun onShutdown() { app.iris.log.IrisLog.i("Assistant", "voice interaction service shutdown"); super.onShutdown() }
}

class IrisSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession = IrisSession(this)
}

class IrisSession(private val service: IrisSessionService) : VoiceInteractionSession(service) {
    // The overlay is its own activity. The session's own window must stay hidden: it would take the touch focus
    // (nothing in the overlay could be tapped or scrolled) and paint a bar behind the navigation area.
    override fun onCreate() { super.onCreate(); setUiEnabled(false) }
    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        app.iris.log.IrisLog.i("Assistant", "assistant gesture received flags=$showFlags")
        setUiEnabled(false)
        // The overlay itself is an activity (translucent, bottom aligned); it starts above the current app.
        // The session must stay alive while that activity is shown: it belongs to the session, and finishing the
        // session right away closes it again. VoiceInteractionSession.onTaskFinished() ends the session once the
        // overlay is closed.
        try {
            startAssistantActivity(
                Intent(service, OverlayActivity::class.java).putExtra(OverlayActivity.EXTRA_LISTEN, true),
            )
        } catch (e: RuntimeException) {
            app.iris.log.IrisLog.w("Assistant", "overlay start failed: ${e.javaClass.simpleName}")
            finish()
        }
    }
}
