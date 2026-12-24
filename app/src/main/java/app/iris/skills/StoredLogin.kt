package app.iris.skills

import android.content.SharedPreferences
import androidx.core.content.edit

/**
 * What is known about the login that lies in [prefs]: whether the server refused it. It goes with the login, so a new or removed one
 * starts afresh. Whoever asks without the user having asked must not try a refused one again: a school or a server may lock the account.
 */
internal class StoredLogin(private val prefs: SharedPreferences) {
    val refused: Boolean get() = prefs.getBoolean(REFUSED, false)

    /** Changes with every login that is stored. */
    val version: Int get() = prefs.getInt(VERSION, 0)

    /** What the server said to the login of [version]; by now another one may be stored. */
    fun heard(refused: Boolean, version: Int) {
        if (version == this.version && refused != this.refused) prefs.edit { putBoolean(REFUSED, refused) }
    }

    companion object {
        private const val REFUSED = "login_refused"
        private const val VERSION = "login_version"

        /** For the edit that stores another login or removes it. */
        fun SharedPreferences.Editor.anotherLogin(prefs: SharedPreferences): SharedPreferences.Editor =
            remove(REFUSED).putInt(VERSION, prefs.getInt(VERSION, 0) + 1)
    }
}
