package app.iris.assistant

import android.content.Context
import app.iris.skills.OnlineLookup
import app.iris.skills.TranslationCommands

/**
 * Lyrics and translations from free online services. The first lookup asks once whether the title or text may be sent;
 * a yes is remembered.
 */
internal class OnlineLookups(private val context: Context, private val conv: Conversation) {
    fun allowed() = context.getSharedPreferences("iris-online", Context.MODE_PRIVATE).getBoolean("lookups", false)
    fun setAllowed(v: Boolean) { context.getSharedPreferences("iris-online", Context.MODE_PRIVATE).edit().putBoolean("lookups", v).apply() }

    /** Asks whether [what] may be sent; a yes runs [rerun] again. */
    fun askOnline(rerun: String, de: Boolean, what: String): Reply {
        conv.pending = Pending.Online(rerun)
        return Reply(if (de) "Dafür schicke ich $what. Ist das okay? Ich merke mir deine Antwort." else "For that I send $what. Is that okay? I will remember your answer.")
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
