package app.iris.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Handler
import android.os.Looper

/**
 * While Iris listens to you, other audio (music, video) is paused or silenced, like the Google Assistant or a phone call does it, so the microphone does not
 * pick up the song and the recogniser writes down the lyrics. It asks Android for exclusive transient audio focus and gives it back when listening ends;
 * apps that follow the rules resume by themselves. A conversation without hands keeps it from its first listening to its end. Not used for song recognition (that one must hear the music).
 *
 * Another app may take the focus for a while. That only counts when something can be heard with it, a call, an alarm or navigation speaking:
 * some recognisers ask for the focus themselves to open the microphone, and every listening would stop itself.
 */
class ListenFocus(
    context: Context,
    /** Another app took the speaker for good, for example music that was started. */
    private val lost: () -> Unit = {},
    /** Something is speaking or ringing for a while; [back] follows when it is over. */
    private val interrupted: () -> Unit = {},
    private val back: () -> Unit = {},
) {
    private val audio = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var request: AudioFocusRequest? = null
    private var watching = false
    private var told = false
    private val playback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>) = look(configs)
    }

    fun take() {
        if (request != null) return
        val r = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setOnAudioFocusChangeListener { change -> changed(change) }
            // without it Android quietly lowers us instead of telling us, when the other app only asks to be louder, as navigation does
            .setWillPauseWhenDucked(true)
            .build()
        if (audio.requestAudioFocus(r) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) request = r
    }

    fun give() { unwatch(); request?.let { audio.abandonAudioFocusRequest(it) }; request = null }

    private fun changed(change: Int) {
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS -> { unwatch(); request = null; lost() }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> watch()
            AudioManager.AUDIOFOCUS_GAIN -> { val was = told; unwatch(); if (was) back() }
        }
    }

    /** The other app may start to speak a moment after it took the focus, so what is played is watched until the focus is back. */
    private fun watch() {
        if (watching) return
        watching = true
        audio.registerAudioPlaybackCallback(playback, Handler(Looper.getMainLooper()))
        look(audio.activePlaybackConfigurations)
    }

    private fun unwatch() {
        if (watching) audio.unregisterAudioPlaybackCallback(playback)
        watching = false
        told = false
    }

    private fun look(configs: List<AudioPlaybackConfiguration>) {
        if (!watching || told) return
        if (audio.mode == AudioManager.MODE_NORMAL && configs.none { it.audioAttributes.usage in SPOKEN_OVER }) return
        told = true
        interrupted()
    }

    private companion object {
        val SPOKEN_OVER = setOf(
            AudioAttributes.USAGE_ALARM, AudioAttributes.USAGE_NOTIFICATION_RINGTONE,
            AudioAttributes.USAGE_VOICE_COMMUNICATION, AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE,
        )
    }
}
