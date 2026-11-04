package org.stypox.dicio.iris.actions

import java.net.URI

object WebAddress {
    fun parse(text: String): String? = try {
        val input=text.trim()
        val uri=URI(if (input.contains("://")) input else "https://$input")
        if (uri.scheme?.lowercase() !in setOf("http","https") || uri.host.isNullOrBlank() || uri.rawUserInfo != null || input.any { it.isWhitespace() }) null
        else uri.toASCIIString()
    } catch (_: Exception) { null }
}
