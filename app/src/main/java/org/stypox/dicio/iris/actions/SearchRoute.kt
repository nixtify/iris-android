package org.stypox.dicio.iris.actions

/**
 * Where an explicit "search for X" goes. Browser search (a provider's results page, opened in the browser) and the
 * online AI (answers inside the chat, only after the user's consent) are separate choices:
 *
 * 1. The sentence names a browser provider ("search with DuckDuckGo for cats"): the browser, always. That is an explicit
 *    request and sends nothing to an AI.
 * 2. Otherwise the online AI, but only when the user allowed it (the existing consent contract).
 * 3. Otherwise the browser with the provider chosen in Settings, Skills, Search engine (null: the phone's default),
 *    instead of a dead end.
 */
sealed interface SearchRoute {
    data class Browser(val query: String, val provider: SearchProvider?) : SearchRoute
    data class OnlineAi(val query: String) : SearchRoute

    companion object {
        fun decide(text: String, language: String, slotQuery: String?, onlineAllowed: Boolean, saved: SearchProvider?): SearchRoute {
            val explicit = ExtraCommandParser.parse(text, language)?.takeIf { it.kind == ExtraKind.SEARCH }
            val query = (explicit?.text ?: slotQuery).orEmpty().trim().ifEmpty { text.trim() }
            return when {
                explicit?.provider != null -> Browser(query, explicit.provider)
                onlineAllowed -> OnlineAi(slotQuery?.takeIf { it.isNotBlank() } ?: text)
                else -> Browser(query, saved)
            }
        }
    }
}
