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

/** Local Android executors. Missing special access opens the relevant Android permission screen. */
class DeviceControls(private val context: Context) {
    data class Result(val text: String, val ok: Boolean = true, val undo: (() -> Unit)? = null)
    private fun text(de: Boolean, german: String, english: String) = if (de) german else english
    fun run(command: LocalCommand, de: Boolean): Result = try {
        when (command) {
            is LocalCommand.Volume -> volume(command, de)
            is LocalCommand.Brightness -> brightness(command, de)
            is LocalCommand.Tone -> tone(command, de)
            is LocalCommand.Media -> media(command.action, de)
            else -> Result(text(de, "Diese Geräteaktion ist nicht verfügbar.", "That device action is unavailable."), false)
        }
    } catch (_: SecurityException) { Result(text(de, "Android hat die Aktion nicht erlaubt. Prüfe die Berechtigungen für Iris.", "Android refused the action. Check Iris permissions."), false) }
      catch (_: RuntimeException) { Result(text(de, "Die Geräteaktion konnte nicht ausgeführt werden.", "The device action could not be completed."), false) }

    private fun volume(c: LocalCommand.Volume, de: Boolean): Result {
        val audio = context.getSystemService(AudioManager::class.java)
        val stream = if (c.ring) AudioManager.STREAM_RING else AudioManager.STREAM_MUSIC
        val before = audio.getStreamVolume(stream)
        val max = audio.getStreamMaxVolume(stream)
        val target = when (c.operation) { "up" -> before + 1; "down" -> before - 1; else -> ((c.value ?: 0) * max / 100.0).toInt() }.coerceIn(0, max)
        if (c.ring && (target == 0 || audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) && !policyAllowed()) return policyNeeded(de)
        val oldMode = audio.ringerMode
        audio.setStreamVolume(stream, target, AudioManager.FLAG_SHOW_UI)
        val actual = audio.getStreamVolume(stream)
        if (actual != target) return Result(text(de, "Android hat die gewünschte Lautstärke nicht übernommen.", "Android did not apply the requested volume."), false)
        return Result(text(de, "${if (c.ring) "Klingellautstärke" else "Medienlautstärke"}: ${actual * 100 / max.coerceAtLeast(1)} Prozent.", "${if (c.ring) "Ring" else "Media"} volume: ${actual * 100 / max.coerceAtLeast(1)} percent."), undo = {
            audio.setStreamVolume(stream, before, AudioManager.FLAG_SHOW_UI)
            if (c.ring) audio.ringerMode = oldMode
        })
    }
    private fun brightness(c: LocalCommand.Brightness, de: Boolean): Result {
        if (!Settings.System.canWrite(context)) {
            open(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, android.net.Uri.parse("package:${context.packageName}")))
            return Result(text(de, "Erlaube Iris das Ändern der Systemeinstellungen und wiederhole den Befehl.", "Allow Iris to modify system settings, then repeat the command."), false)
        }
        val resolver = context.contentResolver
        val before = Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS, 128)
        val mode = Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, 0)
        val auto = c.operation == "auto"
        val target = when (c.operation) { "up" -> before + 26; "down" -> before - 26; else -> ((c.value ?: 50) * 255 / 100.0).toInt() }.coerceIn(1, 255)
        val ok = Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, if (auto) 1 else 0) &&
            (auto || Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, target))
        return Result(if (!ok) text(de, "Die Helligkeit konnte nicht geändert werden.", "Brightness could not be changed.")
            else if (auto) text(de, "Automatische Helligkeit eingeschaltet.", "Automatic brightness enabled.")
            else text(de, "Helligkeit auf ${target * 100 / 255} Prozent gestellt.", "Brightness set to ${target * 100 / 255} percent."), ok, if (!ok) null else ({
                Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, before)
                Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, mode)
            }))
    }
    private fun tone(c: LocalCommand.Tone, de: Boolean): Result {
        if (!policyAllowed()) return policyNeeded(de)
        val manager = context.getSystemService(NotificationManager::class.java)
        if (c.mode.startsWith("dnd")) {
            val before = manager.currentInterruptionFilter
            manager.setInterruptionFilter(if (c.mode == "dnd_on") NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL)
            // On recent Android releases this controls Iris' own DND rule, not other apps' rules.
            return Result(text(de, "Nicht-stören-Regel für Iris ${if (c.mode == "dnd_on") "aktiviert" else "deaktiviert"}. Andere Regeln können weiterhin gelten.", "Iris' Do Not Disturb rule ${if (c.mode == "dnd_on") "enabled" else "disabled"}. Other rules may still apply."), undo = { manager.setInterruptionFilter(before) })
        }
        val audio = context.getSystemService(AudioManager::class.java)
        val before = audio.ringerMode
        val mode = when (c.mode) { "silent" -> AudioManager.RINGER_MODE_SILENT; "vibrate" -> AudioManager.RINGER_MODE_VIBRATE; else -> AudioManager.RINGER_MODE_NORMAL }
        audio.ringerMode = mode
        val ok = audio.ringerMode == mode
        return Result(if (ok) text(de, "Tonmodus geändert: ${when(c.mode) { "silent" -> "lautlos"; "vibrate" -> "Vibration"; else -> "Klingeln" }}.", "Sound mode changed: ${c.mode}.") else text(de, "Android hat den Tonmodus nicht geändert.", "Android did not change the sound mode."), ok, if (ok) ({ audio.ringerMode = before }) else null)
    }
    fun media(action: String, de: Boolean): Result {
        val session = try {
            context.getSystemService(MediaSessionManager::class.java).getActiveSessions(ComponentName(context, IrisNotificationListener::class.java))
                .sortedByDescending { it.playbackState?.state == PlaybackState.STATE_PLAYING }.firstOrNull()
        } catch (_: SecurityException) { null }
        if (action == "info") {
            if (session == null) return Result(text(de, "Kein aktiver Player erreichbar. Aktiviere bei Bedarf den Benachrichtigungszugriff für Iris unter Dienste.", "No active player is accessible. Enable Notification access for Iris in Services if needed."), false)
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
    private fun policyNeeded(de: Boolean): Result {
        open(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
        return Result(text(de, "Erlaube Iris den Nicht-stören-Zugriff und wiederhole den Befehl.", "Allow Do Not Disturb access for Iris, then repeat the command."), false)
    }
    private fun open(intent: Intent) { try { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: RuntimeException) { } }
}
