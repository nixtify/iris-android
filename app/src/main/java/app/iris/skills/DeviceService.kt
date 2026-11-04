package app.iris.skills

import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.provider.MediaStore
import android.view.KeyEvent
import java.util.Locale
import org.stypox.dicio.iris.actions.ExtraCommand
import org.stypox.dicio.iris.actions.ExtraKind
import org.stypox.dicio.iris.actions.SpokenCalculator

/**
 * Small things the phone can do on request: battery, calculator, web search, opening a website, media keys, music
 * and task hand-over. Each reply says only what is true: when Iris hands something to another app and Android gives
 * no receipt, the reply says "handed over", not "done".
 */
class DeviceService(private val context: Context) {
    fun run(command: ExtraCommand, locale: Locale): String {
        val en = locale.language != "de"
        return when (command.kind) {
            ExtraKind.BATTERY -> battery(en)
            ExtraKind.CALCULATE -> calculate(command.text, locale, en)
            ExtraKind.SEARCH -> search(command, en)
            ExtraKind.WEBSITE -> website(command.text, en)
            ExtraKind.MEDIA -> media(command.text, en)
            ExtraKind.MUSIC -> music(command.text, en)
            ExtraKind.TASK -> task(command.text, en)
            ExtraKind.NOTIFICATIONS -> if (en) "Reading notifications needs a notification access that Iris does not have in this version."
                else "Zum Vorlesen von Benachrichtigungen braucht Iris einen Benachrichtigungszugriff, den es in dieser Version nicht gibt."
        }
    }

    private fun battery(en: Boolean): String {
        val i = context.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = i?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        if (level < 0 || scale <= 0) return if (en) "Android did not report the battery level." else "Android hat den Akkustand nicht gemeldet."
        val pct = level * 100 / scale
        val status = i?.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        return if (en) "The battery is at $pct percent${if (charging) " and charging" else ""}."
        else "Der Akku steht bei $pct Prozent${if (charging) " und lädt" else ""}."
    }

    private fun calculate(text: String, locale: Locale, en: Boolean): String {
        val r = SpokenCalculator.calculate(text, locale)
            ?: return if (en) "I could not work that out." else "Das konnte ich nicht ausrechnen."
        return "${r.expression} = ${r.number}" + if (r.rounded) (if (en) " (rounded)" else " (gerundet)") else ""
    }

    private fun start(intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
    } catch (_: ActivityNotFoundException) { false } catch (_: SecurityException) { false }

    private fun search(c: ExtraCommand, en: Boolean): String {
        val query = c.text.trim()
        if (query.isEmpty()) return if (en) "What should I search for?" else "Wonach soll ich suchen?"
        val ok = if (c.provider != null) start(Intent(Intent.ACTION_VIEW, Uri.parse(c.provider.url(query))))
        else start(Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, query))
        return when {
            !ok -> if (en) "No app could open that search." else "Keine App konnte diese Suche öffnen."
            en -> "Opened the search for \"$query\"."
            else -> "Die Suche nach \"$query\" wurde geöffnet."
        }
    }

    private fun website(target: String, en: Boolean): String {
        val url = if (target.contains("://")) target else "https://$target"
        val ok = start(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        return if (ok) (if (en) "Opened $target." else "$target wurde geöffnet.")
        else (if (en) "No app could open $target." else "Keine App konnte $target öffnen.")
    }

    private fun media(action: String, en: Boolean): String {
        val key = when (action) {
            "pause" -> KeyEvent.KEYCODE_MEDIA_PAUSE
            "play" -> KeyEvent.KEYCODE_MEDIA_PLAY
            "next" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "previous" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            else -> return if (en) "Android does not tell Iris what is playing in this version." else "Android sagt Iris in dieser Version nicht, was gerade läuft."
        }
        val audio = context.getSystemService(AudioManager::class.java)
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
        // A media key has no receipt: the player either reacts or it does not.
        return if (en) "Sent the media command to the player. Android does not confirm it." else "Den Medienbefehl an den Player gesendet. Android bestätigt ihn nicht."
    }

    private fun music(query: String, en: Boolean): String {
        if (query.isBlank()) return media("play", en)
        val intent = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).putExtra(SearchManager.QUERY, query)
        return if (start(intent)) (if (en) "Asked your music app to play \"$query\". It decides what that finds." else "Deine Musik-App wurde gebeten, \"$query\" abzuspielen. Sie entscheidet, was sie findet.")
        else (if (en) "No music app answered that request." else "Keine Musik-App hat diese Anfrage angenommen.")
    }

    private fun task(text: String, en: Boolean): String {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text).setPackage("org.tasks")
        val ok = start(send) || start(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))
        return if (ok) (if (en) "Handed \"$text\" to your task app. I cannot see whether it was saved." else "\"$text\" an deine Aufgaben-App übergeben. Ob es gespeichert wurde, kann ich nicht sehen.")
        else (if (en) "No task app was found." else "Es wurde keine Aufgaben-App gefunden.")
    }
}
