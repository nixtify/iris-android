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
    /** Streaming services whose button is hidden on a recognised song (like Audile's list of shown services). */
    fun hiddenServices(c: Context): Set<String> = prefs(c).getStringSet("hidden-services", emptySet()).orEmpty().toSet()
    fun setServiceHidden(c: Context, name: String, hidden: Boolean) {
        val now = hiddenServices(c).toMutableSet().apply { if (hidden) add(name) else remove(name) }
        prefs(c).edit().putStringSet("hidden-services", now).apply()
    }
    fun clearAuddToken(c: Context) { prefs(c).edit().remove("audd-token").apply() }
}
