package org.stypox.dicio.iris.music

import android.content.Context
import org.stypox.dicio.iris.provider.SecretStore

/** Which service identifies songs. OFF until the user chooses one, because every choice sends something off the phone. */
enum class SongProvider { OFF, SHAZAM, AUDD }

object MusicPrefs {
    private val secrets by lazy { SecretStore.keystore() }
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("iris-music", Context.MODE_PRIVATE)

    fun provider(c: Context): SongProvider =
        runCatching { SongProvider.valueOf(prefs(c).getString("provider", "OFF").orEmpty()) }.getOrDefault(SongProvider.OFF)
    fun setProvider(c: Context, p: SongProvider) { prefs(c).edit().putString("provider", p.name).apply() }

    fun auddToken(c: Context): String? = prefs(c).getString("audd-token", null)?.let { secrets.decrypt(it) }?.takeIf { it.isNotBlank() }
    /** @throws IllegalArgumentException for something that cannot be a token. */
    fun setAuddToken(c: Context, token: String) {
        val clean = token.trim()
        require(clean.length in 8..200 && clean.none { it.isWhitespace() || it.isISOControl() }) { "token" }
        prefs(c).edit().putString("audd-token", secrets.encrypt(clean)).apply()
    }
    fun clearAuddToken(c: Context) { prefs(c).edit().remove("audd-token").apply() }
}
