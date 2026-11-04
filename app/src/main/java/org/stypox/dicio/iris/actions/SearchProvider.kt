package org.stypox.dicio.iris.actions

import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/** Browser handover only; no scraped results or background network requests. */
enum class SearchProvider(val label: String, private val prefix: String) {
    DUCKDUCKGO("DuckDuckGo", "https://duckduckgo.com/?q="),
    GOOGLE("Google", "https://www.google.com/search?q="), BING("Bing", "https://www.bing.com/search?q="),
    BRAVE("Brave", "https://search.brave.com/search?q="), STARTPAGE("Startpage", "https://www.startpage.com/sp/search?query="),
    ECOSIA("Ecosia", "https://www.ecosia.org/search?q="), QWANT("Qwant", "https://www.qwant.com/?q=");
    fun url(query: String): String = prefix + URLEncoder.encode(query, StandardCharsets.UTF_8.name())
    companion object { fun find(name: String?) = entries.firstOrNull { it.name.equals(name,true) || it.label.equals(name,true) } }
}
