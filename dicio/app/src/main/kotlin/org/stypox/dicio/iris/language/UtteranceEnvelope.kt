package org.stypox.dicio.iris.language

import java.text.Normalizer
import java.util.Locale

/** Removes request framing, never rewrites the displayed transcript or arbitrary payload text. */
object UtteranceEnvelope {
    fun clean(raw: String): String {
        var t=Normalizer.normalize(raw,Normalizer.Form.NFKC).trim().trimEnd('?','!','.')
        val prefixes=listOf(
            "(?:hallo|hey|hi|okay|ok)\\s+iris[,! ]*", "iris[,! ]+",
            "(?:kannst|könntest|koenntest|können|koennen|würdest|wuerdest)\\s+(?:du|sie)\\s+(?:mir\\s+)?(?:bitte\\s+)?(?:sagen[, ]+)?",
            "(?:ich\\s+)?(?:möchte|moechte|hätte|haette|will)\\s+(?:gerne\\s+)?(?:bitte\\s+)?",
            "(?:could|can|would)\\s+you\\s+(?:please\\s+)?(?:tell\\s+me[, ]+)?",
            "(?:i\\s+would\\s+like\\s+to|i\\s+want\\s+to|i'd\\s+like\\s+to)\\s+",
            "(?:bitte|please)\\s+")
        repeat(4) {
            for(p in prefixes)t=t.replaceFirst(Regex("(?i)^$p"),"").trim()
        }
        t=t.replaceFirst(Regex("(?i)[, ]+(?:bitte|please)$"),"").trim()
        t=t.replaceFirst(Regex("(?i)^hab\\s+ich\\b"),"habe ich")
        Regex("(?i)^(?:dass\\s+du\\s+)?(.+?)\\s+(?:öffnest|oeffnest|öffnen|oeffnen|startest|starten|aufmachst)$").matchEntire(t)?.let { return "öffne ${it.groupValues[1]}" }
        return t
    }
}
