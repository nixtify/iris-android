package org.stypox.dicio.iris.actions

import android.content.ComponentName
import android.media.MediaMetadata
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.dicio.skill.context.SkillContext
import org.stypox.dicio.iris.agent.Situation
import org.stypox.dicio.sentences.Sentences.Media
import org.stypox.dicio.skills.notify.NotifyHandler

/** Android adapter. A dispatched control is not a verified change of playback state. */
object MediaSessionActions {
    suspend fun perform(ctx: SkillContext, action: Media?): StructuredOutput = withContext(Dispatchers.Main) {
        val en=ctx.locale.language=="en"
        fun error(de: String,enText: String) = StructuredOutput(Situation.ERROR,mapOf("reason" to if(en)enText else de))
        val manager=ctx.android.getSystemService(MediaSessionManager::class.java)
            ?: return@withContext error("Android stellt keine Mediensitzungen bereit.","Android provides no media sessions.")
        val sessions=try { manager.getActiveSessions(ComponentName(ctx.android,NotifyHandler::class.java)) }
            catch (_: SecurityException) { return@withContext error("Bitte den Benachrichtigungszugriff für Iris freigeben.","Please grant notification access to Iris.") }
        val controller=sessions.sortedWith(compareByDescending<android.media.session.MediaController> {
            it.playbackState?.state in setOf(PlaybackState.STATE_PLAYING,PlaybackState.STATE_BUFFERING)
        }.thenByDescending { it.playbackState?.lastPositionUpdateTime ?: 0 }).firstOrNull()
            ?: return@withContext error("Es ist keine steuerbare Wiedergabe aktiv.","No controllable playback is active.")
        val app=runCatching { ctx.android.packageManager.getApplicationLabel(ctx.android.packageManager.getApplicationInfo(controller.packageName,0)).toString() }.getOrDefault(controller.packageName)
        if (action == null) {
            val title=controller.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
            val artist=controller.metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            val state=controller.playbackState?.state
            val status=when(state) { PlaybackState.STATE_PLAYING -> if(en)"Playing" else "Wiedergabe";PlaybackState.STATE_PAUSED -> if(en)"Paused" else "Pausiert";else -> if(en)"Media session" else "Mediensitzung" }
            return@withContext StructuredOutput(Situation.MEDIA_STATUS,mapOf("details" to "$status: ${listOfNotNull(title,artist,app).filter { it.isNotBlank() }.joinToString(", ")}."))
        }
        val supported=controller.playbackState?.actions ?: 0L
        val needed=when(action) { is Media.Play -> PlaybackState.ACTION_PLAY;is Media.Pause -> PlaybackState.ACTION_PAUSE;is Media.Next -> PlaybackState.ACTION_SKIP_TO_NEXT;is Media.Previous -> PlaybackState.ACTION_SKIP_TO_PREVIOUS }
        if (supported and needed == 0L) return@withContext error("$app bietet diese Steuerung gerade nicht an.","$app does not currently support that control.")
        try {
            val controls=controller.transportControls
            val name=when(action) {
                is Media.Play -> { controls.play();if(en)"Resume" else "Fortsetzen" }
                is Media.Pause -> { controls.pause();"Pause" }
                is Media.Next -> { controls.skipToNext();if(en)"Next track" else "Nächster Titel" }
                is Media.Previous -> { controls.skipToPrevious();if(en)"Previous track" else "Voriger Titel" }
            }
            StructuredOutput(Situation.ACTION_SENT,mapOf("action" to if(en) "$name to $app" else "$name an $app"))
        } catch (_: SecurityException) { error("Android hat die Mediensteuerung verweigert.","Android refused media control.") }
    }
}
