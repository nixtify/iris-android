package org.stypox.dicio.iris.language

import org.stypox.dicio.iris.nlu.nluRegex as commandRegex

import org.stypox.dicio.iris.dialogue.DialogReply

/** Domain-specific rewrites. Payloads remain verbatim; unsupported semantics are not filled in. */
object CommandParaphrases {
    fun prepare(raw: String): String {
        val clean=CommandCorrections.correct(UtteranceEnvelope.clean(raw))
        val t=DialogReply.normalize(clean)
        if(commandRegex("^(?:wie|was|zeig|zeige|what|show|how).*\\b(?:akkustand|akkuzustand|battery level|battery percentage)\\b").containsMatchIn(t))return "akkustand"
        if(commandRegex("^(?:steht|habe|hab|was steht|was habe).*\\b(?:morgen|heute|donnerstag|freitag|tomorrow|today)\\b.*\\b(?:an|vor|termine)\\b").containsMatchIn(t))return "Kalender $clean"
        if(commandRegex("(?i)^wie (?:viel|spät).*\\bur\\b").containsMatchIn(clean))return clean.replace(commandRegex("(?i)\\bur\\b"),"Uhr")
        return clean
    }
    fun isNegatedAction(text: String): Boolean {
        val beforeTitle=text.split(commandRegex("(?i)\\b(?:namens|called|named|mit dem namen|mit dem titel)\\b"),limit=2).first()
        val t=DialogReply.normalize(beforeTitle)
        val negated=commandRegex("\\b(?:nicht|niemals|kein|keinen|keine|don t|do not|never|no)\\b").containsMatchIn(t)
        val action=commandRegex("\\b(?:rufe?|call|wecke?|stelle?|set|erstelle?|erstell|create|lösche|delete|sende|send|schalte|mach|spiele?|play|öffne|open)\\b").containsMatchIn(t)
        return negated && action
    }
}
