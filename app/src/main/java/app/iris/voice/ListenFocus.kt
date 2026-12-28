package app.iris.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager

/**
 * While Iris listens to you, other audio (music, video) is paused or silenced, like the Google Assistant or a phone call does it, so the microphone does not
 * pick up the song and the recogniser writes down the lyrics. It asks Android for exclusive transient audio focus and gives it back when listening ends;
 * apps that follow the rules resume by themselves. A conversation without hands keeps it from its first listening to its end. Not used for song recognition (that one must hear the music).
 */
class ListenFocus(context: Context, /** Another app took the speaker for good, for example music that was started. */ private val lost: () -> Unit = {}) {
    private val audio = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var request: AudioFocusRequest? = null

    fun take() {
        if (request != null) return
        val r = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setOnAudioFocusChangeListener { change -> if (change == AudioManager.AUDIOFOCUS_LOSS) { request = null; lost() } }
            .build()
        if (audio.requestAudioFocus(r) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) request = r
    }

    fun give() { request?.let { audio.abandonAudioFocusRequest(it) }; request = null }
}
