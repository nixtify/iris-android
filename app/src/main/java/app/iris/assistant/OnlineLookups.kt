package app.iris.assistant

import android.content.Context
import app.iris.skills.OnlineConsent
import app.iris.skills.OnlineLookup
import app.iris.skills.OnlineService
import app.iris.skills.TranslationCommands

/**
 * Lyrics and translations from free online services. The first lookup with a service asks once whether the title or text
 * may be sent there; a yes is remembered for that service only ([OnlineConsent]).
 */
internal class OnlineLookups(private val context: Context, private val conv: Conversation) {
    fun allowed(service: OnlineService) = OnlineConsent.allowed(context, service)
    fun allow(service: OnlineService) = OnlineConsent.set(context, service, true)

    /** Asks whether [what] may be sent to [service] (the question names it and whom it passes the text to); a yes runs [rerun] again. */
    fun askOnline(rerun: String, de: Boolean, service: OnlineService, what: String): Reply {
        conv.pending = Pending.Online(rerun, service)
        val sent = if (de) "$what an ${service.host}" else "$what to ${service.host}"
        val passed = service.passesTo?.let { if (de) ", das ihn an $it weiterreicht" else ", which passes it on to $it" }.orEmpty()
        return Reply(if (de) "Dafür schicke ich $sent$passed. Ist das okay? Ich merke mir deine Antwort." else "For that I send $sent$passed. Is that okay? I will remember your answer.")
    }

    suspend fun lyricsReply(song: String, de: Boolean): Reply {
        val l = OnlineLookup.lyrics(song)
            ?: return Reply(listOf(
                if (de) "Zu \"$song\" habe ich keinen Liedtext gefunden." else "I found no lyrics for \"$song\".",
                if (de) "Den Text von \"$song\" finde ich gerade nicht." else "I cannot find the lyrics of \"$song\" right now.",
            ).random(), ok = false)
        val said = if (de) "Hier ist der Text von ${l.title} von ${l.artist}." else "Here are the lyrics of ${l.title} by ${l.artist}."
        return Reply(said, card = ChatCard.Lyrics(l.title, l.artist, l.cover, l.text.take(8000)), spoken = said, quiet = true)
    }

    suspend fun translationReply(req: TranslationCommands.Request, de: Boolean): Reply {
        val target = req.target?.let { TranslationCommands.languageCode(it) } ?: if (de) "en" else "de"
        val out = OnlineLookup.translate(req.text, "auto", target)
            ?: return Reply(if (de) "Die Übersetzung hat gerade nicht geklappt." else "The translation did not work just now.", ok = false)
        val name = TranslationCommands.nameOf(target, de)
        val appLang = if (de) "de" else "en"
        return Reply("$name: $out", spoken = if (target == appLang) out else (if (de) "Auf $name heißt das: $out" else "In $name that is: $out"))
    }
}
