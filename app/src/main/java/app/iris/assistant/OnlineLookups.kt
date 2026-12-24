package app.iris.assistant

import android.content.Context
import app.iris.capabilities.HostResult
import app.iris.skills.OnlineConsent
import app.iris.skills.OnlineLookup
import app.iris.skills.OnlineService
import app.iris.skills.TranslationCommands
import app.iris.skills.localized
import com.anisync.android.R
import java.util.Locale

/**
 * Lyrics and translations from free online services. The first lookup with a service asks once whether the title or text
 * may be sent there; a yes is remembered for that service only ([OnlineConsent]).
 */
internal class OnlineLookups(private val context: Context, private val conv: Conversation) {
    private val own = OwnActions(context)

    fun allowed(service: OnlineService) = OnlineConsent.allowed(context, service)
    fun allow(service: OnlineService) = OnlineConsent.set(context, service, true)

    /** Asks whether the title or text may be sent to [service] (the question names it and whom it passes the text to); a yes runs [rerun] again. */
    fun askOnline(rerun: String, de: Boolean, service: OnlineService): Reply {
        conv.pending = Pending.Online(rerun, service)
        return Reply(question(service, if (de) Locale.GERMAN else Locale.ENGLISH))
    }

    fun question(service: OnlineService, locale: Locale): String {
        val text = when (service) { OnlineService.LYRICS -> R.string.lookup_ask_lyrics; OnlineService.TRANSLATION -> R.string.lookup_ask_translation }
        return context.localized(locale).getString(text, service.host, service.passesTo.orEmpty())
    }

    suspend fun lyricsReply(song: String, locale: Locale): Reply {
        val strings = context.localized(locale)
        val result = own.run("lyrics.show", locale, "song" to song) as? HostResult.Ok ?: return Reply(strings.getString(R.string.lookup_lyrics_unreachable, song), ok = false)
        if (!result.data.getBoolean("found")) return Reply(strings.resources.getStringArray(R.array.lookup_lyrics_none).random().format(song), ok = false)
        val said = strings.getString(R.string.lookup_lyrics_found, result.data.getString("title"), result.data.getString("artist"))
        return Reply(said, card = result.cards.single(), spoken = said, quiet = true)
    }

    suspend fun translationReply(req: TranslationCommands.Request, de: Boolean): Reply {
        val target = req.target?.let { TranslationCommands.languageCode(it) } ?: if (de) "en" else "de"
        val out = OnlineLookup.translate(context, req.text, "auto", target)
            ?: return Reply(if (de) "Die Übersetzung hat gerade nicht geklappt." else "The translation did not work just now.", ok = false)
        val name = TranslationCommands.nameOf(target, de)
        val appLang = if (de) "de" else "en"
        return Reply("$name: $out", spoken = if (target == appLang) out else (if (de) "Auf $name heißt das: $out" else "In $name that is: $out"))
    }
}
