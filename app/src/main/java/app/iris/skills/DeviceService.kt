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
    private val tasks = CalDavTasks(context)

    suspend fun run(command: ExtraCommand, locale: Locale): String {
        val en = locale.language != "de"
        return when (command.kind) {
            ExtraKind.BATTERY -> battery(en) + (if (Regex("(?iu)\\b(?:hours?|stunden|how long|wie lange|time left|restlaufzeit)\\b").containsMatchIn(command.text)) (if (en) " Android does not tell me how many hours are left." else " Wie viele Stunden noch bleiben, sagt Android mir nicht.") else "")
            ExtraKind.CALCULATE -> calculate(command.text, locale, en)
            ExtraKind.SEARCH -> search(command, en)
            ExtraKind.WEBSITE -> website(command.text, en)
            ExtraKind.MEDIA -> media(command.text, en)
            ExtraKind.MUSIC -> music(command.text, en)
            ExtraKind.TASK -> task(command.text, en)
            ExtraKind.NOTIFICATIONS -> notifications(command.text, en)
        }
    }

    /** Reads aloud the notifications of the app [app] (matched by its name), if Notification access is on. */
    private fun notifications(app: String, en: Boolean): String {
        val list = IrisNotificationListener.current()
            ?: return if (en) "I need Notification access for that. Switch it on for Iris in Settings, Services."
            else "Dafür brauche ich den Benachrichtigungszugriff. Schalte ihn für Iris unter Einstellungen, Dienste ein."
        val pm = context.packageManager
        val wanted = app.trim().lowercase(Locale.ROOT)
        val matching = list.filter { n ->
            val label = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(n.packageName, 0)).toString() }.getOrDefault(n.packageName)
            label.lowercase(Locale.ROOT).contains(wanted) && !n.isOngoing
        }
        if (matching.isEmpty()) return if (en) "There are no notifications from $app right now." else "Von $app liegen gerade keine Benachrichtigungen vor."
        return matching.take(5).joinToString("\n") { n ->
            val e = n.notification.extras
            val title = e.getCharSequence(android.app.Notification.EXTRA_TITLE)?.toString().orEmpty()
            val text = e.getCharSequence(android.app.Notification.EXTRA_TEXT)?.toString().orEmpty()
            "• " + listOf(title, text).filter { it.isNotBlank() }.joinToString(": ").take(240)
        }
    }

    /** Battery percent and whether it charges, or null if Android did not say. */
    fun batteryStatus(): Pair<Int, Boolean>? {
        val i = context.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = i?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        if (level < 0 || scale <= 0) return null
        val status = i?.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        return level * 100 / scale to (status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL)
    }

    /** The calculation as a pair (expression, result), or null. */
    fun calculation(text: String, locale: Locale): Pair<String, String>? =
        SpokenCalculator.calculate(text, locale)?.let { it.expression.trimEnd('.', ' ') to it.number.toString() }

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

    /**
     * How long the battery lasts. Android gives no "time left" value for a battery that is discharging, so this is a rough estimate from what the phone
     * reports right now (remaining charge / present current); it is said as an estimate. Charging: Android's own time to full (API 28+). Null if nothing can be said.
     */
    fun batteryTimeLeft(en: Boolean): String? {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager ?: return null
        val st = batteryStatus() ?: return null
        if (st.second) {
            if (android.os.Build.VERSION.SDK_INT >= 28) {
                val ms = bm.computeChargeTimeRemaining()
                if (ms > 0) { val m = ms / 60000; return if (en) "Fully charged in about ${m / 60} h ${m % 60} min." else "Voll geladen in etwa ${m / 60} Std. ${m % 60} Min." }
            }
            return null
        }
        val counter = bm.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)   // microampere-hours left
        val current = kotlin.math.abs(bm.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)) // microamperes now
        if (counter <= 0 || counter == Long.MIN_VALUE || current < 1000 || current == Long.MIN_VALUE) return null
        val minutes = (counter.toDouble() / current * 60).toLong()
        if (minutes !in 10..6000) return null
        val h = minutes / 60; val m = minutes % 60
        return if (en) "At the present drain that is roughly $h h $m min. This is only a rough estimate and changes with what you do."
        else "Beim jetzigen Verbrauch sind das etwa $h Std. $m Min. Das ist nur eine grobe Schätzung und ändert sich, je nachdem was du machst."
    }

    private fun calculate(text: String, locale: Locale, en: Boolean): String {
        val r = SpokenCalculator.calculate(text, locale)
            ?: return if (en) "I could not work that out." else "Das konnte ich nicht ausrechnen."
        return "${r.expression.trimEnd('.', ' ')} = ${r.number}" + if (r.rounded) (if (en) " (rounded)" else " (gerundet)") else ""
    }

    private fun start(intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
    } catch (_: ActivityNotFoundException) { false } catch (_: SecurityException) { false }

    private fun search(c: ExtraCommand, en: Boolean): String {
        val query = c.text.trim()
        if (query.isEmpty()) return if (en) "What should I search for?" else "Wonach soll ich suchen?"
        val engine = c.provider ?: org.stypox.dicio.iris.actions.SearchProvider.find(context.getSharedPreferences("iris-search", Context.MODE_PRIVATE).getString("engine", null))
        val ok = if (engine != null) start(Intent(Intent.ACTION_VIEW, Uri.parse(engine.url(query))))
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

    /** Adds the task on the user's CalDAV server if one is set up (and says so only on a real 201); otherwise hands it to Tasks.org. */
    private suspend fun task(text: String, en: Boolean): String {
        val local = TasksOrg(context)
        if (local.installed) {
            val strings = context.createConfigurationContext(android.content.res.Configuration(context.resources.configuration).apply { setLocale(if (en) java.util.Locale.ENGLISH else java.util.Locale.GERMAN) })
            return if (start(local.createIntent(text))) strings.getString(com.anisync.android.R.string.tasks_org_handed_over, text)
                else strings.getString(com.anisync.android.R.string.tasks_org_open_failed)
        }
        if (tasks.configured) {
            return when (val r = tasks.add(text)) {
                is TaskResult.Ok -> if (en) "Added \"$text\" to your task list on the server." else "\"$text\" steht jetzt auf deiner Aufgabenliste auf dem Server."
                is TaskResult.Failed -> taskFailure(r.failure, en)
            }
        }
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text).setPackage("org.tasks")
        val ok = start(send) || start(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))
        return if (ok) (if (en) "Handed \"$text\" to your task app. I cannot see whether it was saved. Set up a CalDAV server in Settings, Services to have Iris save it for real." else "\"$text\" an deine Aufgaben-App übergeben. Ob es gespeichert wurde, kann ich nicht sehen. Mit einem CalDAV-Server unter Einstellungen, Dienste speichert Iris es wirklich.")
        else (if (en) "No task app was found." else "Es wurde keine Aufgaben-App gefunden.")
    }

    suspend fun openTasks(en: Boolean): String {
        if (!tasks.configured) return if (en) "No task server is set up. Add one in Settings, Services." else "Es ist kein Aufgabenserver eingerichtet. Richte einen unter Einstellungen, Dienste ein."
        return when (val r = tasks.open()) {
            is TaskResult.Ok -> if (r.value.isEmpty()) (if (en) "No open tasks on the server." else "Keine offenen Aufgaben auf dem Server.")
                else r.value.joinToString("\n") { "• $it" }
            is TaskResult.Failed -> taskFailure(r.failure, en)
        }
    }

    private fun taskFailure(f: TaskFailure, en: Boolean) = when (f) {
        TaskFailure.SETUP -> if (en) "The task server is not set up." else "Der Aufgabenserver ist nicht eingerichtet."
        TaskFailure.LOGIN -> if (en) "The task server rejected the login." else "Der Aufgabenserver hat die Anmeldung abgelehnt."
        TaskFailure.NETWORK -> if (en) "I could not reach the task server." else "Ich habe den Aufgabenserver nicht erreicht."
        TaskFailure.REFUSED -> if (en) "The task server refused this. Is the address a to-do list?" else "Der Aufgabenserver hat das abgelehnt. Ist die Adresse eine Aufgabenliste?"
        TaskFailure.RESPONSE -> if (en) "The task server answered in a way I could not use." else "Der Aufgabenserver hat in einer Form geantwortet, die ich nicht nutzen kann."
    }
}
