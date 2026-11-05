package app.iris.skills

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import java.util.Locale
import org.stypox.dicio.iris.dialogue.DialogReply
import org.stypox.dicio.iris.music.MusicDestination
import org.stypox.dicio.iris.music.MusicFailure
import org.stypox.dicio.iris.music.MusicPrefs
import org.stypox.dicio.iris.music.MusicRecognition
import org.stypox.dicio.iris.music.MusicResult
import org.stypox.dicio.iris.music.RecognizedTrack
import org.stypox.dicio.iris.music.SongProvider
import org.stypox.dicio.iris.nlu.nluRegex

/** What a song question came back with: words for the chat and, if found, the track for the result card. */
data class SongOutcome(val text: String, val track: RecognizedTrack? = null, val source: String? = null, val ok: Boolean = true)

/**
 * "What song is this?": records 8 seconds with the microphone while Iris is on screen, and asks the provider the user
 * chose in Settings. Nothing is recorded or sent unless a provider was chosen there; the reply names the provider.
 */
class SongService(private val context: Context) {

    fun matches(text: String, language: String): Boolean = SongCommands.matches(text, language)

    suspend fun recognize(locale: Locale): SongOutcome {
        val en = locale.language != "de"
        val provider = MusicPrefs.provider(context)
        app.iris.log.IrisLog.d("Song", "provider=$provider")
        if (provider == SongProvider.OFF) return SongOutcome(
            if (en) "Song recognition is off. Choose a provider in Settings, Services, Song recognition. Each one sends something off the phone, so it is your call."
            else "Die Songerkennung ist aus. Wähle unter Einstellungen, Dienste, Songerkennung einen Anbieter. Jeder sendet etwas vom Handy weg, deshalb entscheidest du.",
            ok = false,
        )
        val token = if (provider == SongProvider.AUDD) MusicPrefs.auddToken(context) else null
        if (provider == SongProvider.AUDD && token == null) return SongOutcome(
            if (en) "AudD needs your token. Add it in Settings, Services, Song recognition." else "AudD braucht deinen Token. Trage ihn unter Einstellungen, Dienste, Songerkennung ein.", ok = false,
        )
        val name = if (provider == SongProvider.AUDD) "AudD" else "Shazam"
        val result = MusicRecognition.recognize(context, provider, token)
        // More links per music service, if the user agreed to online lookups (only the track's link goes to song.link).
        val enriched = if (result is MusicResult.Found && context.getSharedPreferences("iris-online", Context.MODE_PRIVATE).getBoolean("lookups", false)) {
            val seed = result.track.links["Apple Music"] ?: result.track.sourceUrl
            val more = seed?.let { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { org.stypox.dicio.iris.music.TrackLinks.fetch(it, locale.country) } }.orEmpty()
            MusicResult.Found(result.track.copy(links = more + result.track.links))
        } else result
        return when (val r = enriched) {
            is MusicResult.Found -> SongOutcome(
                listOfNotNull(r.track.title, r.track.artist).joinToString(if (en) " by " else " von ") + if (en) " (reported by $name)." else " (gemeldet von $name).",
                r.track, name,
            )
            MusicResult.NoMatch -> SongOutcome(if (en) "$name did not recognise this." else "$name hat das nicht erkannt.", ok = false)
            MusicResult.Cancelled -> SongOutcome(if (en) "Cancelled." else "Abgebrochen.", ok = false)
            is MusicResult.Failed -> SongOutcome(failure(r.reason, name, en), ok = false)
        }
    }

    /** Opens a music app's search for the track. Says nothing about playing, because Iris cannot see that. */
    fun openIn(track: RecognizedTrack, destination: MusicDestination): Boolean {
        val link = Uri.parse(destination.searchUrl(track))
        return try {
            try { context.startActivity(Intent(Intent.ACTION_VIEW, link).setPackage(destination.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true }
            catch (_: ActivityNotFoundException) { context.startActivity(Intent(Intent.ACTION_VIEW, link).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true }
        } catch (_: Exception) { false }
    }

    private fun failure(reason: MusicFailure, name: String, en: Boolean) = when (reason) {
        MusicFailure.MICROPHONE -> if (en) "The microphone could not record the sample. Is the microphone allowed?" else "Die Mikrofonaufnahme konnte nicht erstellt werden. Ist das Mikrofon erlaubt?"
        MusicFailure.NATIVE -> if (en) "The fingerprint module could not process the sample." else "Das Fingerabdruckmodul konnte die Aufnahme nicht verarbeiten."
        MusicFailure.NETWORK -> if (en) "$name could not be reached or rejected the request." else "$name war nicht erreichbar oder hat die Anfrage abgelehnt."
        MusicFailure.RATE_LIMIT -> if (en) "$name has limited requests for now." else "$name begrenzt die Anfragen vorübergehend."
        MusicFailure.RESPONSE -> if (en) "$name returned no usable answer." else "$name hat keine nutzbare Antwort geliefert."
        MusicFailure.NOT_VISIBLE -> if (en) "Recognition only runs while Iris is on screen." else "Die Erkennung läuft nur, solange Iris sichtbar ist."
    }

}

/** Which sentences ask Iris to recognise a song. Pure, so it can be tested without a phone. */
object SongCommands {
    private
    val EXACT = setOf(
            "erkenne musik", "erkenne das lied", "erkenne den song", "welches lied ist das", "was ist das für ein lied", "was ist das für ein song",
            "shazam", "starte musikerkennung", "identify music", "identify this song", "what song is this", "what song is that", "what s this song",
        )

    fun matches(text: String, language: String): Boolean {
        if (language !in setOf("de", "en")) return false
        val t = DialogReply.normalize(text)
        if (t.length > 300) return false
        if (t in EXACT) return true
        if (nluRegex("^(?:starte|start|benutze|use) shazam$").matches(t)) return true
        if (nluRegex("\\b(?:song recognition|music recognition|liedererkennung|musikerkennung|songerkennung|lieder erkennung)\\b").containsMatchIn(t)) return true
        if (!nluRegex("\\b(?:lied|song|musik|stück|stueck|track|music|tune)\\b").containsMatchIn(t)) return false
        // "which song is playing right now" asks the player, not the microphone.
        if (nluRegex("\\b(?:aktuell|aktuelle|aktuellen|gerade|currently|playing)\\b").containsMatchIn(t)) return false
        // "and you recognize the song?", "kannst du das Lied erkennen": the verb anywhere in a short sentence.
        if (t.length <= 60 && nluRegex("\\b(?:recogni[sz]e|recogni[sz]es|identify|erkennst|erkennen|erkenne|erkennt|identifizieren)\\b").containsMatchIn(t)) return true
        return nluRegex("^(?:erkenne|erkenn|identifiziere|recognize|recognise|identify|find out|finde heraus|rausfinden|herausfinden)\\b").containsMatchIn(t) ||
            nluRegex("^(?:wie heißt|wie heisst|was ist|welches lied|welcher song|what song|what is|what s)\\b").containsMatchIn(t) &&
            nluRegex("\\b(?:das|dieses|dieser|hier|this|that)\\b").containsMatchIn(t)
    }
}
