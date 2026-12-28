package app.iris.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.assistant.ChatCard
import app.iris.capabilities.HiltTestApp
import app.iris.local.EntryKind
import app.iris.local.LocalEntry
import app.iris.local.LocalStore
import app.iris.local.Phone.allowNotifications
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Many rounds of many ways of asking for the four own features (timers, reminders, lists, notes): adding, reading, deleting, ticking
 * off, cancelling, with the mistakes speech recognition makes. Everything goes through the Rust core, the assistant's first stop.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HiltTestApp::class)
class FeatureStormTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val store = LocalStore(context)
    private val notes = app.iris.notes.NoteFixtures(context)
    @Before fun allow() = allowNotifications(context)

    private val failures = mutableListOf<String>()
    private var checks = 0
    private var round = ""

    private fun waiting() = app.iris.core.CoreBridge.awaitingAnswer()
    private fun reset() { notes.clear(); EntryKind.entries.forEach { k -> store.all(k).forEach { store.delete(it.id) } } }
    /** Everything goes through the Rust core, as in the app. */
    private fun say(text: String): app.iris.assistant.Reply? = onOwnThread {
        app.iris.core.CoreBridge.ask(context, text, "de")?.let { r -> app.iris.assistant.Reply(r.text, ok = r.ok, card = r.entries.takeIf { it.isNotEmpty() }?.let { app.iris.core.EntryCards.card(context, it, true, r.cardTitle) }) }
    }

    /** The core calls into Android code that needs the main looper: run it on another thread and keep the main looper turning meanwhile. */
    private fun <T> onOwnThread(block: () -> T?): T? {
        val out = java.util.concurrent.atomic.AtomicReference<Any?>()
        val t = Thread { out.set(block()) }
        t.start()
        val end = System.currentTimeMillis() + 30_000
        while (t.isAlive && System.currentTimeMillis() < end) { org.robolectric.shadows.ShadowLooper.idleMainLooper(20, java.util.concurrent.TimeUnit.MILLISECONDS); t.join(5) }
        @Suppress("UNCHECKED_CAST") return out.get() as T?
    }
    /** "Einkauf", "Einkaufs" and "Einkaufsliste" are one list. */
    private fun sameList(a: String, b: String): Boolean {
        fun key(x: String) = app.iris.core.EntryCards.collectionName(x).lowercase().trim().removeSuffix("s")
        return key(a) == key(b)
    }
    private fun titles(kind: EntryKind, list: String? = null) = store.all(kind).filter { list == null || sameList(it.collection, list) }.map { it.title }.sorted()
    private fun open(list: String) = store.all(EntryKind.LIST_ITEM).filter { it.pending && sameList(it.collection, list) }.map { it.title }.sorted()
    private fun cardTitles(r: app.iris.assistant.Reply?) = (r?.card as? ChatCard.LocalItems)?.items?.map { it.title }.orEmpty().sorted()
    private fun check(what: String, ok: Boolean, detail: () -> String = { "" }) { checks++; if (!ok) failures += "[$round] $what ${detail()}" }
    private fun case(name: String, setup: () -> Any? = {}, body: () -> Unit) { reset(); setup(); try { body() } catch (e: Exception) { failures += "[$round] $name crashed: ${e.javaClass.simpleName} ${e.message}" } }
    private fun listWith(vararg items: String, list: String = "Einkauf") { items.forEach { say("Füge $it zur $list-liste hinzu".replace("Einkauf-liste", "Einkaufsliste")) } }
    private fun fill(vararg items: String, list: String = "Einkauf") { store.putAll(items.map { LocalEntry(kind = EntryKind.LIST_ITEM, title = it, collection = list) }) }
    private fun dueMinutes(e: LocalEntry): Pair<Int, Int> = Instant.ofEpochMilli(e.dueAt!!).atZone(ZoneId.systemDefault()).let { it.hour to it.minute }

    @Test fun eightRounds() {
        round1(); round2(); round3(); round4(); round5(); round6(); round7(); round8(); round9(); round10(); round11(); round12(); round13(); round14()
        println("FeatureStorm: $checks checks, ${failures.size} failures")
        failures.forEach { println("FAIL $it") }
        assertTrue("${failures.size} of $checks checks failed:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    private fun round1() { round = "R1 add to lists"
        val adds = listOf(
            "Füge Milch zur Einkaufsliste hinzu", "Setze Milch auf die Einkaufsliste", "Setz Milch auf meine Einkaufsliste", "Schreibe Milch auf die Einkaufsliste",
            "Packe Milch auf die Liste Einkauf", "Trag Milch in die Einkaufsliste ein", "Milch zur Einkaufsliste hinzufügen", "Kannst du Milch auf die Einkaufsliste setzen?",
            "füge milch zu meiner einkaufs liste hinzu", "Füge Milch zu meiner Einkaufsliste hin zu", "Bitte füge Milch zur Einkaufsliste hinzu", "Ich möchte gerne Milch auf die Einkaufsliste setzen",
            "Füge Milch zu meiner Liste Einkauf hinzu", "Ähm, füge Milch zur Einkaufsliste hinzu", "Füge Milch zur Einkaufsliste hinzu, danke", "Könntest du bitte Milch auf meine Einkaufsliste setzen",
            "Setze Milch auf die Einkaufsliste bitte", "Tu Milch auf die Einkaufsliste", "Nimm Milch auf die Einkaufsliste auf", "Setze Milch auf die Einkaufsliste.")
        adds.forEach { u -> case(u) { say(u); check("“$u” puts Milch on Einkauf", open("Einkauf") == listOf("Milch")) { "got ${titles(EntryKind.LIST_ITEM)}" } } }
        case("two items") { say("Setze Brot und Eier auf die Einkaufsliste"); check("two items", open("Einkauf") == listOf("Brot", "Eier")) { "${open("Einkauf")}" } }
        case("three items") { say("Füge Äpfel, Birnen und Bananen zur Einkaufsliste hinzu"); check("three", open("Einkauf") == listOf("Äpfel", "Bananen", "Birnen").sorted()) { "${open("Einkauf")}" } }
        case("quantity") { say("Füge 16 Brötchen zur Einkaufsliste hinzu"); check("quantity", open("Einkauf") == listOf("16 Brötchen")) { "${open("Einkauf")}" } }
        case("Spiele 1") { say("Füge Zelda zur Spieleliste hinzu"); check("list is called Spiele", open("Spiele") == listOf("Zelda")) { "${store.collections()}" } }
        case("Spiele 2") { say("Setze Zelda auf die Liste Spiele"); check("list is called Spiele", open("Spiele") == listOf("Zelda")) { "${store.collections()}" } }
        case("own name") { say("Füge Hose zur Liste Kleidung hinzu"); check("list Kleidung", open("Kleidung") == listOf("Hose")) { "${store.collections()}" } }
        case("no duplicate lists", { fill("Brot") }) { say("Füge Milch zur Einkaufsliste hinzu"); check("one list only", store.collections().size == 1) { "${store.collections()}" } }
    }

    private fun round2() { round = "R2 read lists"
        val setup = { fill("Milch", "Brot"); fill("Zelda", list = "Spiele") }
        listOf("Was steht auf meiner Einkaufsliste", "Was steht auf der Liste Einkauf?", "Was steht alles auf meiner Einkaufsliste", "Zeig mir meine Einkaufsliste", "Lies mir die Einkaufsliste vor",
            "Was steht auf meiner Liste einkaufen", "Was steht denn auf der Einkaufsliste?", "zeig mir die liste einkauf", "Was steht eigentlich auf meiner Einkaufsliste").forEach { u ->
            case(u, setup) { val r = say(u); check("“$u” shows the shopping list", cardTitles(r) == listOf("Brot", "Milch")) { "got ${cardTitles(r)} / ${r?.text}" } }
        }
        listOf("Was steht auf der Spieleliste", "Zeig mir meine Spieleliste", "Was steht auf der Liste Spiele").forEach { u ->
            case(u, setup) { val r = say(u); check("“$u” shows the game list", cardTitles(r) == listOf("Zelda")) { "got ${cardTitles(r)}" } }
        }
        case("all lists", setup) { val r = say("Zeig meine Listen"); check("all lists", cardTitles(r).containsAll(listOf("Milch", "Zelda"))) { "got ${cardTitles(r)} / ${r?.text}" } }
        case("empty list", {}) { val r = say("Was steht auf meiner Einkaufsliste"); check("empty list says so", r?.text?.isNotBlank() == true) }
    }

    private fun round3() { round = "R3 reminders"
        fun saved(): List<LocalEntry> = store.all(EntryKind.REMINDER)
        case("tomorrow 8") { say("Erinnere mich morgen um 8 Uhr an den Zahnarzt"); val e = saved().singleOrNull(); check("Zahnarzt 8:00", e?.title == "Zahnarzt" && dueMinutes(e) == (8 to 0)) { "${saved().map { it.title }}" } }
        listOf("Erinnere mich um 16:30 Uhr an den Hund", "Erinnere mich an den Hund um 16:30 Uhr", "Erinner mich um 16.30 Uhr an den Hund", "Erinnere mich um 16:30 Uhr an Hund",
            "Ja, erinnere mich um 16:30 Uhr an den Hund", "Kannst du mich um 16:30 Uhr an den Hund erinnern").forEach { u ->
            case(u) { say(u); val e = saved().singleOrNull(); check("“$u” Hund 16:30", e?.title == "Hund" && dueMinutes(e) == (16 to 30)) { "${saved().map { it.title }} ${saved().firstOrNull()?.dueAt?.let { dueMinutes(saved().first()) }}" } }
        }
        listOf("Erinnere mich um 16:30 Uhr, dass ich den Hund rausbringen muss", "Erinnere mich um 16:30 Uhr daran, den Hund rauszubringen", "Erstelle eine Erinnerung für 16:30 Uhr Hund rausbringen",
            "Kannst du mir eine Erinnerung erstellen für 16:30 Hund rausbringen", "Stelle mir eine Erinnerung für 16:30 Uhr Hund rausbringen ein", "Erstelle mir eine Aufgabe um 16:30 Uhr Hund rausbringen",
            "Ja, stelle mir eine Erinnerung oder erinnere mich um 16:30 Uhr Hund rausbringen", "Erinnerung 16:30 Uhr Hund rausbringen").forEach { u ->
            case(u) { say(u); val e = saved().singleOrNull(); check("“$u” Hund rausbringen 16:30", e != null && e.title.startsWith("Hund raus") && dueMinutes(e) == (16 to 30)) { "${saved().map { it.title }}" } }
        }
        case("dinner") { say("Ja, stelle mir eine Erinnerung oder erinnere mich an morgen 19.30 Uhr Döner essen gehen."); val e = saved().singleOrNull(); check("Döner essen gehen 19:30", e?.title == "Döner essen gehen" && dueMinutes(e) == (19 to 30)) { "${saved().map { it.title }}" } }
        case("in 20 minutes") { say("Erinnere mich in 20 Minuten an die Wäsche"); val e = saved().singleOrNull(); check("Wäsche in 20", e?.title == "Wäsche" && (e.dueAt!! - System.currentTimeMillis()) in 19 * 60_000..21 * 60_000) { "${saved().map { it.title }}" } }
        case("tomorrow dinner 2") { say("Erstelle eine Erinnerung für morgen 19:30 Uhr Döner essen gehen"); val e = saved().singleOrNull(); check("dinner 19:30", e?.title == "Döner essen gehen" && dueMinutes(e) == (19 to 30)) { "${saved().map { it.title }}" } }
        case("guided: time first, then name") {
            val a = say("Erstelle eine Aufgabe"); check("asks the time first", a?.text?.contains("Uhr") == true) { a?.text.orEmpty() }
            val b = say("um 16:30 Uhr"); check("then asks the name", b?.text?.contains("heißen") == true) { b?.text.orEmpty() }
            say("Hund rausbringen"); val e = saved().singleOrNull(); check("saved", e?.title == "Hund rausbringen" && dueMinutes(e) == (16 to 30)) { "${saved().map { it.title }}" }
        }
        case("guided: both in one answer") { say("Erstelle eine Erinnerung"); say("um 16:30 Uhr dass ich den Hund rausbringen muss"); val e = saved().singleOrNull(); check("saved from one answer", e?.title == "Hund rausbringen") { "${saved().map { it.title }}" } }
        case("guided: bare") {
            say("Erinnere mich"); say("morgen um 9"); say("den Zahnarzt anrufen"); val e = saved().singleOrNull(); check("Zahnarzt anrufen 9:00", e?.title == "Zahnarzt anrufen" && dueMinutes(e) == (9 to 0)) { "${saved().map { it.title }}" } }
        case("guided: what first") { say("Erinnere mich an den Zahnarzt"); say("morgen um 9 Uhr"); val e = saved().singleOrNull(); check("Zahnarzt 9:00", e?.title == "Zahnarzt" && dueMinutes(e) == (9 to 0)) { "${saved().map { it.title }}" } }
        case("undo") { say("Erinnere mich in 20 Minuten an die Wäsche"); say("Rückgängig"); check("undone", saved().isEmpty()) }
        case("delete reminder") { say("Erinnere mich in 20 Minuten an die Wäsche"); say("Lösche die Erinnerung Wäsche"); say("Ja"); check("deleted", saved().isEmpty()) { "${saved().map { it.title }}" } }
    }

    private fun round4() { round = "R4 delete and tick off"
        val setup = { fill("Milch", "Brot", "Eier") }
        listOf("Lösche Milch von der Einkaufsliste", "Entferne Milch aus der Einkaufsliste", "Streiche Milch von der Liste Einkauf", "Milch von der Einkaufsliste löschen", "Lösche Milch").forEach { u ->
            case(u, setup) { say(u); check("“$u” removes only Milch", titles(EntryKind.LIST_ITEM) == listOf("Brot", "Eier")) { "got ${titles(EntryKind.LIST_ITEM)}" } }
        }
        listOf("Hake Milch ab", "Hacke Milch ab", "Hake Milch auf der Einkaufsliste ab", "Hake Milch von der Liste Einkauf ab", "Milch abhaken", "Hake bitte Milch ab", "Ich habe die Milch gekauft, hake sie ab", "Ich habe Milch gekauft").forEach { u ->
            case(u, setup) { say(u); check("“$u” ticks Milch", open("Einkauf") == listOf("Brot", "Eier")) { "open ${open("Einkauf")}" } }
        }
        listOf("Hake alles ab", "Hake alle Einträge auf der Einkaufsliste ab", "Hake die Einkaufsliste ab", "Hake alles auf der Liste Einkauf ab", "Hake, bitte, alles auf der Liste Einkauf ab", "Alles abhaken",
            "Hake alle Einträge von heute ab").forEach { u ->
            case(u, setup) { say(u); check("“$u” ticks everything", open("Einkauf").isEmpty() && titles(EntryKind.LIST_ITEM).size == 3) { "open ${open("Einkauf")}" } }
        }
        listOf("Lösche alle Einträge in der Liste Einkauf", "Lösche alles auf der Einkaufsliste", "Lösche die Einkaufsliste", "Leere die Einkaufsliste", "Bitte lösche alle Einträge in der Liste Einkauf", "Alles von der Einkaufsliste löschen",
            "Lösche alle Einträge von heute", "Lösche alles auf die Liste Einkauf").forEach { u ->
            case("$u / yes", setup) { val a = say(u); check("“$u” asks before emptying", titles(EntryKind.LIST_ITEM).size == 3 && a?.text?.isNotBlank() == true) { "${a?.text}" }; say("Ja"); check("“$u” then empties", titles(EntryKind.LIST_ITEM).isEmpty()) { "left ${titles(EntryKind.LIST_ITEM)}" } }
            case("$u / no", setup) { say(u); say("Nein"); check("“$u” then “no” keeps all", titles(EntryKind.LIST_ITEM).size == 3) { "left ${titles(EntryKind.LIST_ITEM)}" } }
        }
        case("homework is the school's") { val r = say("Ich habe meine Hausaufgaben für heute schon erledigt, hake sie ab"); check("says it cannot tick the school's homework", r?.text?.contains("abhaken") == true && titles(EntryKind.LIST_ITEM).isEmpty()) { "${r?.text}" } }
        case("own homework entry", { fill("Hausaufgaben Mathe", list = "Schule") }) { say("Hake Hausaufgaben Mathe ab"); check("ticks own entry", open("Schule").isEmpty()) { "${open("Schule")}" } }
        case("today overview", { say("Erinnere mich in 30 Minuten an die Wäsche"); fill("Milch") }) { val r = say("Was muss ich heute tun?"); check("overview names the reminder and the open entry", (r?.text?.contains("Wäsche") == true || java.time.LocalTime.now().isAfter(java.time.LocalTime.of(23, 25))) && r?.text?.contains("offen") == true) { "${r?.text}" } }
    }

    private fun round5() { round = "R5 notes"
        listOf("Notiere Milch kaufen", "Notiz: Milch kaufen", "Füge zu meinen Notizen hinzu Milch kaufen", "Füge Milch kaufen zu meinen Notizen hinzu", "Schreib in meine Notizen Milch kaufen", "Mach eine Notiz Milch kaufen",
            "Erstelle eine Notiz Milch kaufen", "Schreibe Milch kaufen in meine Notizen", "Setze Milch kaufen auf meine Notizen", "Bitte notiere Milch kaufen").forEach { u ->
            case(u) { say(u); check("“$u” saves a note", notes.texts().toList() == listOf("Milch kaufen")) { "got ${notes.texts().toList()}" } }
        }
        listOf("Neue Notiz", "Erstelle eine Notiz", "Mach eine neue Notiz", "Eine Notiz bitte").forEach { u ->
            case("$u / guided") { val a = say(u); say("Wlan Passwort ändern"); check("“$u” asks, then saves", a?.text?.isNotBlank() == true && notes.texts().toList() == listOf("Wlan Passwort ändern")) { "${a?.text} / ${notes.texts().toList()}" } }
        }
        case("read notes") { say("Notiere Milch kaufen"); val r = say("Zeig meine Notizen"); check("shows the note", cardTitles(r) == listOf("Milch kaufen")) { "${cardTitles(r)}" } }
        case("delete note") { say("Notiere Milch kaufen"); say("Lösche die Notiz Milch"); say("Ja"); check("note deleted", notes.texts().toList().isEmpty()) { "${notes.texts().toList()}" } }
        case("note is not a list item") { say("Füge Milch zu meinen Notizen hinzu"); check("no list entry", titles(EntryKind.LIST_ITEM).isEmpty()) }
    }

    private fun round6() { round = "R6 timers"
        fun timers() = store.all(EntryKind.TIMER)
        listOf("Timer für 5 Minuten" to 300, "Stelle einen Timer auf 5 Minuten" to 300, "Stell einen Timer für fünf Minuten" to 300, "Timer 5 Minuten" to 300, "Erstelle einen Timer für 5 Minuten" to 300,
            "Kannst du einen Timer für 5 Minuten stellen" to 300, "Setze einen Timer auf 90 Sekunden" to 90, "Timer für eine halbe Stunde" to 1800, "Timer für 1 Stunde" to 3600, "Starte einen Timer für 10 Minuten" to 600).forEach { (u, secs) ->
            case(u) { say(u); val t = timers().singleOrNull(); check("“$u” runs $secs s", t != null && Math.abs((t.durationMs / 1000).toInt() - secs) <= 1) { "${timers().map { it.durationMs / 1000 }}" } }
        }
        case("guided timer") { val a = say("Erstelle einen Timer"); check("asks the length", a?.text?.contains("lange") == true) { "${a?.text}" }; val b = say("zehn Minuten"); check("asks the name", b?.text?.contains("heißen") == true) { "${b?.text}" }; say("Nudeln"); check("named", timers().singleOrNull()?.title == "Nudeln") { "${timers().map { it.title }}" } }
        case("guided timer, no name") { say("Timer"); say("zehn Minuten"); say("Egal"); check("runs without a name", timers().size == 1) { "${timers().size}" } }
        case("timer until") { say("Timer bis 23:59 Uhr"); check("timer until a time", timers().size == 1) { "${timers().size}" } }
        case("cancel timer") { say("Timer für 5 Minuten"); say("Beende den Timer"); check("timer ended", timers().isEmpty()) { "${timers().size}" } }
    }

    private fun round7() { round = "R7 cancelling everything"
        val cancels = listOf("Abbrechen", "Abbruch", "Stopp", "Stop", "Halt", "Vergiss es", "Lass gut sein", "Schon gut", "Doch nicht", "Egal", "Nein", "Nein danke", "Cancel", "Never mind", "Das reicht", "Nein, abbrechen", "Ok abbrechen")
        val flows: List<Pair<String, () -> Unit>> = listOf(
            "list name question" to { say("Setze Hund auf die Liste") },
            "list entry question" to { say("Erstelle einen neuen Eintrag"); say("Einkauf") },
            "reminder question" to { say("Erstelle eine Erinnerung") },
            "reminder name question" to { say("Erstelle eine Erinnerung"); say("um 16:30 Uhr") },
            "timer length question" to { say("Erstelle einen Timer") },
            "note question" to { say("Neue Notiz") },
            "delete confirmation" to { fill("Milch"); say("Lösche die Einkaufsliste") })
        // asked which list, "Egal" means any of them: an answer, and no cancel
        val anyList = "list name question" to "Egal"
        case("${anyList.first} / ${anyList.second}") {
            say("Setze Hund auf die Liste"); say(anyList.second)
            check("“Egal” takes a list", !waiting() && store.all(EntryKind.LIST_ITEM).map { it.title } == listOf("Hund")) { "${store.all(EntryKind.LIST_ITEM).map { it.title }}" }
        }
        flows.forEach { (flow, start) -> cancels.filterNot { flow to it == anyList }.forEach { word ->
            case("$flow / $word") {
                start(); val before = store.all(EntryKind.LIST_ITEM).size + notes.texts().size + store.all(EntryKind.REMINDER).size + store.all(EntryKind.TIMER).size
                say(word)
                val after = store.all(EntryKind.LIST_ITEM).size + notes.texts().size + store.all(EntryKind.REMINDER).size + store.all(EntryKind.TIMER).size
                val stray = store.all(EntryKind.LIST_ITEM).any { it.title.equals(word, true) } || notes.texts().any { it.equals(word, true) } || store.all(EntryKind.REMINDER).any { it.title.equals(word, true) }
                check("“$word” closes the question of “$flow”", !waiting()) { "still open" }
                // to "which list?", "egal" means: you pick
                if (flow == "list name question" && word == "Egal") check("“$word” leaves the list to Iris", open("Einkauf") == listOf("Hund")) { "${store.collections()} ${titles(EntryKind.LIST_ITEM)}" }
                else check("“$word” saves nothing in “$flow”", after <= before && !stray) { "before $before after $after stray=$stray" }
            }
        } }
    }

    private fun round8() { round = "R8 conversations"
        case("context carries") {
            listOf("Füge Milch zur Einkaufsliste hinzu", "und noch Brot", "dazu Eier").forEach { say(it) }; val r = say("Was steht auf der Liste?")
            check("three entries read", cardTitles(r) == listOf("Brot", "Eier", "Milch")) { "${cardTitles(r)}" }
            say("Hake Brot ab"); say("Lösche Eier"); check("tick and delete", open("Einkauf") == listOf("Milch") && titles(EntryKind.LIST_ITEM) == listOf("Brot", "Milch")) { "${titles(EntryKind.LIST_ITEM)} / ${open("Einkauf")}" }
            say("Lösche alles auf der Liste Einkauf"); say("Ja"); check("then emptied", titles(EntryKind.LIST_ITEM).isEmpty())
        }
        case("one list is the default") { fill("Milch"); say("Setze Katze auf die Liste"); check("goes to the only list", open("Einkauf") == listOf("Katze", "Milch")) { "${open("Einkauf")} ${store.collections()}" } }
        case("no list: asks, then fills") {
            val a = say("Setze Hund auf die Liste"); check("asks which list", a?.text?.contains("Liste") == true) { "${a?.text}" }
            say("Einkaufsliste"); check("Hund on Einkauf", open("Einkauf") == listOf("Hund")) { "${store.collections()} ${titles(EntryKind.LIST_ITEM)}" }
        }
        case("guided list: many answers") {
            say("Erstelle einen neuen Eintrag"); say("Spiele"); say("Zelda"); say("Und noch Mario auf die Liste"); say("ja"); say("Tetris und Pong"); say("Das war's")
            check("all games, no filler", open("Spiele") == listOf("Mario", "Pong", "Tetris", "Zelda")) { "${open("Spiele")}" }
            check("ended", !waiting())
        }
        case("mixed features in a row") {
            say("Timer für 5 Minuten"); say("Notiere Milch kaufen"); say("Erinnere mich in 10 Minuten an die Wäsche"); say("Füge Brot zur Einkaufsliste hinzu")
            check("all four made", store.all(EntryKind.TIMER).size == 1 && notes.texts().toList() == listOf("Milch kaufen") && titles(EntryKind.REMINDER) == listOf("Wäsche") && open("Einkauf") == listOf("Brot")) { "t=${store.all(EntryKind.TIMER).size} n=${notes.texts().toList()} r=${titles(EntryKind.REMINDER)} l=${open("Einkauf")}" }
        }
        case("undo an add") { say("Füge Milch zur Einkaufsliste hinzu"); say("Rückgängig"); check("undone", titles(EntryKind.LIST_ITEM).isEmpty()) { "${titles(EntryKind.LIST_ITEM)}" } }
    }

    private fun round9() { round = "R9 adding, other words"
        listOf("Schreib bitte Milch auf die Einkaufsliste", "Milch auf die Einkaufsliste", "Setze auf die Einkaufsliste Milch", "Füge der Einkaufsliste Milch hinzu", "Fuege Milch zur Einkaufsliste hinzu",
            "Tu mal Milch auf die Einkaufsliste", "Füg Milch zu Einkaufsliste hinzu", "Zur Einkaufsliste hinzufügen Milch", "Milch Einkaufsliste hinzufügen", "Setzt Milch auf die Einkaufsliste",
            "Setze Milch auf die Einkaufs Liste", "Setze Milch auf meine Einkaufsliste bitte", "Hey Iris, setze Milch auf die Einkaufsliste", "Okay setze Milch auf die Einkaufsliste", "Also füge Milch zur Einkaufsliste hinzu").forEach { u ->
            case(u) { say(u); check("“$u” puts Milch on Einkauf", open("Einkauf") == listOf("Milch")) { "got ${titles(EntryKind.LIST_ITEM)} ${store.collections()}" } }
        }
        case("three items again") { say("Setze Käse, Wurst und Schinken auf die Einkaufsliste"); check("three", open("Einkauf") == listOf("Käse", "Schinken", "Wurst")) { "${open("Einkauf")}" } }
        case("other list, other words") { say("Setze Zelda auf die Spieleliste"); say("Füge Hose zur Kleidungsliste hinzu"); check("two lists", open("Spiele") == listOf("Zelda") && open("Kleidung") == listOf("Hose")) { "${store.collections()}" } }
    }

    private fun round10() { round = "R10 reading, other words"
        val setup = { fill("Milch", "Brot"); say("Notiere Wlan Passwort ändern"); say("Erinnere mich in 30 Minuten an die Wäsche") }
        case("what to buy", setup) { val r = say("Was muss ich einkaufen?"); check("shows the shopping list", cardTitles(r) == listOf("Brot", "Milch")) { "${cardTitles(r)} ${r?.text}" } }
        case("what to buy 2", setup) { val r = say("Was muss ich noch einkaufen"); check("shows the shopping list", cardTitles(r) == listOf("Brot", "Milch")) { "${cardTitles(r)}" } }
        listOf("Lies mir meine Notizen vor", "Was steht in meinen Notizen", "Welche Notizen habe ich", "Was habe ich mir notiert").forEach { u -> case(u, setup) { val r = say(u); check("“$u” reads the note", cardTitles(r) == listOf("Wlan Passwort ändern")) { "${cardTitles(r)} ${r?.text}" } } }
        listOf("Welche Erinnerungen habe ich", "Was für Erinnerungen habe ich", "Lies meine Erinnerungen vor", "Zeig mir meine Erinnerungen").forEach { u -> case(u, setup) { val r = say(u); check("“$u” reads the reminder", cardTitles(r) == listOf("Wäsche")) { "${cardTitles(r)} ${r?.text}" } } }
        case("which lists", { fill("Milch"); fill("Zelda", list = "Spiele") }) { val r = say("Welche Listen habe ich"); check("both lists", cardTitles(r).containsAll(listOf("Milch", "Zelda"))) { "${cardTitles(r)}" } }
        case("and what else is on it", { fill("Milch", "Brot"); fill("Zelda", list = "Spiele") }) { say("Was steht auf der Spieleliste"); val r = say("Und was steht noch drauf?"); check("same list again", cardTitles(r) == listOf("Zelda")) { "${cardTitles(r)}" } }
    }

    private fun round11() { round = "R11 reminders, other words"
        fun one(): LocalEntry? = store.all(EntryKind.REMINDER).singleOrNull()
        fun hm(e: LocalEntry?) = e?.let { dueMinutes(it) }
        case("tonight at eight") { say("Erinnere mich morgen Abend um acht an die Wäsche"); check("20:00 Wäsche", one()?.title == "Wäsche" && hm(one()) == (20 to 0)) { "${store.all(EntryKind.REMINDER).map { it.title }} ${hm(one())}" } }
        case("half nine") { say("Erinnere mich morgen um halb neun an den Arzt"); check("8:30 Arzt", one()?.title == "Arzt" && hm(one()) == (8 to 30)) { "${store.all(EntryKind.REMINDER).map { it.title }} ${hm(one())}" } }
        case("day after tomorrow") { say("Erinnere mich übermorgen um 14 Uhr an das Treffen"); check("14:00 Treffen", one()?.title == "Treffen" && hm(one()) == (14 to 0)) { "${store.all(EntryKind.REMINDER).map { it.title }} ${hm(one())}" } }
        case("friday") { say("Erinnere mich am Freitag um 10 Uhr an den Zahnarzt"); check("10:00 Zahnarzt", one()?.title == "Zahnarzt" && hm(one()) == (10 to 0)) { "${store.all(EntryKind.REMINDER).map { it.title }} ${hm(one())}" } }
        case("every day") { say("Erinnere mich jeden Tag um 8 Uhr an die Tabletten"); check("daily Tabletten", one()?.title == "Tabletten" && one()!!.repeat.isNotEmpty()) { "${store.all(EntryKind.REMINDER).map { it.title to it.repeat }}" } }
        case("in an hour") { say("Erinner mich bitte in einer Stunde an den Kuchen"); check("Kuchen in 1h", one()?.title == "Kuchen" && (one()!!.dueAt!! - System.currentTimeMillis()) in 59 * 60_000..61 * 60_000) { "${store.all(EntryKind.REMINDER).map { it.title }}" } }
        case("in two hours, long") { say("Erinnere mich in zwei Stunden daran, die Wäsche aufzuhängen"); check("title has Wäsche", one()?.title?.contains("Wäsche") == true && (one()!!.dueAt!! - System.currentTimeMillis()) in 119 * 60_000..121 * 60_000) { "${store.all(EntryKind.REMINDER).map { it.title }}" } }
        case("to be reminded") { say("Ich möchte um 18 Uhr an den Einkauf erinnert werden"); check("18:00 Einkauf", one()?.title == "Einkauf" && hm(one()) == (18 to 0)) { "${store.all(EntryKind.REMINDER).map { it.title }} ${hm(one())}" } }
        case("colon") { say("Setze eine Erinnerung für 17 Uhr: Mama anrufen"); check("17:00 Mama anrufen", one()?.title == "Mama anrufen" && hm(one()) == (17 to 0)) { "${store.all(EntryKind.REMINDER).map { it.title }} ${hm(one())}" } }
        case("label first") { say("Erinnerung: Zahnarzt morgen um 9"); check("9:00 Zahnarzt", one()?.title == "Zahnarzt" && hm(one()) == (9 to 0)) { "${store.all(EntryKind.REMINDER).map { it.title }} ${hm(one())}" } }
        case("tomorrow early") { say("Mach mir eine Erinnerung für morgen früh Müll rausbringen"); check("Müll rausbringen planned or asked", one()?.title == "Müll rausbringen" || waiting()) { "${store.all(EntryKind.REMINDER).map { it.title }}" } }
        case("an 16:30") { say("Erinnere mich an 16:30 Uhr Hund"); check("Hund 16:30", one()?.title == "Hund" && hm(one()) == (16 to 30)) { "${store.all(EntryKind.REMINDER).map { it.title }} ${hm(one())}" } }
        case("spoken numbers") { say("Erinnere mich um sechzehn Uhr dreißig an den Hund"); check("Hund 16:30", one()?.title == "Hund" && hm(one()) == (16 to 30)) { "${store.all(EntryKind.REMINDER).map { it.title }} ${hm(one())}" } }
        case("time only, then name") { say("Erinnere mich in 5 Minuten"); say("an die Pizza"); check("Pizza in 5", one()?.title == "Pizza") { "${store.all(EntryKind.REMINDER).map { it.title }}" } }
        case("many reminders in a row") { say("Erinnere mich in 5 Minuten an A"); say("Erinnere mich in 6 Minuten an B"); say("Erinnere mich in 7 Minuten an C"); check("three", titles(EntryKind.REMINDER) == listOf("A", "B", "C")) { "${titles(EntryKind.REMINDER)}" } }
    }

    private fun round12() { round = "R12 notes, timers, ticking off, cancelling, other words"
        listOf("Notiere dir Milch kaufen", "Schreib auf: Milch kaufen", "Speichere die Notiz Milch kaufen", "Notiere: Milch kaufen").forEach { u -> case(u) { say(u); check("“$u” saves a note", notes.texts().toList() == listOf("Milch kaufen")) { "${notes.texts().toList()}" } } }
        case("add a note, guided") { say("Füge eine Notiz hinzu"); say("Milch kaufen"); check("saved", notes.texts().toList() == listOf("Milch kaufen")) { "${notes.texts().toList()}" } }
        listOf("Stell mir einen Timer auf zehn Minuten" to 600, "Timer auf 10 Min" to 600, "Timer zehn Minuten" to 600, "Ein Timer für 3 Minuten" to 180, "Starte Timer 2 Minuten" to 120, "Stelle den Timer auf 20 Minuten" to 1200,
            "Kannst du mir einen Timer von 10 Minuten stellen" to 600, "Timer anderthalb Stunden" to 5400, "Timer für 45 Minuten" to 2700, "Timer 30 Sekunden" to 30).forEach { (u, secs) ->
            case(u) { val r = say(u); val t = store.all(EntryKind.TIMER).singleOrNull(); check("“$u” runs $secs s", t != null && Math.abs((t.durationMs / 1000).toInt() - secs) <= 1) { "${store.all(EntryKind.TIMER).map { it.durationMs / 1000 }} reply=${r?.text}" } }
        }
        case("timer with a name") { say("Timer für Nudeln 10 Minuten"); val t = store.all(EntryKind.TIMER).singleOrNull(); check("Nudeln 600", t?.title == "Nudeln" && t.durationMs == 600_000L) { "${store.all(EntryKind.TIMER).map { it.title to it.durationMs }}" } }
        val items = { fill("Milch", "Brot") }
        listOf("Hake die Milch ab", "Milch ist erledigt", "Milch habe ich gekauft", "Die Milch ist gekauft", "Hake Milch ab bitte").forEach { u -> case(u, items) { say(u); check("“$u” ticks Milch", open("Einkauf") == listOf("Brot")) { "open ${open("Einkauf")}" } } }
        listOf("Streich Milch", "Nimm Milch von der Einkaufsliste", "Lösche die Milch von der Einkaufsliste", "Entferne die Milch", "Lösche Milch bitte").forEach { u -> case(u, items) { say(u); check("“$u” removes Milch", titles(EntryKind.LIST_ITEM) == listOf("Brot")) { "got ${titles(EntryKind.LIST_ITEM)}" } } }
        case("everything from the list", items) { say("Alles von der Einkaufsliste abhaken"); check("all ticked", open("Einkauf").isEmpty()) { "${open("Einkauf")}" } }
        listOf("Brich ab", "Lass das", "Nee doch nicht", "Stopp vergiss es", "Okay stopp", "Abbrechen bitte", "Lass mal", "Vergiss das").forEach { u ->
            case("$u in a reminder") { say("Erstelle eine Erinnerung"); say(u); check("“$u” ends it", !waiting() && store.all(EntryKind.REMINDER).isEmpty()) { "open=${waiting()}" } }
            case("$u in a list") { say("Setze Hund auf die Liste"); say(u); check("“$u” ends the list question", !waiting() && store.all(EntryKind.LIST_ITEM).isEmpty()) { "open=${waiting()} ${titles(EntryKind.LIST_ITEM)}" } }
        }
    }

    private fun round13() { round = "R13 sentences that are NOT ours must fall through"
        val foreign = listOf("Wie wird das Wetter morgen", "Wie geht es dir", "Zeige mir meinen Stundenplan für morgen", "Welche Stunde habe ich morgen", "Wo muss ich als nächstes hin", "Was sind meine Stunden für morgen",
            "Öffne Kalender", "Öffne Komikku", "Hausaufgaben", "Wann regnet es das nächste Mal", "Stelle einen Wecker auf 7 Uhr", "Wecker für morgen 18.30 Uhr", "Rufe Anna an", "Navigiere nach Berlin", "Erkennst du diesen Song",
            "Zeige mir meine nächste Stunde", "Habe ich gleich noch eine Stunde", "Wie spät ist es", "Spiel Musik", "Taschenlampe an", "Was steht heute an", "Was habe ich heute für Termine", "Zeig mir meine Termine",
            "Was kostet ein Döner", "Wer war der zweite Präsident von Uganda", "Suche nach Döner in Berlin", "Warum ist der Himmel blau", "Hallo wie geht es dir", "Halt deine Fresse", "Stopp die Musik", "Stop the music",
            "Schreibe eine Nachricht an Mama", "Füge Mama zu meinen Kontakten hinzu", "Setze den Wecker auf 7 Uhr", "Ich habe Hunger", "Lösche den Cache", "Entferne die App", "Mach das Licht an", "Mach lauter", "Wie viel ist 5 mal 7",
            "Was ist die Hauptstadt von Frankreich", "Erzähl mir einen Witz", "Zeig mir den Anime Plan", "Wann kommt die nächste Folge", "Danke", "Hallo", "Guten Morgen", "Ja", "Nein", "Okay", "Was kannst du", "Wer bist du",
            "Wie viel Uhr ist es in Tokio", "Lies mir meine Nachrichten vor", "Antworte auf Whatsapp mit okay", "Verschiebe den Termin", "Erstelle einen Kalendereintrag für morgen", "Was ist auf meinem Kalender", "Welches Lied läuft")
        foreign.forEach { u -> case("foreign: $u") { val r = say(u); val any = EntryKind.entries.any { store.all(it).isNotEmpty() }
            // A few of these are ours by design (Wecker/Termine are the device's or the calendar's); what must not happen is that a list, note, reminder or timer is made or changed.
            check("“$u” makes nothing of ours", !any) { "made ${EntryKind.entries.map { k -> store.all(k).map { it.title } }} reply=${r?.text}" }
            // the clock app takes no date: whether Iris offers a reminder instead of this alarm depends on the time of day
            val offered = u == "Wecker für morgen 18.30 Uhr" && r != null && "Soll ich dich stattdessen" in r.text
            check("“$u” leaves no question open", !waiting() || r == null || offered) { "open: ${r?.text}" } } }
    }

    private fun round14() { round = "R14 random conversations"
        val rnd = java.util.Random(20261112)
        val things = listOf("Milch", "Brot", "Eier", "Käse", "Äpfel", "Zelda", "Hund rausbringen", "Zahnarzt anrufen", "Wäsche", "16 Brötchen")
        val lists = listOf("Einkaufsliste", "Spieleliste", "Liste Einkauf", "Liste Spiele", "Kleidungsliste")
        val ends = listOf("Das war's", "Nein", "Stop", "Abbrechen", "Das reicht", "Bin zufrieden", "Egal", "Danke")
        val junk = Regex("(?iu)^(?:und|noch|ja|nein|setze?|füge?|bitte|dazu|das war|stop|stopp|abbrechen|danke|egal|ok|okay|hake|lösche)\\b|\\b(?:hinzu|liste|einkaufsliste)\\b|^$")
        var made = 0
        repeat(40) { run ->
            val log = mutableListOf<String>()
            case("random #$run") {
                repeat(14) {
                    val thing = things[rnd.nextInt(things.size)]; val list = lists[rnd.nextInt(lists.size)]
                    val u = when (rnd.nextInt(14)) {
                        0 -> "Füge $thing zur $list hinzu".replace("zur Liste", "zur Liste").replace("zur Liste ", "zur Liste ")
                        1 -> "Setze $thing auf die $list"
                        2 -> "Was steht auf der $list"
                        3 -> "Hake $thing ab"
                        4 -> "Lösche $thing"
                        5 -> "Lösche alles auf der $list"
                        6 -> "Ja"
                        7 -> ends[rnd.nextInt(ends.size)]
                        8 -> "Erinnere mich in ${5 + rnd.nextInt(50)} Minuten an $thing"
                        9 -> "Notiere $thing"
                        10 -> "Timer für ${1 + rnd.nextInt(30)} Minuten"
                        11 -> "Und noch $thing"
                        12 -> "Erstelle einen neuen Eintrag"
                        else -> thing
                    }
                    log += u; say(u)
                }
                val bad = (store.all(EntryKind.LIST_ITEM) + store.all(EntryKind.REMINDER)).map { it.title }.plus(notes.texts()).filter(junk::containsMatchIn)
                made += EntryKind.entries.sumOf { store.all(it).size } + notes.texts().size
                check("random #$run keeps junk out of the entries", bad.isEmpty()) { "junk=$bad after ${log.takeLast(6)}" }
            }
        }
        check("the random conversations really made entries", made >= 150) { "only $made entries over 40 runs" }
    }
}
