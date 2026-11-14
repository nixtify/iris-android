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
/**
 * Deprecated: timers, reminders, lists and notes are carried out by the Rust core (core/) first; this class is the fallback while it is
 * switched off or cannot load, and goes away with [LocalCommands] (see core/docs/MIGRATION.md). Do not add behaviour here.
 */
class LocalActions(private val context: Context) {
    private val store = LocalStore(context)
    private val scheduler = ReminderScheduler(context)
    private val controls = DeviceControls(context)
    /** [done]: what happens when the answer is "no", "that is all" or "never mind" instead of a value. Null: that cancels. */
    private data class Question(val at: Long = SystemClock.elapsedRealtime(), val labels: List<String> = emptyList(), val done: (() -> Reply)? = null, val list: String? = null, val answer: (String, Int?) -> Reply)
    private var question: Question? = null
    private var undo: Pair<Long, () -> Reply>? = null
    /** The list talked about last, for ten minutes: "und noch Käse" and "lösche Milch" then mean that list. */
    private var lastList: Pair<Long, String>? = null
    private fun rememberList(name: String) { if (name.isNotBlank()) lastList = SystemClock.elapsedRealtime() to name }
    private fun recentList(): String? = lastList?.takeIf { SystemClock.elapsedRealtime() - it.first < 600_000 }?.second
    private fun startOfToday(): Long = java.time.LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val awaitingAnswer: Boolean get() = question?.let { SystemClock.elapsedRealtime() - it.at < 120_000 } == true
    fun clearQuestion() { question = null }
    private fun say(de: Boolean, a: String, b: String) = if (de) a else b
    private fun reply(de: Boolean, a: String, b: String, ok: Boolean = true) = Reply(say(de, a, b), ok)

    suspend fun handle(raw: String, locale: Locale): Reply? = withContext(Dispatchers.IO) {
        val de = locale.language == "de"
        val command = LocalCommands.parse(raw).let { if (question != null && awaitingAnswer && it is LocalCommand.Read && LocalCommands.isBareListName(raw)) null else it }
        val q = question
        val openList = q?.list?.takeIf { awaitingAnswer }
        if (q != null && !awaitingAnswer) question = null
        if (q != null && awaitingAnswer && (command == null || command == LocalCommand.Cancel)) {
            val said = raw.trim().trimEnd('.', '!', '?', ',')
            // Ending a run of follow-up questions keeps what was already done; with nothing to keep it simply stops.
            if (q.done != null && (command == LocalCommand.Cancel || LocalCommands.isEnding(said))) { question = null; return@withContext q.done.invoke() }
            if (command == LocalCommand.Cancel || LocalCommands.isEnding(said)) {
                question = null; return@withContext reply(de, "Abgebrochen.", "Cancelled.")
            }
            // "Ja" to "Noch etwas?" is not an entry: Iris asks what.
            if (q.done != null && MORE.matches(LocalCommands.normalizeSpeech(said))) { question = q.copy(at = SystemClock.elapsedRealtime()); return@withContext reply(de, "Was noch?", "What else?", false) }
            // A question or a long sentence is not an entry either: the question is closed and the sentence goes on to be understood.
            if (q.done != null && LocalCommands.looksLikeASentence(said)) { question = null; return@withContext handle(raw, locale) }
            val index = choice(raw, q.labels)
            return@withContext q.answer(raw, index)
        }
        // Said right after a list was used: "und noch Käse", "dazu Eier": more for the same list.
        if (command == null && q == null) recentList()?.let { list ->
            Regex("(?iu)^(?:und |dann )?(?:noch|auch|außerdem|dazu|zusätzlich)(?!\\s+(?:mal|einmal|nicht|kein))\\s+(.+)$").matchEntire(raw.trim().trimEnd('.', '!', '?'))?.let { m ->
                val said = m.groupValues[1]
                if (said.split(Regex("\\s+")).size <= 6 && !LocalCommands.looksLikeASentence(said)) return@withContext addItems(list, said, de, guided = true)
            }
        }
        // A guess ("Entferne den Cache", "Der Test ist erledigt") is ours only if an entry of that name exists; else the sentence goes on to the network.
        val guess = (command as? LocalCommand.Check)?.takeIf { it.collection == LocalCommands.LOOSE }?.text ?: (command as? LocalCommand.Delete)?.takeIf { it.collection == LocalCommands.LOOSE }?.text
        if (guess != null) {
            val clean = guess.replace(Regex("(?iu)^(?:die|der|das|den|dem|meine|meinen|mein|eine|einen|ein) "), "").trim()
            val known = store.all(EntryKind.LIST_ITEM).any { it.title.contains(clean, true) }
            if (!known && !Regex("(?iu)hausaufgabe|homework").containsMatchIn(clean)) return@withContext null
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
            // While a list is being filled, an entry said without a list goes onto that list and the questions go on.
            is LocalCommand.AddItem -> {
                // Without a list named: the list being filled, the one talked about last, or the only one there is.
                val target = command.collection.ifBlank { openList ?: recentList() ?: store.collections().singleOrNull().orEmpty() }
                if (command.collection.isBlank() && openList != null && command.text.isNotBlank()) addItems(openList, command.text, de, guided = true) else addItems(target, command.text, de)
            }
            LocalCommand.Today -> today(de)
            is LocalCommand.Read -> read(command.kind, if (command.collection == "\u0000recent") recentList().orEmpty() else command.collection, de)
            is LocalCommand.Delete -> select(command.kind, command.text, command.collection.replace(LocalCommands.LOOSE, ""), de, includeDone = true) { entry ->
                if (entry.kind == EntryKind.LIST_ITEM) remove(entry, de)
                else confirm(say(de, "„${entry.title}“ wirklich löschen?", "Delete “${entry.title}”?"), de) { remove(entry, de) }
            }
            is LocalCommand.Check -> if (store.all(EntryKind.LIST_ITEM).none { it.pending && (command.collection.replace(LocalCommands.LOOSE, "").isBlank() || LocalCommands.sameList(it.collection, command.collection.replace(LocalCommands.LOOSE, ""))) && it.title.contains(command.text, true) } && Regex("(?iu)hausaufgabe|homework").containsMatchIn(command.text))
                // The homework of the school timetable is read-only: only entries on Iris' own lists can be ticked off.
                reply(de, "Die Hausaufgaben aus dem Stundenplan kann ich nicht abhaken, die kommen von deiner Schule. Auf deinen eigenen Listen hake ich sie gern ab, sag mir dann den Namen der Liste.", "I cannot tick off the homework from the school timetable, it comes from your school. On your own lists I can; tell me the list.", false)
            else select(EntryKind.LIST_ITEM, command.text, command.collection.replace(LocalCommands.LOOSE, ""), de) { entry ->
                store.put(entry.copy(pending = false))
                rememberUndo {
                    if (store.get(entry.id) != entry.copy(pending = false)) reply(de, "Der Eintrag wurde inzwischen verändert.", "The entry has changed since then.", false)
                    else { store.put(entry); reply(de, "„${entry.title}“ ist wieder offen.", "“${entry.title}” is open again.") }
                }
                reply(de, "„${entry.title}“ abgehakt.", "Ticked off “${entry.title}”.")
            }
            is LocalCommand.CheckAll -> {
                val open = store.all(EntryKind.LIST_ITEM).filter { it.pending && (command.collection.isBlank() || LocalCommands.sameList(it.collection, command.collection)) && (!command.today || it.createdAt >= startOfToday()) }.also { if (command.collection.isNotBlank()) rememberList(command.collection) }
                if (open.isEmpty()) reply(de, "Da ist nichts offen.", "Nothing is open there.")
                else {
                    open.forEach { store.put(it.copy(pending = false)) }
                    rememberUndo { open.forEach { if (store.get(it.id) == it.copy(pending = false)) store.put(it) }; reply(de, "Wieder offen.", "Open again.") }
                    reply(de, "Alles auf der Liste „${open.first().collection}“ abgehakt (${open.size}). Du kannst das rückgängig machen.", "Everything on the list “${open.first().collection}” is ticked off (${open.size}). You can undo that.")
                }
            }
            is LocalCommand.ClearList -> {
                val list = store.all(EntryKind.LIST_ITEM).filter { (command.collection.isBlank() || LocalCommands.sameList(it.collection, command.collection)) && (!command.today || it.createdAt >= startOfToday()) }.also { if (command.collection.isNotBlank()) rememberList(command.collection) }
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

    /**
     * A timer from a length ("fünf Minuten") or a clock time ("16:30 Uhr"). Without either Iris asks; and once she has had
     * to ask, she also asks what the timer should be called, so a timer can be set up one answer at a time.
     */
    private fun timerNamed(length: String, name: String, de: Boolean): Reply {
        val seconds = org.stypox.dicio.iris.nlu.DurationExtractor.extract(org.stypox.dicio.iris.nlu.Normalizer.normalize(length))?.seconds?.takeIf { it in 1..604800 } ?: return timer(length, de)
        question = null
        return saveScheduled(LocalEntry(kind = EntryKind.TIMER, title = name.take(500), dueAt = System.currentTimeMillis() + seconds * 1000L, durationMs = seconds * 1000L), de)
    }
    private fun timer(duration: String, de: Boolean, guided: Boolean = false): Reply {
        // "Timer für Nudeln 10 Minuten": the length is found wherever it stands, the rest is the name.
        val named = Regex("(?iu)(?:\\d+|\\p{L}+) ?(?:stunden?|std|minuten?|min|sekunden?|sek)\\b").find(org.stypox.dicio.iris.nlu.Normalizer.normalize(duration))?.let { found ->
            val n = org.stypox.dicio.iris.nlu.Normalizer.normalize(duration)
            val rest = (n.substring(0, found.range.first) + " " + n.substring(found.range.last + 1)).replace(Regex("(?iu)\\b(?:für|auf|von|mit|namens|der|den|dem|ein|einen|timer)\\b"), " ").replace(Regex("\\s+"), " ").trim()
            if (rest.isNotBlank() && !Regex("\\d").containsMatchIn(rest) && rest.split(' ').size <= 3 && !Regex("(?iu)^(?:und|and)$").matches(rest)) found.value to rest else null
        }
        if (named != null && !guided) return timerNamed(named.first, named.second.replaceFirstChar(Char::titlecase), de)
        val spoken = duration.replace(Regex("(?iu)\\b(?:eine |1 )?halbe stunde\\b"), "30 Minuten").replace(Regex("(?iu)\\b(?:eine |1 )?dreiviertel ?stunde\\b"), "45 Minuten").replace(Regex("(?iu)\\b(?:eine |1 )?viertel ?stunde\\b"), "15 Minuten")
            .replace(Regex("(?iu)\\banderthalb stunden\\b"), "90 Minuten").replace(Regex("(?iu)(\\d)\\s*(?:mins?|min\\.)(?=\\s|$)"), "$1 Minuten").replace(Regex("(?iu)(\\d)\\s*(?:std\\.?|h)(?=\\s|$)"), "$1 Stunden").replace(Regex("(?iu)(\\d)\\s*(?:sek\\.?|sec|s)(?=\\s|$)"), "$1 Sekunden").replace(Regex("(?iu)^(?:bis|um) "), "")
        val normalized = org.stypox.dicio.iris.nlu.Normalizer.normalize(spoken)
        val length = org.stypox.dicio.iris.nlu.DurationExtractor.extract(normalized)?.seconds
            ?.takeIf { Regex("^(?:\\d{1,4}\\s*(?:stunden?|std|h|hours?|minuten?|min|mins|minutes?|sekunden?|sek|seconds?)(?:\\s+(?:und|and)?\\s*)?)+$").matches(normalized) }
        // "16:30 Uhr", "um halb fünf": the timer runs until then.
        val until = if (length != null || duration.isBlank()) null else (ReminderTime.parse(spoken) ?: ReminderTime.parse((if (de) "um " else "at ") + spoken))?.takeIf { it.repeat.isEmpty() }?.at
        val seconds = length?.toLong() ?: until?.let { (it - System.currentTimeMillis()) / 1000 }
        if (seconds == null || seconds !in 1..604800) {
            question = Question { input, _ -> timer(input, de, guided = true) }
            return reply(de, "Wie lange soll der Timer laufen, oder bis wann? Zum Beispiel fünf Minuten oder 16:30 Uhr.", "How long should the timer run, or until when? For example five minutes, or 4:30 pm.", false)
        }
        fun start(name: String): Reply {
            question = null
            // A length counts from now, after the name was given; a clock time stays where it was said.
            val due = until ?: (System.currentTimeMillis() + seconds * 1000)
            return saveScheduled(LocalEntry(kind = EntryKind.TIMER, title = name.trim().take(500).ifBlank { "Timer" }, dueAt = due, durationMs = due - System.currentTimeMillis()), de)
        }
        if (!guided) return start("")
        question = Question(done = { start("") }) { input, _ -> start(input) }
        return reply(de, "Und wie soll der Timer heißen? Sag „egal“, wenn er keinen Namen braucht.", "And what should the timer be called? Say “never mind” if it needs no name.", false)
    }

    /**
     * Puts what was said on a list, one entry per thing named. What is missing is asked for, one question at a time: first
     * the list, then what belongs on it. Once Iris has had to ask, she keeps asking whether there is more until told that is all.
     */
    private fun addItems(collection: String, text: String, de: Boolean, guided: Boolean = false): Reply {
        if (collection.isBlank()) {
            question = Question { input, _ ->
                val typed = input.trim().trimEnd('.', '!', '?')
                // "Einkauf ist das, glaube ich": a list that exists and is named in the answer is the one meant.
                val known = store.collections().firstOrNull { c -> Regex("(?iu)(?<![\\p{L}])${Regex.escape(LocalCommands.collectionName(c))}(?![\\p{L}])").containsMatchIn(typed) }
                val said = known ?: LocalCommands.collectionName(typed.replace(Regex("(?iu)^(?:auf |zu |zur |in |on |to )?(?:meine[rn]? |die |der |my |the )?"), "").replace(Regex("(?iu)[,.].*$|\\s+(?:ist|bitte|glaube|denke)\\b.*$"), "")).replaceFirstChar(Char::titlecase)
                addItems(said, text, de, guided = true)
            }
            return reply(de, "Auf welche Liste?", "On which list?", false)
        }
        // An existing list keeps its own spelling.
        val name = (store.collections().firstOrNull { LocalCommands.sameList(it, collection) } ?: collection).also { rememberList(it) }
        val more = Question(done = { reply(de, "Gut, die Liste „$name“ steht.", "Good, the list “$name” is set.") }, list = name) { input, _ -> addItems(name, input, de, guided = true) }
        val items = LocalCommands.items(text)
        if (items.isEmpty()) {
            question = more
            return reply(de, "Was soll auf die Liste „$name“?", "What should go on the list “$name”?", false)
        }
        val entries = items.map { LocalEntry(kind = EntryKind.LIST_ITEM, title = it.take(500), collection = name) }
        store.putAll(entries)
        rememberUndo {
            entries.forEach { if (store.get(it.id) == it) store.delete(it.id) }
            reply(de, if (entries.size == 1) "Eintrag entfernt." else "Einträge entfernt.", if (entries.size == 1) "Entry removed." else "Entries removed.")
        }
        val titles = entries.joinToString(", ") { "„${it.title}“" }
        var said = say(de, if (entries.size == 1) "$titles steht auf der Liste „$name“." else "$titles stehen auf der Liste „$name“.",
            entries.joinToString(", ") { "“${it.title}”" } + (if (entries.size == 1) " is" else " are") + " on the list “$name”.")
        if (guided) { question = more; said += say(de, " Noch etwas?", " Anything else?") } else question = null
        return Reply(said, card = card(entries, de), spoken = said, quiet = !guided)
    }
    /**
     * A sentence the Brain took for something else (memory, an alarm, the anime tracker) but whose key words say it is about a note, a list or a
     * reminder. Reads when it is a question, otherwise starts the same questions as the plain commands. Null when nothing sensible can be done.
     */
    suspend fun fallback(kind: String, text: String, locale: Locale): Reply? = withContext(Dispatchers.IO) {
        val de = locale.language == "de"
        val asks = Regex("(?iu)^(?:was|welche|zeig|lies|gib|sag|habe|hab|wie viele)\\b|\\b(?:sehen|ansehen|anzeigen|vorlesen|durchlesen)\\b").containsMatchIn(text.trim())
        when (kind) {
            "note" -> if (asks) read(EntryKind.NOTE, "", de) else {
                val said = text.replace(Regex("(?iu)\\b(?:ich )?(?:möchte|will|würde gern(?:e)?|muss|kannst du|bitte)\\b|\\b(?:eine |meine )?notiz(?:en)?\\b|\\bnotier\\w*|\\baufschreib\\w*|\\bmir\\b|\\betwas\\b|\\bmachen\\b"), " ").replace(Regex("\\s+"), " ").trim(' ', ',', ':', '.')
                if (said.length < 3) { question_(Question { input, _ -> question = null; add(LocalEntry(kind = EntryKind.NOTE, title = input.trim().take(500)), de) }); reply(de, "Was soll ich notieren?", "What should I note?", false) }
                else add(LocalEntry(kind = EntryKind.NOTE, title = said.take(500)), de)
            }
            "list" -> {
                val name = Regex("(?iu)\\b(\\p{L}+?)s?(?:liste|zettel)\\b").find(text)?.groupValues?.get(1)?.takeIf { it.lowercase() !in setOf("meine", "meiner", "die", "der", "eine", "einer", "auf", "zur", "zu") }?.let(LocalCommands::collectionName).orEmpty()
                if (asks) read(EntryKind.LIST_ITEM, name, de)
                else if (Regex("(?iu)\\b(?:streich\\w*|lösch\\w*|entfern\\w*|nimm|abhak\\w*|hak\\w*|leer\\w*)\\b").containsMatchIn(text)) null
                else addItems(name, "", de)
            }
            "reminder" -> LocalCommands.parse("erinnere mich " + text.replace(Regex("(?iu)\\b(?:ich möchte|ich will|kannst du|bitte)\\b"), "").trim()).let { c -> (c as? LocalCommand.Remind)?.let { reminder(it.title, it.whenText, de) } }
            else -> null
        }
    }
    /** The Brain's own decision for one of the own features (list_add, list_read, list_remove, list_check, reminder_create, note_add, note_read). */
    suspend fun byAct(label: String, text: String, locale: Locale): Reply? = withContext(Dispatchers.IO) {
        val de = locale.language == "de"
        val list = LocalCommands.listNameIn(text)
        when (label) {
            "list_add" -> addItems(list.ifBlank { recentList() ?: store.collections().singleOrNull().orEmpty() }, LocalCommands.entryFrom(text), de)
            "list_read" -> read(EntryKind.LIST_ITEM, list, de)
            "note_read" -> read(EntryKind.NOTE, "", de)
            "note_add" -> LocalCommands.entryFrom(text).let { said ->
                if (said.length < 3) { question_(Question { input, _ -> question = null; add(LocalEntry(kind = EntryKind.NOTE, title = input.trim().take(500)), de) }); reply(de, "Was soll ich notieren?", "What should I note?", false) }
                else add(LocalEntry(kind = EntryKind.NOTE, title = said.take(500)), de)
            }
            "reminder_create" -> LocalCommands.parse("erinnere mich " + text.replace(Regex("(?iu)\\b(?:ich möchte|ich will|kannst du|bitte)\\b"), "").trim()).let { c -> (c as? LocalCommand.Remind)?.let { reminder(it.title, it.whenText, de) } ?: reminder("", null, de) }
            // Taking away and ticking off name an entry that exists, or a whole list: the same sentences the grammar knows, built from what was said.
            "list_remove", "list_check" -> {
                val all = Regex("(?iu)\\b(?:alle[ns]?|alles|komplett|sämtliche|leere?|räume)\\b").containsMatchIn(text)
                val titles = store.all(EntryKind.LIST_ITEM).map { it.title }.filter { text.contains(it, true) }
                val where = if (list.isBlank()) "" else " ${if (label == "list_remove") "von der" else "auf der"} Liste $list"
                val canned = when {
                    label == "list_remove" && all -> "Lösche alle Einträge in der Liste ${list.ifBlank { recentList().orEmpty() }}"
                    label == "list_check" && all -> "Hake alles auf der Liste ${list.ifBlank { recentList().orEmpty() }} ab"
                    titles.isNotEmpty() && label == "list_remove" -> "Lösche ${titles.first()}$where"
                    titles.isNotEmpty() -> "Hake ${titles.first()}${if (list.isBlank()) "" else " auf der Liste $list"} ab"
                    else -> null
                }
                if (canned == null) { question_(Question { input, _ -> question = null; kotlinx.coroutines.runBlocking { handle(if (label == "list_remove") "Lösche $input" else "Hake $input ab", locale) } ?: reply(de, "Das habe ich nicht gefunden.", "I did not find that.", false) }); reply(de, if (label == "list_remove") "Welchen Eintrag soll ich löschen?" else "Welchen Eintrag soll ich abhaken?", if (label == "list_remove") "Which entry should I delete?" else "Which entry should I tick off?", false) }
                else handle(canned, locale)
            }
            else -> null
        }
    }
    private fun question_(q: Question) { question = q }
    /** For the network's "new task" when no task app was named: the same list flow, with whatever it already heard. */
    suspend fun createItem(text: String, collection: String, locale: Locale): Reply = withContext(Dispatchers.IO) { addItems(collection, text, locale.language == "de") }
    suspend fun readList(collection: String, locale: Locale): Reply = withContext(Dispatchers.IO) { read(EntryKind.LIST_ITEM, collection, locale.language == "de") }
    fun hasLists(): Boolean = runCatching { store.collections().isNotEmpty() }.getOrDefault(false)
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
    private fun reminder(rawTitle: String, whenText: String?, de: Boolean): Reply {
        val title = LocalCommands.cleanTitle(rawTitle)
        val parsed = whenText?.let { ReminderTime.parse(it) }
        // Time first, then the name: "Um wie viel Uhr?" "16:30" "Wie soll sie heißen?" "Hund rausbringen".
        if (parsed == null && title.isBlank()) {
            question = Question { input, _ ->
                val c = LocalCommands.parse("${if (de) "erinnere mich" else "remind me"} $input") as? LocalCommand.Remind
                reminder(c?.title.orEmpty(), c?.whenText ?: input, de)
            }
            return reply(de, if (whenText == null) "Um wie viel Uhr, oder wann soll ich dich erinnern?" else "Den Zeitpunkt kann ich nicht eindeutig planen. Wann soll ich dich erinnern?",
                if (whenText == null) "At what time, or when should I remind you?" else "I cannot schedule that time unambiguously. When should I remind you?", false)
        }
        if (title.isBlank()) {
            question = Question { input, _ -> reminder(input, whenText, de) }
            return reply(de, "Wie soll die Erinnerung heißen?", "What should the reminder be called?", false)
        }
        if (parsed == null) {
            question = Question { input, _ -> reminder(title, input, de) }
            return reply(de, if (whenText == null) "Wann soll ich dich an „$title“ erinnern?" else "Den Zeitpunkt kann ich nicht eindeutig planen. Wann soll ich dich an „$title“ erinnern?",
                if (whenText == null) "When should I remind you about “$title”?" else "I cannot schedule that time unambiguously. When should I remind you about “$title”?", false)
        }
        question = null
        return saveScheduled(LocalEntry(kind = EntryKind.REMINDER, title = title.take(500), dueAt = parsed.at, repeat = parsed.repeat), de)
    }
    /** "Was muss ich heute tun?": today's reminders, and how much is still open on the lists. */
    private fun today(de: Boolean): Reply {
        val zone = ZoneId.systemDefault()
        val day = java.time.LocalDate.now(zone)
        val reminders = store.all(EntryKind.REMINDER).filter { it.pending && it.dueAt != null && Instant.ofEpochMilli(it.dueAt).atZone(zone).toLocalDate() == day }.sortedBy { it.dueAt }
        val open = store.all(EntryKind.LIST_ITEM).filter { it.pending }
        if (reminders.isEmpty() && open.isEmpty()) return reply(de, "Für heute steht bei mir nichts an.", "Nothing is planned for today.")
        val said = buildString {
            if (reminders.isNotEmpty()) append(say(de, "Heute: ", "Today: ") + reminders.joinToString(", ") { it.title + " " + timeLabel(it, de) } + ". ")
            if (open.isNotEmpty()) append(say(de, "Auf deinen Listen ${if (open.size == 1) "steht noch ein Eintrag" else "stehen noch ${open.size} Einträge"} offen.", "${open.size} ${if (open.size == 1) "entry is" else "entries are"} still open on your lists."))
        }.trim()
        return Reply(said, card = (reminders.ifEmpty { open }).let { card(it.take(8), de) }, spoken = said, quiet = false)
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
    private fun entries(kind: EntryKind, collection: String, all: Boolean = false) = store.all(kind).filter { (all && kind != EntryKind.TIMER || kind == EntryKind.NOTE || it.pending) && (collection.isBlank() || LocalCommands.sameList(it.collection, collection)) }
    private fun read(kind: EntryKind, collection: String, de: Boolean): Reply {
        if (kind == EntryKind.LIST_ITEM) rememberList(store.collections().firstOrNull { LocalCommands.sameList(it, collection) }.orEmpty())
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
    internal fun card(entries: List<LocalEntry>, de: Boolean, collection: String = ""): ChatCard.LocalItems {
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
    private fun select(kind: EntryKind, rawName: String, collection: String, de: Boolean, includeDone: Boolean = false, selected: (LocalEntry) -> Reply): Reply {
        val name = rawName.replace(Regex("(?iu)^(?:die|der|das|den|dem|meine|meinen|mein|eine|einen|ein) "), "").trim()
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
        LocalFormat.whenLabel(it, entry.zone, if (de) Locale.GERMAN else Locale.ENGLISH, timeFormatter = app.iris.skills.ClockFormat.formatter(context, if (de) Locale.GERMAN else Locale.ENGLISH)) + LocalFormat.repeatLabel(entry.repeat, de).let { r -> if (r.isEmpty()) "" else " · $r" }
    }.orEmpty()
    private companion object {
        val YES = Regex("(?iu)^(?:ja|jo|jep|jup|ja bitte|ja gerne|gerne|klar|genau|richtig|okay|ok|mach das|mach|bestätigen|yes|yeah|yep|yes please|sure|do it|confirm)$")
        /** "That is all", "never mind": ends a run of follow-up questions without cancelling what was already done. */
        private val MORE = Regex("^(?:ja|jap|jo|yes|yeah|yep|klar|gerne|gern|ja bitte|ja gerne|ja klar|bitte|doch|noch etwas|noch was|ja noch etwas|ja noch was)$")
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
