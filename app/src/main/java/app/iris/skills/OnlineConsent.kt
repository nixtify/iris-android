package app.iris.skills

import android.content.Context

/** An online service Iris looks something up with ([OnlineLookup]); [host] is the name the question to the user says. */
enum class OnlineService(val host: String, internal val key: String) {
    LYRICS("genius.com", "lookups.genius"),
    TRANSLATION("lingva.ml", "lookups.lingva"),
}

/**
 * The user's yes to each online lookup service, given when Iris first asks for it or in Settings, Services. A yes names one
 * service and covers only that one (CLAUDE.md: every online feature names its service).
 */
object OnlineConsent {
    private const val PREFS = "iris-online"
    /** The former single switch for all lookups; its yes named one service at most, so it grants nothing. */
    private const val SHARED_KEY = "lookups"

    fun allowed(context: Context, service: OnlineService): Boolean = prefs(context).getBoolean(service.key, false)

    fun set(context: Context, service: OnlineService, allowed: Boolean) {
        prefs(context).edit().remove(SHARED_KEY).putBoolean(service.key, allowed).apply()
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
