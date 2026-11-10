package app.iris.local

import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.provider.AlarmClock
import android.service.notification.StatusBarNotification
import app.iris.assistant.ChatCard
import app.iris.assistant.Reply
import app.iris.skills.IrisNotificationListener
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Additional native skills. Own short-lived questions never alter the neural model or its contract. */
class LocalActions(private val context: Context) {
    private val store = LocalStore(context)
    private val scheduler = ReminderScheduler(context)
    private val controls = DeviceControls(context)
    private data class Question(val at: Long = SystemClock.elapsedRealtime(), val labels: List<String> = emptyList(), val answer: (String, Int?) -> Reply)
    private var question: Question? = null
    private var undo: Pair<Long, () -> Reply>? = null
    val awaitingAnswer: Boolean get() = question?.let { SystemClock.elapsedRealtime() - it.at < 120_000 } == true
    fun clearQuestion() { question = null }
    private fun say(de: Boolean, a: String, b: String) = if (de) a else b
    private fun reply(de: Boolean, a: String, b: String, ok: Boolean = true) = Reply(say(de, a, b), ok)

    suspend fun handle(raw: String, locale: Locale): Reply? = withContext(Dispatchers.IO) {
        val de = locale.language == "de"
        val command = LocalCommands.parse(raw)
        val q = question
        if (q != null && !awaitingAnswer) question = null
        if (q != null && awaitingAnswer && (command == null || command == LocalCommand.Cancel)) {
            if (command == LocalCommand.Cancel || Regex("(?iu)^(?:nein|no|nein danke|no thanks)$").matches(raw.trim())) {
                question = null; return@withContext reply(de, "Abgebrochen.", "Cancelled.")
            }
            val index = choice(raw, q.labels)
            return@withContext q.answer(raw, index)
        }
        if (command == null) return@withContext null
        question = null
        when (command) {
            is LocalCommand.Timer -> timer(command.duration, de)
            is LocalCommand.Timers -> timers(command.cancel, locale)
            is LocalCommand.Remind -> reminder(command.title, command.whenText, de)
            is LocalCommand.Note -> if (command.text.isBlank()) {
                question = Question { input, _ -> question = null; add(LocalEntry(kind = EntryKind.NOTE, title = input.trim().take(500)), de) }
                reply(de, "Was soll ich notieren?", "What should I note?", false)
            } else add(LocalEntry(kind = EntryKind.NOTE, title = command.text.take(500)), de)
            is LocalCommand.AddItem -> add(LocalEntry(kind = EntryKind.LIST_ITEM, title = command.text.take(500), collection = command.collection), de)
            is LocalCommand.Read -> read(command.kind, command.collection, de)
            is LocalCommand.Delete -> select(command.kind, command.text, command.collection, de) { entry ->
                confirm(say(de, "„${entry.title}“ wirklich löschen?", "Delete “${entry.title}”?"), de) {
                    if (store.get(entry.id) == null) reply(de, "Der Eintrag existiert nicht mehr.", "The entry no longer exists.", false)
                    else { scheduler.cancel(entry); store.delete(entry.id); rememberUndo {
                        if (store.get(entry.id) != null) reply(de, "Der Eintrag wurde inzwischen verändert.", "The entry has changed since then.", false)
                        else { store.put(entry); if (entry.pending && entry.dueAt != null) scheduler.schedule(entry); reply(de, "Eintrag wiederhergestellt.", "Entry restored.") }
                    }; reply(de, "Gelöscht. Du kannst das rückgängig machen.", "Deleted. You can undo that.") }
                }
            }
            is LocalCommand.MoveReminder -> select(EntryKind.REMINDER, command.text, "", de) { entry ->
                val time = ReminderTime.parse(command.whenText)
                if (time == null) reply(de, "Bitte nenne einen eindeutigen zukünftigen Zeitpunkt, etwa morgen um 8 Uhr.", "Please give an unambiguous future time, such as tomorrow at 8 am.", false)
                else saveScheduled(entry.copy(dueAt = time.at, repeat = time.repeat, zone = ZoneId.systemDefault().id, pending = true, atTime = Instant.ofEpochMilli(time.at).atZone(ZoneId.systemDefault()).toLocalTime().toString()), de, entry)
            }
            is LocalCommand.Stopwatch -> stopwatch(command.action, de)
            is LocalCommand.Volume, is LocalCommand.Brightness, is LocalCommand.Tone, is LocalCommand.Media -> controls.run(command, de).let { r ->
                r.undo?.let { operation -> rememberUndo { operation(); reply(de, "Vorherigen Zustand wiederhergestellt.", "Previous setting restored.") } }
                Reply(r.text, r.ok)
            }
            is LocalCommand.Notifications -> readNotifications(command.app, de)
            is LocalCommand.NotificationReply -> notificationReply(command.app, command.message, de)
            is LocalCommand.RepeatingAlarm -> repeatingAlarm(command, de)
            LocalCommand.DismissAlarm -> confirm(say(de, "Den nächsten Wecker über die Uhr-App verwerfen?", "Ask the clock app to dismiss the next alarm?"), de) {
                start(Intent(AlarmClock.ACTION_DISMISS_ALARM).putExtra(AlarmClock.EXTRA_ALARM_SEARCH_MODE, AlarmClock.ALARM_SEARCH_MODE_NEXT), de)
            }
            is LocalCommand.Convert -> UnitConversion.convert(command.value, command.from, command.to)?.let { value ->
                Reply("${java.text.NumberFormat.getNumberInstance(locale).format(command.value)} ${command.from} = ${java.text.NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 6 }.format(value)} ${command.to}")
            } ?: reply(de, "Diese Einheiten kann ich nicht ineinander umrechnen.", "I cannot convert between those units.", false)
            is LocalCommand.Search -> start(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://duckduckgo.com/?q=" + android.net.Uri.encode(command.query))), de)
            LocalCommand.Undo -> {
                val action = undo; undo = null
                if (action == null || SystemClock.elapsedRealtime() - action.first > 300_000) reply(de, "Es gibt keine aktuelle Aktion zum Rückgängigmachen.", "There is no recent action to undo.", false)
                else try { action.second() } catch (_: RuntimeException) { reply(de, "Das Rückgängigmachen ist fehlgeschlagen.", "Undo failed.", false) }
            }
            LocalCommand.Help -> reply(de,
                "Zum Beispiel: Erinnere mich morgen um 8 Uhr an die Blumen. Zeig meine Erinnerungen. Notiere die Paketnummer. Setze Milch auf die Einkaufsliste. Lies die Einkaufsliste. Starte die Stoppuhr. Lautstärke auf 40 Prozent. Was läuft gerade? Du findest deine Einträge auch über das Notizsymbol oben.",
                "Try: Remind me tomorrow at 8 am to water the plants. Show my reminders. Note the parcel number. Add milk to my shopping list. Read my shopping list. Start the stopwatch. Volume to 40 percent. What is playing? You can also manage entries with the notebook button above.")
            LocalCommand.Cancel -> reply(de, "Abgebrochen.", "Cancelled.")
        }
    }

    private fun timer(duration: String, de: Boolean): Reply {
        val normalized = org.stypox.dicio.iris.nlu.Normalizer.normalize(duration)
        val seconds = org.stypox.dicio.iris.nlu.DurationExtractor.extract(normalized)?.seconds
        val valid = Regex("^(?:\\d{1,4}\\s*(?:stunden?|hours?|minuten?|minutes?|sekunden?|seconds?)(?:\\s+(?:und|and)?\\s*)?)+$").matches(normalized)
        if (!valid || seconds == null || seconds !in 1..604800) {
            question = Question { input, _ -> timer(input, de) }
            return reply(de, "Wie lange soll der Timer laufen? Zum Beispiel fünf Minuten.", "How long should the timer run? For example, five minutes.", false)
        }
        question = null
        return saveScheduled(LocalEntry(kind = EntryKind.TIMER, title = say(de, "Timer", "Timer"), dueAt = System.currentTimeMillis() + seconds * 1000), de)
    }
    private fun reminder(title: String, whenText: String?, de: Boolean): Reply {
        if (title.isBlank()) {
            question = Question { input, _ ->
                val c = LocalCommands.parse("${if (de) "erinnere mich an" else "remind me to"} $input") as? LocalCommand.Remind
                reminder(c?.title ?: input, c?.whenText ?: whenText, de)
            }
            return reply(de, "Woran soll ich dich erinnern?", "What should I remind you of?", false)
        }
        val parsed = whenText?.let { ReminderTime.parse(it) }
        if (parsed == null) {
            question = Question { input, _ -> reminder(title, input, de) }
            return reply(de, if (whenText == null) "Wann soll ich dich an „$title“ erinnern?" else "Den Zeitpunkt kann ich nicht eindeutig planen. Wann soll ich dich an „$title“ erinnern?",
                if (whenText == null) "When should I remind you about “$title”?" else "I cannot schedule that time unambiguously. When should I remind you about “$title”?", false)
        }
        question = null
        return saveScheduled(LocalEntry(kind = EntryKind.REMINDER, title = title.take(500), dueAt = parsed.at, repeat = parsed.repeat), de)
    }
    suspend fun createReminder(title: String, whenText: String?, locale: Locale): Reply = withContext(Dispatchers.IO) { reminder(title, whenText, locale.language == "de") }
    suspend fun createTimer(seconds: Int, title: String?, locale: Locale): Reply = withContext(Dispatchers.IO) {
        val de = locale.language == "de"
        if (seconds !in 1..604800) return@withContext reply(de, "Bitte wähle eine Dauer zwischen einer Sekunde und sieben Tagen.", "Choose a duration between one second and seven days.", false)
        saveScheduled(LocalEntry(kind = EntryKind.TIMER, title = title?.takeIf { it.isNotBlank() }?.take(500) ?: say(de, "Timer", "Timer"), dueAt = System.currentTimeMillis() + seconds * 1000L), de)
    }
    suspend fun timers(cancel: Boolean, locale: Locale): Reply = withContext(Dispatchers.IO) {
        val de = locale.language == "de"
        if (!cancel) return@withContext read(EntryKind.TIMER, "", de)
        select(EntryKind.TIMER, "", "", de) { entry -> confirm(say(de, "Timer „${entry.title}“ beenden?", "Cancel timer “${entry.title}”?"), de) {
            scheduler.cancel(entry); store.delete(entry.id)
            reply(de, "Timer beendet.", "Timer cancelled.")
        } }
    }
    private fun saveScheduled(entry: LocalEntry, de: Boolean, previous: LocalEntry? = null): Reply {
        previous?.let(scheduler::cancel)
        store.put(entry)
        val scheduled = scheduler.schedule(entry)
        rememberUndo {
            if (store.get(entry.id) != entry) return@rememberUndo reply(de, "Der Eintrag wurde inzwischen verändert.", "The entry has changed since then.", false)
            scheduler.cancel(entry)
            if (previous != null) { store.put(previous); if (previous.pending) scheduler.schedule(previous) } else store.delete(entry.id)
            reply(de, "Rückgängig gemacht.", "Undone.")
        }
        val detail = when {
            !scheduled -> say(de, " Die Planung ist fehlgeschlagen. Öffne die Einträge und versuche es erneut.", " Scheduling failed. Open your entries and try again.")
            !scheduler.notificationsAllowed(entry.kind) -> say(de, " Benachrichtigungen sind noch gesperrt. Erlaube sie über das Notizsymbol oben; erst dann kann Iris dich benachrichtigen.", " Notifications are blocked. Allow them using the notebook button above so Iris can notify you.")
            !scheduler.exactAllowed() -> say(de, " Ohne Zugriff auf genaue Alarme kann Android die Benachrichtigung verzögern.", " Without exact alarm access, Android may delay the notification.")
            else -> ""
        }
        val whenLabel = timeLabel(entry, de)
        return Reply(say(de, "In Iris gespeichert: „${entry.title}“, $whenLabel.", "Saved in Iris: “${entry.title}”, $whenLabel.") + detail,
            ok = scheduled && scheduler.notificationsAllowed(entry.kind), card = card(listOf(entry), de))
    }
    private fun add(entry: LocalEntry, de: Boolean): Reply {
        store.put(entry)
        rememberUndo {
            if (store.get(entry.id) != entry) reply(de, "Der Eintrag wurde inzwischen verändert.", "The entry has changed since then.", false)
            else { store.delete(entry.id); reply(de, "Eintrag entfernt.", "Entry removed.") }
        }
        return Reply(say(de, "In Iris gespeichert: „${entry.title}“.", "Saved in Iris: “${entry.title}”."), card = card(listOf(entry), de))
    }
    private fun entries(kind: EntryKind, collection: String) = store.all(kind).filter { (kind !in setOf(EntryKind.REMINDER, EntryKind.TIMER) || it.pending) && (collection.isBlank() || LocalCommands.collectionName(it.collection).equals(LocalCommands.collectionName(collection), true)) }
    private fun read(kind: EntryKind, collection: String, de: Boolean): Reply {
        val list = entries(kind, collection)
        if (list.isEmpty()) return reply(de, "Hier gibt es noch keine Einträge.", "There are no entries here yet.")
        val text = list.take(20).mapIndexed { i, e -> "${i + 1}. ${e.title}${e.dueAt?.let { if (kind == EntryKind.TIMER) {
            val seconds = ((it - System.currentTimeMillis()) / 1000).coerceAtLeast(0)
            say(de, " — noch ${seconds / 60} Min. ${seconds % 60} Sek.", " — ${seconds / 60} min ${seconds % 60} sec left")
        } else " — ${timeLabel(e, de)}" }.orEmpty()}" }.joinToString("\n")
        return Reply(text, card = card(list, de), spoken = text, quiet = true)
    }
    private fun card(entries: List<LocalEntry>, de: Boolean) = ChatCard.LocalItems(
        say(de, "In Iris", "In Iris"), entries.take(20).map { ChatCard.LocalItems.Item(it.id, it.title, listOf(it.collection, timeLabel(it, de)).filter { s -> s.isNotBlank() }.joinToString(" · ")) }, (entries.size - 20).coerceAtLeast(0), entries.firstOrNull()?.kind?.name ?: "REMINDER")
    private fun select(kind: EntryKind, name: String, collection: String, de: Boolean, selected: (LocalEntry) -> Reply): Reply {
        val all = entries(kind, collection)
        val index = name.toIntOrNull()?.minus(1)
        val matches = if (index != null) all.getOrNull(index)?.let(::listOf).orEmpty() else {
            val exact = all.filter { it.title.equals(name, true) }
            if (exact.isNotEmpty()) exact else all.filter { name.isBlank() || it.title.contains(name, true) }
        }
        if (matches.isEmpty()) return reply(de, "Kein passender Eintrag gefunden.", "No matching entry found.", false)
        if (matches.size == 1) return selected(matches.single())
        val labels = matches.take(20).map { it.title + if (it.dueAt != null) " — ${timeLabel(it, de)}" else "" }
        question = Question(labels = labels) { _, i -> if (i == null) reply(de, "Bitte wähle eine Nummer aus der Liste.", "Please choose a number from the list.", false)
            else { question = null; selected(matches[i]) } }
        return Reply(say(de, "Welchen Eintrag meinst du?", "Which entry do you mean?") + "\n" + labels.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n"), false)
    }
    private fun confirm(text: String, de: Boolean, execute: () -> Reply): Reply {
        question = Question { answer, _ ->
            if (Regex("(?iu)^(?:ja|ja bitte|bestätigen|yes|yes please|confirm)$").matches(answer.trim().trimEnd('.', '!'))) {
                question = null; execute()
            } else reply(de, "Bitte bestätige mit Ja oder brich mit Nein ab.", "Please confirm with yes or cancel with no.", false)
        }
        return Reply(text, false)
    }
    private fun choice(raw: String, labels: List<String>): Int? {
        val n = org.stypox.dicio.iris.nlu.Normalizer.normalize(raw).replace(Regex("^(?:nummer|number|die|den|the) "), "")
        val word = mapOf("erste" to 0, "ersten" to 0, "first" to 0, "zweite" to 1, "zweiten" to 1, "second" to 1, "dritte" to 2, "third" to 2)
        return (n.toIntOrNull()?.minus(1) ?: word[n] ?: labels.indexOfFirst { it.equals(raw.trim(), true) }.takeIf { it >= 0 })?.takeIf { it in labels.indices }
    }
    private fun rememberUndo(operation: () -> Reply) { undo = SystemClock.elapsedRealtime() to operation }
    private fun timeLabel(entry: LocalEntry, de: Boolean): String = entry.dueAt?.let {
        Instant.ofEpochMilli(it).atZone(ZoneId.of(entry.zone)).format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(if (de) Locale.GERMAN else Locale.ENGLISH)) +
            when(entry.repeat) { "daily" -> say(de, " · täglich", " · daily"); "weekdays" -> say(de, " · werktags", " · weekdays"); "weekly" -> say(de, " · wöchentlich", " · weekly"); else -> "" }
    }.orEmpty()
    private fun stopwatch(action: String, de: Boolean): Reply {
        val prefs = context.getSharedPreferences("iris-stopwatch", Context.MODE_PRIVATE)
        val boot = android.provider.Settings.Global.getInt(context.contentResolver, android.provider.Settings.Global.BOOT_COUNT, -1)
        var started = prefs.getLong("started", -1).takeIf { prefs.getInt("boot", -2) == boot } ?: -1
        var elapsed = prefs.getLong("elapsed", 0)
        val now = SystemClock.elapsedRealtime()
        if (started > now) started = -1
        when (action) {
            "start" -> if (started < 0) started = now
            "stop" -> { if (started >= 0) elapsed += now - started; started = -1 }
            "reset" -> { elapsed = 0; started = -1 }
        }
        prefs.edit().putLong("started", started).putLong("elapsed", elapsed).putInt("boot", boot).apply()
        val seconds = (elapsed + if (started >= 0) now - started else 0) / 1000
        val value = "%02d:%02d:%02d".format(seconds / 3600, seconds / 60 % 60, seconds % 60)
        return reply(de, "Stoppuhr: $value${if (started >= 0) " · läuft" else " · angehalten"}.", "Stopwatch: $value${if (started >= 0) " · running" else " · paused"}.")
    }
    private fun matchingNotifications(app: String): List<StatusBarNotification>? = IrisNotificationListener.current()?.filter { n ->
        val label = runCatching { context.packageManager.getApplicationLabel(context.packageManager.getApplicationInfo(n.packageName, 0)).toString() }.getOrDefault(n.packageName)
        n.packageName != context.packageName && !n.isOngoing && (app.isBlank() || label.contains(app, true) || n.notification.extras.getCharSequence("android.title")?.contains(app, true) == true)
    }?.sortedByDescending { it.postTime }
    private fun readNotifications(app: String, de: Boolean): Reply {
        val list = matchingNotifications(app) ?: return reply(de, "Aktiviere den Benachrichtigungszugriff für Iris unter Einstellungen, Dienste.", "Enable Notification access for Iris in Settings, Services.", false)
        if (list.isEmpty()) return reply(de, "Keine passenden Benachrichtigungen vorhanden.", "There are no matching notifications.")
        return Reply(list.take(10).joinToString("\n") { n -> listOf(n.notification.extras.getCharSequence("android.title"), n.notification.extras.getCharSequence("android.text")).filterNotNull().joinToString(": ").take(500) })
    }
    private fun notificationReply(app: String, message: String, de: Boolean): Reply {
        val all = matchingNotifications(app) ?: return reply(de, "Aktiviere zuerst den Benachrichtigungszugriff für Iris unter Dienste.", "First enable Notification access for Iris in Services.", false)
        val candidates = all.filter { n -> n.notification.actions?.any { a -> a.remoteInputs?.any { it.allowFreeFormInput } == true } == true }
        if (candidates.isEmpty()) return reply(de, "Keine passende Benachrichtigung mit Antwortfunktion vorhanden.", "No matching notification supports replies.", false)
        fun chosen(n: StatusBarNotification): Reply = confirm(say(de, "An „${n.notification.extras.getCharSequence("android.title") ?: app}“ antworten: „$message“?", "Reply to “${n.notification.extras.getCharSequence("android.title") ?: app}”: “$message”?"), de) {
            val fresh = IrisNotificationListener.current()?.firstOrNull { it.key == n.key && it.postTime == n.postTime }
            val action = fresh?.notification?.actions?.firstOrNull { a -> a.remoteInputs?.any { it.allowFreeFormInput } == true }
            if (action == null) reply(de, "Die Benachrichtigung hat sich geändert. Bitte beginne die Antwort erneut.", "The notification changed. Please start the reply again.", false)
            else try {
                val data = Intent()
                val inputs = action.remoteInputs.filter { it.allowFreeFormInput }.toTypedArray()
                RemoteInput.addResultsToIntent(inputs, data, Bundle().apply { inputs.forEach { putCharSequence(it.resultKey, message) } })
                action.actionIntent.send(context, 0, data)
                reply(de, "Antwort an die Nachrichten-App übergeben. Die Zustellung bestätigt sie selbst.", "Reply handed to the messaging app. It confirms delivery itself.")
            } catch (_: PendingIntent.CanceledException) { reply(de, "Die Antwortfunktion ist nicht mehr verfügbar.", "The reply action is no longer available.", false) }
        }
        if (candidates.size == 1) return chosen(candidates.single())
        val labels = candidates.take(20).map { it.notification.extras.getCharSequence("android.title")?.toString().orEmpty() }
        question = Question(labels = labels) { _, i -> if (i == null) reply(de, "Bitte wähle eine Nummer.", "Please choose a number.", false) else chosen(candidates[i]) }
        return Reply(say(de, "Welche Unterhaltung?", "Which conversation?") + "\n" + labels.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n"), false)
    }
    private fun repeatingAlarm(c: LocalCommand.RepeatingAlarm, de: Boolean): Reply {
        val parsed = ReminderTime.parse(c.whenText) ?: return reply(de, "Bitte nenne eine eindeutige Uhrzeit für den wiederkehrenden Wecker.", "Please give an unambiguous time for the repeating alarm.", false)
        val time = Instant.ofEpochMilli(parsed.at).atZone(ZoneId.systemDefault()).toLocalTime()
        return start(Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, time.hour).putExtra(AlarmClock.EXTRA_MINUTES, time.minute)
            .putExtra(AlarmClock.EXTRA_MESSAGE, "Iris").putIntegerArrayListExtra(AlarmClock.EXTRA_DAYS, ArrayList(c.days)), de)
    }
    private fun start(intent: Intent, de: Boolean): Reply = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        reply(de, "An die zuständige App übergeben. Bitte prüfe dort die Ausführung.", "Handed to the appropriate app. Please check the result there.")
    } catch (_: RuntimeException) { reply(de, "Keine App konnte diese Anfrage annehmen.", "No app could accept this request.", false) }
}
