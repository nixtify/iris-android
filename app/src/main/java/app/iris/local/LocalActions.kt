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
            if (command == LocalCommand.Cancel || NO.matches(raw.trim().trimEnd('.', '!'))) {
                question = null; return@withContext reply(de, "Abgebrochen.", "Cancelled.")
            }
            val index = choice(raw, q.labels)
            return@withContext q.answer(raw, index)
        }
        // "Stopp" or "Abbrechen" with nothing open is not ours: the Brain decides what it stops.
        if (command == null || command == LocalCommand.Cancel) return@withContext null
        question = null
        when (command) {
            is LocalCommand.Timer -> timer(command.duration, de)
            is LocalCommand.Timers -> timers(command.cancel, locale)
            is LocalCommand.TimerControl -> timerControl(command, de)
            is LocalCommand.Remind -> reminder(command.title, command.whenText, de)
            is LocalCommand.Note -> if (command.text.isBlank()) {
                question = Question { input, _ -> question = null; add(LocalEntry(kind = EntryKind.NOTE, title = input.trim().take(500)), de) }
                reply(de, "Was soll ich notieren?", "What should I note?", false)
            } else add(LocalEntry(kind = EntryKind.NOTE, title = command.text.take(500)), de)
            is LocalCommand.AddItem -> add(LocalEntry(kind = EntryKind.LIST_ITEM, title = command.text.take(500), collection = command.collection), de)
            is LocalCommand.Read -> read(command.kind, command.collection, de)
            is LocalCommand.Delete -> select(command.kind, command.text, command.collection, de, includeDone = true) { entry ->
                if (entry.kind == EntryKind.LIST_ITEM) remove(entry, de)
                else confirm(say(de, "„${entry.title}“ wirklich löschen?", "Delete “${entry.title}”?"), de) { remove(entry, de) }
            }
            is LocalCommand.Check -> select(EntryKind.LIST_ITEM, command.text, command.collection, de) { entry ->
                store.put(entry.copy(pending = false))
                rememberUndo {
                    if (store.get(entry.id) != entry.copy(pending = false)) reply(de, "Der Eintrag wurde inzwischen verändert.", "The entry has changed since then.", false)
                    else { store.put(entry); reply(de, "„${entry.title}“ ist wieder offen.", "“${entry.title}” is open again.") }
                }
                reply(de, "„${entry.title}“ abgehakt.", "Ticked off “${entry.title}”.")
            }
            is LocalCommand.ClearList -> {
                val list = store.all(EntryKind.LIST_ITEM).filter { LocalCommands.collectionName(it.collection).equals(command.collection, true) }
                if (list.isEmpty()) reply(de, "Die Liste „${command.collection}“ ist leer.", "The list “${command.collection}” is empty.")
                else confirm(say(de, "Alle ${list.size} Einträge der Liste „${list.first().collection}“ löschen?", "Delete all ${list.size} entries of the list “${list.first().collection}”?"), de) {
                    list.forEach { store.delete(it.id) }
                    rememberUndo { list.forEach { if (store.get(it.id) == null) store.put(it) }; reply(de, "Liste wiederhergestellt.", "List restored.") }
                    reply(de, "Liste geleert. Du kannst das rückgängig machen.", "List emptied. You can undo that.")
                }
            }
            is LocalCommand.MoveReminder -> select(EntryKind.REMINDER, command.text, "", de) { entry ->
                val time = ReminderTime.parse(command.whenText)
                if (time == null) reply(de, "Bitte nenne einen eindeutigen zukünftigen Zeitpunkt, etwa morgen um 8 Uhr.", "Please give an unambiguous future time, such as tomorrow at 8 am.", false)
                else saveScheduled(entry.copy(dueAt = time.at, repeat = time.repeat, zone = ZoneId.systemDefault().id, pending = true, atTime = Instant.ofEpochMilli(time.at).atZone(ZoneId.systemDefault()).toLocalTime().toString()), de, entry)
            }
            is LocalCommand.Stopwatch -> stopwatch(command.action, de)
            is LocalCommand.Media -> controls.run(command, de).let { r -> if (r.ok) Reply(r.text) else return@withContext null }
            is LocalCommand.Volume, is LocalCommand.Brightness, is LocalCommand.Tone -> controls.run(command, de).let { r ->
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
            LocalCommand.Help -> say(de,
                "Zum Beispiel:\n• Erinnere mich morgen um 8 Uhr an die Blumen\n• Timer für 10 Minuten\n• Notiere die Paketnummer 12345\n• Setze Milch auf die Einkaufsliste\n• Hake Milch ab\n• Starte die Stoppuhr\n• Lautstärke auf 40 Prozent\n• Fünf Meilen in Kilometern\nDeine Einträge findest du über das Listensymbol oben.",
                "For example:\n• Remind me tomorrow at 8 am to water the plants\n• Timer for 10 minutes\n• Note the parcel number 12345\n• Add milk to my shopping list\n• Tick off milk\n• Start the stopwatch\n• Volume to 40 percent\n• Five miles in kilometres\nYour entries are behind the list button at the top.").let { text ->
                // Read aloud as sentences, without the bullet signs.
                Reply(text, spoken = text.replace("• ", "").replace("\n", ". "))
            }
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
        return saveScheduled(LocalEntry(kind = EntryKind.TIMER, title = say(de, "Timer", "Timer"), dueAt = System.currentTimeMillis() + seconds * 1000, durationMs = seconds * 1000), de)
    }
    /** Pause, resume, restart or lengthen: with one timer it is that one, with several Iris asks which. */
    private fun timerControl(c: LocalCommand.TimerControl, de: Boolean): Reply {
        val millis = if (c.action != "extend") 0L else {
            val normalized = org.stypox.dicio.iris.nlu.Normalizer.normalize(c.duration)
            org.stypox.dicio.iris.nlu.DurationExtractor.extract(normalized)?.seconds?.takeIf { it in 1..86_400 }?.times(1000)
                ?: return reply(de, "Um wie viel soll ich den Timer verlängern? Sag zum Beispiel: Timer um zwei Minuten verlängern.", "By how much should I extend the timer? Say for example: extend the timer by two minutes.", false)
        }
        // A timer that has just rung can be started again; everything else needs one that is still on.
        val all = store.all(EntryKind.TIMER)
        val fitting = when (c.action) {
            "pause" -> all.filter { it.pending && !it.paused }
            "resume" -> all.filter { it.paused }
            "restart" -> all.filter { it.durationMs > 0 }
            else -> all.filter { it.pending }
        }
        if (fitting.isEmpty()) return when (c.action) {
            "pause" -> reply(de, if (all.any { it.paused }) "Der Timer ist schon pausiert." else "Gerade läuft kein Timer.", if (all.any { it.paused }) "The timer is already paused." else "No timer is running.", false)
            "resume" -> reply(de, "Es ist kein Timer pausiert.", "No timer is paused.", false)
            else -> reply(de, "Gerade läuft kein Timer.", "No timer is running.", false)
        }
        fun apply(entry: LocalEntry): Reply {
            val now = when (c.action) {
                "pause" -> scheduler.pause(entry.id)
                "resume" -> scheduler.resume(entry.id)
                "restart" -> scheduler.restart(entry.id)
                else -> scheduler.extend(entry.id, millis)
            } ?: return reply(de, "Der Timer ist inzwischen abgelaufen.", "The timer has ended in the meantime.", false)
            val left = LocalFormat.duration((now.leftAt(System.currentTimeMillis()) + 500) / 1000, de)
            val said = when (c.action) {
                "pause" -> say(de, "Timer pausiert bei $left.", "Timer paused at $left.")
                "resume" -> say(de, "Timer läuft weiter: noch $left.", "Timer resumed: $left left.")
                "restart" -> say(de, "Timer neu gestartet: $left.", "Timer restarted: $left.")
                else -> say(de, "Timer verlängert: noch $left.", "Timer extended: $left left.")
            }
            return Reply(said, card = card(listOf(now), de), spoken = said, quiet = true)
        }
        if (fitting.size == 1) return apply(fitting.single())
        val labels = fitting.take(20).map { it.title + " — " + LocalFormat.clock((it.leftAt(System.currentTimeMillis()) + 999) / 1000) }
        question = Question(labels = labels) { _, i -> if (i == null) reply(de, "Bitte wähle eine Nummer aus der Liste.", "Please choose a number from the list.", false) else { question = null; apply(fitting[i]) } }
        return Reply(say(de, "Welchen Timer meinst du?", "Which timer do you mean?") + "\n" + labels.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n"), false)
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
        saveScheduled(LocalEntry(kind = EntryKind.TIMER, title = title?.takeIf { it.isNotBlank() }?.take(500) ?: say(de, "Timer", "Timer"), dueAt = System.currentTimeMillis() + seconds * 1000L, durationMs = seconds * 1000L), de)
    }
    suspend fun timers(cancel: Boolean, locale: Locale): Reply = withContext(Dispatchers.IO) {
        val de = locale.language == "de"
        if (!cancel) return@withContext read(EntryKind.TIMER, "", de)
        val ringing = scheduler.ringing()
        if (ringing.isNotEmpty()) { ringing.forEach { scheduler.done(it.id) }; return@withContext reply(de, "Timer gestoppt.", "Timer stopped.") }
        select(EntryKind.TIMER, "", "", de) { entry ->
            scheduler.cancel(entry); store.delete(entry.id)
            rememberUndo {
                if (store.get(entry.id) != null || (!entry.paused && (entry.dueAt ?: 0) <= System.currentTimeMillis())) reply(de, "Der Timer lässt sich nicht mehr fortsetzen.", "The timer can no longer be resumed.", false)
                else { store.put(entry); scheduler.schedule(entry); reply(de, "Timer läuft wieder.", "Timer is running again.") }
            }
            reply(de, "Timer beendet.", "Timer cancelled.")
        }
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
            !scheduler.notificationsAllowed(entry.kind) -> say(de, " Benachrichtigungen sind noch gesperrt. Erlaube sie über das Listensymbol oben; erst dann kann Iris dich benachrichtigen.", " Notifications are blocked. Allow them with the list button at the top so Iris can notify you.")
            !scheduler.exactAllowed() -> say(de, " Ohne Zugriff auf genaue Alarme kann Android die Benachrichtigung verzögern.", " Without exact alarm access, Android may delay the notification.")
            else -> ""
        }
        val said = when {
            entry.kind == EntryKind.TIMER -> LocalFormat.duration((entry.leftAt(System.currentTimeMillis()) + 500) / 1000, de).let { say(de, "Timer läuft: $it.", "Timer started: $it.") }
            previous != null -> say(de, "Verschoben: „${entry.title}“, ${timeLabel(entry, de)}.", "Moved: “${entry.title}”, ${timeLabel(entry, de)}.")
            else -> say(de, "Erinnerung gespeichert: „${entry.title}“, ${timeLabel(entry, de)}.", "Reminder saved: “${entry.title}”, ${timeLabel(entry, de)}.")
        }
        // Without a warning the card says it all; the sentence is only spoken.
        return Reply(said + detail, ok = scheduled && scheduler.notificationsAllowed(entry.kind), card = card(listOf(entry), de), spoken = said + detail, quiet = detail.isEmpty())
    }
    private fun add(entry: LocalEntry, de: Boolean): Reply {
        store.put(entry)
        rememberUndo {
            if (store.get(entry.id) != entry) reply(de, "Der Eintrag wurde inzwischen verändert.", "The entry has changed since then.", false)
            else { store.delete(entry.id); reply(de, "Eintrag entfernt.", "Entry removed.") }
        }
        val said = if (entry.kind == EntryKind.LIST_ITEM) say(de, "„${entry.title}“ steht auf der Liste „${entry.collection}“.", "“${entry.title}” is on the list “${entry.collection}”.")
            else say(de, "Notiert: „${entry.title}“.", "Noted: “${entry.title}”.")
        return Reply(said, card = card(listOf(entry), de), spoken = said, quiet = true)
    }
    private fun entries(kind: EntryKind, collection: String, all: Boolean = false) = store.all(kind).filter { (all && kind != EntryKind.TIMER || kind == EntryKind.NOTE || it.pending) && (collection.isBlank() || LocalCommands.collectionName(it.collection).equals(LocalCommands.collectionName(collection), true)) }
    private fun read(kind: EntryKind, collection: String, de: Boolean): Reply {
        val list = entries(kind, collection)
        if (list.isEmpty()) return when (kind) {
            EntryKind.TIMER -> reply(de, "Gerade läuft kein Timer.", "No timer is running.")
            EntryKind.REMINDER -> reply(de, "Du hast keine offenen Erinnerungen.", "You have no open reminders.")
            EntryKind.NOTE -> reply(de, "Du hast noch keine Notizen.", "You have no notes yet.")
            EntryKind.LIST_ITEM -> reply(de, if (collection.isBlank()) "Deine Listen sind leer." else "Auf der Liste „$collection“ steht nichts Offenes.", if (collection.isBlank()) "Your lists are empty." else "Nothing is open on the list “$collection”.")
        }
        // Spoken without numbers and dashes; the card shows the same entries.
        val spoken = list.take(20).joinToString(". ") { e -> e.title + e.dueAt?.let { if (kind == EntryKind.TIMER) (if (e.paused) say(de, ", pausiert bei ", ", paused at ") else say(de, ", noch ", ", ")) + LocalFormat.duration(e.leftAt(System.currentTimeMillis()) / 1000, de) + (if (e.paused) "" else say(de, "", " left")) else ", ${timeLabel(e, de)}" }.orEmpty() } + "."
        return Reply(spoken, card = card(list, de, collection), spoken = spoken, quiet = true)
    }
    private fun card(entries: List<LocalEntry>, de: Boolean, collection: String = ""): ChatCard.LocalItems {
        val kind = entries.firstOrNull()?.kind ?: EntryKind.REMINDER
        val oneList = entries.map { it.collection }.distinct().singleOrNull()?.takeIf { kind == EntryKind.LIST_ITEM }
        val title = when (kind) {
            EntryKind.REMINDER -> if (entries.size == 1) say(de, "Erinnerung", "Reminder") else say(de, "Erinnerungen", "Reminders")
            EntryKind.TIMER -> "Timer"
            EntryKind.NOTE -> if (entries.size == 1) say(de, "Notiz", "Note") else say(de, "Notizen", "Notes")
            EntryKind.LIST_ITEM -> oneList ?: collection.ifBlank { say(de, "Listen", "Lists") }
        }
        return ChatCard.LocalItems(title, entries.take(8).map {
            ChatCard.LocalItems.Item(it.id, it.title,
                listOf(if (oneList == null) it.collection else "", if (kind == EntryKind.TIMER) "" else timeLabel(it, de)).filter { s -> s.isNotBlank() }.joinToString(" · "),
                dueAt = it.dueAt.takeIf { _ -> kind == EntryKind.TIMER }, startedAt = it.createdAt, done = !it.pending)
        }, (entries.size - 8).coerceAtLeast(0), kind.name)
    }
    private fun remove(entry: LocalEntry, de: Boolean): Reply {
        if (store.get(entry.id) == null) return reply(de, "Der Eintrag existiert nicht mehr.", "The entry no longer exists.", false)
        scheduler.cancel(entry); store.delete(entry.id)
        rememberUndo {
            if (store.get(entry.id) != null) reply(de, "Der Eintrag wurde inzwischen verändert.", "The entry has changed since then.", false)
            else { store.put(entry); if (entry.pending && entry.dueAt != null) scheduler.schedule(entry); reply(de, "Eintrag wiederhergestellt.", "Entry restored.") }
        }
        return reply(de, "„${entry.title}“ gelöscht. Du kannst das rückgängig machen.", "Deleted “${entry.title}”. You can undo that.")
    }
    private fun select(kind: EntryKind, name: String, collection: String, de: Boolean, includeDone: Boolean = false, selected: (LocalEntry) -> Reply): Reply {
        val all = entries(kind, collection, includeDone)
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
            if (YES.matches(answer.trim().trimEnd('.', '!'))) {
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
        LocalFormat.whenLabel(it, entry.zone, if (de) Locale.GERMAN else Locale.ENGLISH) + LocalFormat.repeatLabel(entry.repeat, de).let { r -> if (r.isEmpty()) "" else " · $r" }
    }.orEmpty()
    private companion object {
        val YES = Regex("(?iu)^(?:ja|jo|jep|jup|ja bitte|ja gerne|gerne|klar|genau|richtig|okay|ok|mach das|mach|bestätigen|yes|yeah|yep|yes please|sure|do it|confirm)$")
        val NO = Regex("(?iu)^(?:nein|nö|nee|nein danke|lieber nicht|doch nicht|no|nope|no thanks)$")
    }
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
