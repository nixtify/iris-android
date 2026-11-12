package app.iris.voice

import android.content.Context

/**
 * How noisy the place is where you talk to Iris. It only changes how long the recogniser waits for you to go on before it ends the sentence:
 * in a quiet room a short pause is enough, in traffic or a shop a longer wait stops words from being cut off and short noise from ending the sentence too early.
 * "Normal" leaves the setting under Speech recognition, End of speech, as it is. (The microphone path and Android's noise suppression are fixed by the speech engine.)
 */
object ListenEnvironment {
    const val QUIET = 0; const val NORMAL = 1; const val NOISY = 2
    private const val PREFS = "iris-listen"

    fun get(context: Context): Int = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt("environment", NORMAL)
    fun set(context: Context, value: Int) { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt("environment", value).apply() }

    /** Seconds of silence that end a sentence, or null to keep the engine's own setting. */
    fun pauseSeconds(context: Context): Float? = when (get(context)) { QUIET -> 0.8f; NOISY -> 1.8f; else -> null }
}
