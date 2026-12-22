package org.stypox.dicio.iris.lumo

import org.stypox.dicio.iris.dialogue.DialogReply
import org.stypox.dicio.iris.nlu.nluRegex

/** What a model that only talks cannot know or do: phone facts and phone functions are Iris's own, news need a web search. */
object LumoClaims {
    fun requiresTool(question: String): Boolean {
        val t = DialogReply.normalize(question)
        if (nluRegex("^(?:wie funktioniert|wie funktionieren|erkläre was|what is a|how does|how do)\\b").containsMatchIn(t)) return false
        if (org.stypox.dicio.iris.nlu.IntentRouter.route(question, "de") != null || org.stypox.dicio.iris.nlu.IntentRouter.route(question, "en") != null ||
            org.stypox.dicio.iris.actions.ExtraCommandParser.parse(question, "de") != null || org.stypox.dicio.iris.actions.ExtraCommandParser.parse(question, "en") != null) return true
        return nluRegex("\\b(?:wetter|weather|wecker|alarm|alarms|timer|akkustand|battery|benachrichtigungen|notifications|kalender|calendar|termine|appointments)\\b").containsMatchIn(t) ||
            nluRegex("\\b(?:wie (?:viel|spät).*uhr|what time|welches lied|what song|schalte|öffne|rufe|call|open|turn on|turn off)\\b").containsMatchIn(t)
    }
    /**
     * Questions about recent events (news, "aktuelle Meldungen", latest developments). They are not phone data and
     * not a local skill; only a real web search can answer them honestly. Phone words keep them local.
     */
    fun needsCurrentInfo(question: String): Boolean {
        val t = DialogReply.normalize(question)
        if (nluRegex("\\b(?:mein|meine|meinen|meinem|meiner|mir|habe ich|auf meinem|my|do i have|on my)\\b").containsMatchIn(t)) return false
        if (requiresTool(question)) return false
        return nluRegex("\\b(?:aktuell\\w*|neueste\\w*|neuigkeiten|nachrichten|meldungen|schlagzeilen|news|headlines|latest|breaking|current events|what happened|was ist passiert|was passiert gerade|was gibt es neues|im moment los)\\b").containsMatchIn(t)
    }
    /** The answer says something was done on the phone, which a model that only talks never did. */
    fun unsupportedCompletion(answer: String): Boolean {
        val t = DialogReply.normalize(answer)
        if (nluRegex("^(?:erledigt|ist erledigt|done|all done|alles erledigt)[.!]?(?:$| )").containsMatchIn(t)) return true
        return nluRegex("\\b(?:wecker|alarm|timer|termin|event|appointment|nachricht|message|taschenlampe|flashlight)\\b.{0,90}\\b(?:gestellt|gesetzt|gestartet|erstellt|gesendet|eingeschaltet|ausgeschaltet|set|started|created|sent|turned)\\b").containsMatchIn(t) ||
            nluRegex("\\b(?:habe ich|ich habe|i have|i ve)\\b.{0,80}\\b(?:angerufen|geöffnet|ausgeführt|called|opened|executed)\\b").containsMatchIn(t)
    }
}
