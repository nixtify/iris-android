package app.iris.local

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.provider.Settings
import android.view.KeyEvent
import app.iris.skills.IrisNotificationListener

/** The phone's own settings, for the core's device skill and the media commands. Missing special access opens the Android screen that grants it. */
class DeviceControls(private val context: Context) {
    data class Result(val text: String, val ok: Boolean = true, val undo: (() -> Unit)? = null)
    private fun text(de: Boolean, german: String, english: String) = if (de) german else english
    /** What a change to the phone did, for the core: [percent] afterwards, [undo] to take it back; or why it did not happen. */
    sealed interface Change {
        data class Done(val percent: Int? = null, val undo: (() -> Unit)? = null) : Change
        /** The permission is missing; the screen to grant it has been opened. */
        data object Denied : Change
        data object Failed : Change
    }

    fun change(run: () -> Change): Change = try { run() } catch (_: SecurityException) { Change.Denied } catch (_: RuntimeException) { Change.Failed }

    /** [change] is "up", "down" or "set" (to [percent]). */
    fun volume(ring: Boolean, change: String, percent: Int?): Change = change {
        val audio = context.getSystemService(AudioManager::class.java)
        val stream = if (ring) AudioManager.STREAM_RING else AudioManager.STREAM_MUSIC
        val before = audio.getStreamVolume(stream)
        val max = audio.getStreamMaxVolume(stream)
        val target = when (change) { "up" -> before + 1; "down" -> before - 1; else -> ((percent ?: 0) * max / 100.0).toInt() }.coerceIn(0, max)
        if (ring && (target == 0 || audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) && !policyAllowed()) return@change policyNeeded()
        val oldMode = audio.ringerMode
        audio.setStreamVolume(stream, target, AudioManager.FLAG_SHOW_UI)
        val actual = audio.getStreamVolume(stream)
        if (actual != target) Change.Failed
        else Change.Done(actual * 100 / max.coerceAtLeast(1)) {
            audio.setStreamVolume(stream, before, AudioManager.FLAG_SHOW_UI)
            if (ring) audio.ringerMode = oldMode
        }
    }

    /** [change] is "up", "down", "set" (to [percent]) or "auto". */
    fun brightness(change: String, percent: Int?): Change = change {
        if (!Settings.System.canWrite(context)) {
            open(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, android.net.Uri.parse("package:${context.packageName}")))
            return@change Change.Denied
        }
        val resolver = context.contentResolver
        val before = Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS, 128)
        val mode = Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, 0)
        val auto = change == "auto"
        val target = when (change) { "up" -> before + 26; "down" -> before - 26; else -> ((percent ?: 50) * 255 / 100.0).toInt() }.coerceIn(1, 255)
        val ok = Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, if (auto) 1 else 0) &&
            (auto || Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, target))
        if (!ok) Change.Failed
        else Change.Done(if (auto) null else target * 100 / 255) {
            Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, before)
            Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, mode)
        }
    }

    /** [mode] is "silent", "vibrate" or "ring". */
    fun soundMode(mode: String): Change = change {
        if (!policyAllowed()) return@change policyNeeded()
        val audio = context.getSystemService(AudioManager::class.java)
        val before = audio.ringerMode
        val wanted = when (mode) { "silent" -> AudioManager.RINGER_MODE_SILENT; "vibrate" -> AudioManager.RINGER_MODE_VIBRATE; else -> AudioManager.RINGER_MODE_NORMAL }
        audio.ringerMode = wanted
        if (audio.ringerMode == wanted) Change.Done { audio.ringerMode = before } else Change.Failed
    }

    /** On recent Android releases this controls Iris' own Do Not Disturb rule, not other apps' rules. */
    fun doNotDisturb(on: Boolean): Change = change {
        if (!policyAllowed()) return@change policyNeeded()
        val manager = context.getSystemService(NotificationManager::class.java)
        val before = manager.currentInterruptionFilter
        manager.setInterruptionFilter(if (on) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL)
        Change.Done { manager.setInterruptionFilter(before) }
    }

    /** The active player's title and artist; `null` when no player can be reached, a blank title when it names none. */
    fun nowPlaying(): Pair<String, String>? {
        val session = activeSession() ?: return null
        val meta = session.metadata
        return (meta?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()) to (meta?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty())
    }

    private fun activeSession() = try {
        context.getSystemService(MediaSessionManager::class.java).getActiveSessions(ComponentName(context, IrisNotificationListener::class.java))
            .sortedByDescending { it.playbackState?.state == PlaybackState.STATE_PLAYING }.firstOrNull()
    } catch (_: SecurityException) { null }

    fun media(action: String, de: Boolean): Result {
        val session = activeSession()
        if (action == "info") {
            if (session == null) return Result(text(de, "Kein aktiver Player erreichbar. Aktiviere bei Bedarf den Benachrichtigungszugriff für Iris unter Fähigkeiten.", "No active player is accessible. Enable Notification access for Iris in Skills if needed."), false)
            val meta = session.metadata
            val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: return Result(text(de, "Der Player meldet keinen Titel.", "The player reports no title."), false)
            val artist = meta.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty()
            return Result(listOf(title, artist).filter { it.isNotBlank() }.joinToString(" — "))
        }
        val supported = when (action) { "play" -> PlaybackState.ACTION_PLAY; "pause" -> PlaybackState.ACTION_PAUSE; "next" -> PlaybackState.ACTION_SKIP_TO_NEXT; "previous" -> PlaybackState.ACTION_SKIP_TO_PREVIOUS; else -> 0L }
        if (session != null && supported != 0L && ((session.playbackState?.actions ?: 0L) and supported) != 0L) {
            when (action) { "play" -> session.transportControls.play(); "pause" -> session.transportControls.pause(); "next" -> session.transportControls.skipToNext(); "previous" -> session.transportControls.skipToPrevious() }
            return Result(text(de, "Befehl an den aktiven Player gesendet.", "Command sent to the active player."))
        }
        val key = when (action) { "play" -> KeyEvent.KEYCODE_MEDIA_PLAY; "pause" -> KeyEvent.KEYCODE_MEDIA_PAUSE; "next" -> KeyEvent.KEYCODE_MEDIA_NEXT; "previous" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS; else -> return Result(text(de, "Unbekannter Medienbefehl.", "Unknown media command."), false) }
        val audio = context.getSystemService(AudioManager::class.java)
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key)); audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
        return Result(text(de, "Medienbefehl gesendet. Der Player bestätigt die Ausführung nicht.", "Media command sent. The player does not confirm execution."))
    }
    private fun policyAllowed() = context.getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted
    private fun policyNeeded(): Change {
        open(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
        return Change.Denied
    }
    private fun open(intent: Intent) { try { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: RuntimeException) { } }
}
