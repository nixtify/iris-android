package app.iris.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.assistant.Assistant
import app.iris.assistant.ChatCard
import app.iris.local.EntryKind
import app.iris.local.LocalStore
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Everything that happens after the user's sentence reaches the assistant: local rules, the real Brain, dialogue state, executors. No UI. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class EndToEndTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val store = LocalStore(context)
    private var assistant = Assistant(context).also { app.iris.core.CoreChoice.set(context, System.getProperty("iris.core") == "true") }
    private fun fresh() { app.iris.core.CoreBridge.reset(); java.util.Locale.setDefault(java.util.Locale.GERMAN); EntryKind.entries.forEach { k -> store.all(k).forEach { store.delete(it.id) } }; assistant = Assistant(context) }
    /** The assistant runs on its own thread, as in the app; this thread keeps the main looper turning so work that needs the main thread can finish. */
    private fun say(text: String): app.iris.assistant.Reply {
        val out = java.util.concurrent.atomic.AtomicReference<app.iris.assistant.Reply>()
        val t = Thread { out.set(try { runBlocking { assistant.respond(text) } } catch (e: Throwable) { app.iris.assistant.Reply("<<CRASH ${e.javaClass.simpleName}: ${e.message?.take(80)}>>") }) }
        t.start()
        val end = System.currentTimeMillis() + 30_000
        while (t.isAlive && System.currentTimeMillis() < end) { org.robolectric.shadows.ShadowLooper.idleMainLooper(50, java.util.concurrent.TimeUnit.MILLISECONDS); t.join(10) }
        return out.get() ?: app.iris.assistant.Reply("<<TIMEOUT>>")
    }
    private val failures = mutableListOf<String>()
    private var checks = 0
    private fun entries() = EntryKind.entries.flatMap { k -> store.all(k).map { "${k.name.take(1)}:${it.collection.ifBlank { "-" }}:${it.title}" } }

    /** Says the sentence and answers whatever Iris asks next the way a user would, until she stops asking (at most six questions). */
    private fun converse(sentence: String, answers: Map<String, String> = emptyMap()): List<String> {
        val log = mutableListOf<String>()
        var r = say(sentence); log += "${r.text.take(60)} [${assistant.lastLogNote().substringAfter("top3: ").substringBefore(" |").take(40)}]"
        repeat(6) {
            val t = r.text
            val a = answers.entries.firstOrNull { t.contains(it.key, true) }?.value ?: when {
                t.contains("Auf welche Liste", true) -> "Einkaufsliste"
                t.contains("Was soll auf die Liste", true) || t.contains("Was noch", true) -> "Milch"
                t.contains("Was soll ich notieren", true) -> "Milch kaufen"
                t.contains("Um wie viel Uhr", true) || t.contains("Wann soll", true) -> "morgen um 9 Uhr"
                t.contains("Wie soll die Erinnerung", true) -> "Hund rausbringen"
                t.contains("Woran soll", true) -> "Hund rausbringen"
                t.contains("Wie lange soll der Timer", true) -> "zehn Minuten"
                t.contains("Wie soll der Timer", true) -> "Nudeln"
                else -> return log
            }
            r = say(a); log += "$a -> ${r.text.take(60)}"
        }
        return log
    }
    private fun check(what: String, ok: Boolean, detail: () -> String = { "" }) { checks++; if (!ok) failures += "$what ${detail()}" }
    private fun has(vararg parts: String) = entries().any { e -> parts.all { e.contains(it, true) } }
    private fun case(sentence: String, answers: Map<String, String> = emptyMap(), setup: () -> Unit = {}, expect: (List<String>) -> Boolean) {
        fresh(); setup(); val log = converse(sentence, answers)
        check("“$sentence”", expect(log)) { "-> ${entries()} | ${log.joinToString(" / ")}" }
    }
    private fun fill(vararg items: String, list: String = "Einkauf") { store.putAll(items.map { app.iris.local.LocalEntry(kind = EntryKind.LIST_ITEM, title = it, collection = list) }) }

    @Test fun theWholeSetup() {
        // with -Piris.core=true every sentence of this class goes through the Rust core first: prove it is really on
        fresh(); say("Timer für 5 Minuten")
        check("the core answers when it is switched on", System.getProperty("iris.core") != "true" || assistant.lastLogNote().contains("rust core")) { "prop=${System.getProperty("iris.core")} enabled=${app.iris.core.CoreChoice.enabled(context)} " + assistant.lastLogNote() }
        // adding to a list: with the list named, without it, in loose words
        listOf("Füge Milch zur Einkaufsliste hinzu", "Setze Milch auf die Einkaufsliste", "Schreib mir bitte Milch auf die Einkaufsliste", "Packe Milch auf die Liste Einkauf", "Ich bräuchte noch Milch auf meinem Einkaufszettel",
            "Auf meiner Einkaufsliste fehlt noch Milch", "Vergiss nicht Milch auf die Liste zu setzen", "Ich muss Milch kaufen", "Kannst du Milch zur Einkaufsliste hinzufügen", "Milch auf die Einkaufsliste", "Pack Milch auf meinen Einkaufszettel",
            "Setz Milch auf die Liste", "Erstelle einen neuen Eintrag", "Füge zur Einkaufsliste Milch hinzu", "Notiere Milch auf der Einkaufsliste", "Tu Milch auf die Einkaufsliste", "Ähm, setze Milch auf die Einkaufsliste", "Füge Milch zur Liste hinzu").forEach { u ->
            case(u) { has("L:Einkauf:", "Milch") } }
        case("Füge Zelda zur Spieleliste hinzu") { has("L:Spiele:", "Zelda") }
        case("Setze Zelda auf die Liste Spiele") { has("L:Spiele:", "Zelda") }
        case("Setze Brot und Eier auf die Einkaufsliste") { has("L:Einkauf:Brot") && has("L:Einkauf:Eier") }
        // reading
        val shelf = { fill("Milch", "Brot"); fill("Zelda", list = "Spiele") }
        listOf("Was steht auf meiner Einkaufsliste" to "Brot", "Zeig mir meine Einkaufsliste" to "Brot", "Was muss ich einkaufen" to "Milch", "Sag mir was auf meiner Einkaufsliste steht" to "Milch", "Einkaufsliste" to "Milch",
            "Meine Einkaufsliste bitte" to "Milch", "Was steht auf der Liste Einkauf" to "Brot", "Gib mir mal meine Liste" to "Milch", "Was steht auf der Spieleliste" to "Zelda", "Habe ich noch was auf meiner Liste" to "Milch").forEach { (u, word) ->
            fresh(); shelf(); val r = say(u); val shown = r.text + " " + ((r.card as? ChatCard.LocalItems)?.items?.joinToString { it.title }.orEmpty())
            check("read: “$u”", shown.contains(word, true)) { "-> ${r.text} | ${assistant.lastLogNote().substringAfter("top3: ").substringBefore(" |")}" } }
        // reminders
        listOf("Erinnere mich morgen um 8 Uhr an den Zahnarzt" to "Zahnarzt", "Erinnere mich um 16:30 Uhr, dass ich den Hund rausbringen muss" to "Hund rausbringen", "Kannst du mich um 17 Uhr an Oma erinnern" to "Oma",
            "Erstelle eine Erinnerung für 16:30 Uhr Hund rausbringen" to "Hund rausbringen", "Stelle mir eine Erinnerung für 18 Uhr Wäsche ein" to "Wäsche", "Vergiss nicht den Hund um halb fünf rauszubringen" to "Hund",
            "Ich muss um 17 Uhr zum Zahnarzt, sag mir Bescheid" to "Zahnarzt", "Sag mir um 16:30 Bescheid dass ich den Hund rausbringen muss" to "Hund rausbringen", "Erinner mich in 20 Minuten an die Wäsche" to "Wäsche",
            "Erstelle eine Aufgabe um 16:30 Uhr Hund rausbringen" to "Hund rausbringen", "Erinnere mich" to "Hund rausbringen", "Erinnerung" to "Hund rausbringen", "Erstelle eine Aufgabe" to "Hund rausbringen", "Erinner mich dran Hund" to "Hund",
            "Ja, stelle mir eine Erinnerung oder erinnere mich an morgen 19.30 Uhr Döner essen gehen" to "Döner essen gehen").forEach { (u, title) -> case(u) { entries().any { it.startsWith("R:") && it.endsWith(":" + title) } || has("R:", title) } }
        // notes
        listOf("Notiere Milch kaufen", "Füge zu meinen Notizen hinzu Milch kaufen", "Leg eine Notiz an Milch kaufen", "Schreib das auf Milch kaufen", "Notiz", "Neue Notiz", "Ich will etwas notieren", "Ich möchte eine Notiz machen",
            "Mach eine Notiz Milch kaufen", "Notiere dir Milch kaufen", "Schreib in meine Notizen Milch kaufen", "Erstelle eine Notiz").forEach { u -> case(u) { has("N:", "Milch kaufen") } }
        listOf("Ich möchte meine Notizen sehen", "Zeig mir was ich notiert habe", "Lies mir meine Notizen vor", "Zeig meine Notizen").forEach { u ->
            fresh(); store.put(app.iris.local.LocalEntry(kind = EntryKind.NOTE, title = "Wlan Passwort")); val r = say(u)
            check("read notes: “$u”", (r.text + " " + ((r.card as? ChatCard.LocalItems)?.items?.joinToString { it.title }.orEmpty())).contains("Wlan", true)) { "-> ${r.text} | ${assistant.lastLogNote().substringAfter("top3: ").substringBefore(" |")}" } }
        // sentences the grammar does not list: the Brain decides, the own features carry it out
        listOf("Pack mal bitte Äpfel auf meinen Einkaufszettel rauf", "Schreib Äpfel auf die Einkaufsliste drauf", "Auf die Einkaufsliste noch Äpfel bitte", "Ey Iris, setz mir mal Äpfel auf den Einkaufszettel", "Ich brauch noch Äpfel, schreib die auf meine Einkaufsliste")
            .forEach { u -> case(u) { has("L:Einkauf:", "Äpfel") } }
        listOf("Hey, notier dir mal Milch kaufen", "Merk dir als Notiz Milch kaufen").forEach { u -> case(u) { has("N:", "Milch kaufen") } }
        println("EndToEnd brain-only: $checks checks, ${failures.size} failures")
        // timers
        listOf("Timer für 5 Minuten", "Stell nen Timer auf zehn Minuten", "Mach mir einen Zeitgeber für fünf Minuten", "Stelle einen Timer auf 10 Minuten", "Timer", "Erstelle einen Timer", "Timer für Nudeln 10 Minuten", "Ein Timer für 3 Minuten", "Timer auf 10 Min").forEach { u ->
            case(u) { has("T:") } }
        // deleting and ticking off, in the setups a user has
        fun withList(u: String, ok: (List<String>) -> Boolean) { fresh(); fill("Milch", "Brot"); val log = converse(u, mapOf("Wirklich" to "Ja", "löschen?" to "Ja")); check("“$u”", ok(entries()) ) { "-> ${entries()} | ${log.joinToString(" / ")}" } }
        listOf("Lösche Milch von der Einkaufsliste", "Streich Milch von meinem Einkaufszettel", "Entferne Milch aus der Einkaufsliste", "Nimm Milch von der Einkaufsliste", "Lösche Milch").forEach { u -> withList(u) { e -> e.none { it.contains("Milch") } && e.any { it.contains("Brot") } } }
        listOf("Hake Milch ab", "Hacke Milch ab", "Milch abhaken", "Milch ist erledigt", "Ich habe die Milch gekauft, hake sie ab").forEach { u ->
            fresh(); fill("Milch", "Brot"); converse(u); val m = store.all(EntryKind.LIST_ITEM).first { it.title == "Milch" }; val b = store.all(EntryKind.LIST_ITEM).first { it.title == "Brot" }
            check("tick: “$u”", !m.pending && b.pending) { "milk pending=${m.pending} bread pending=${b.pending}" } }
        listOf("Lösche alles auf der Einkaufsliste", "Lösche alle Einträge in der Liste Einkauf", "Leere die Einkaufsliste", "Bitte lösche alle Einträge in der Liste Einkauf").forEach { u -> withList(u) { e -> e.isEmpty() } }
        listOf("Hake alles auf der Liste Einkauf ab", "Hake, bitte, lösche alles auf der Liste Einkauf ab", "Hake alle Einträge ab").forEach { u ->
            fresh(); fill("Milch", "Brot"); converse(u); check("tick all: “$u”", store.all(EntryKind.LIST_ITEM).none { it.pending } && store.all(EntryKind.LIST_ITEM).size == 2) { "${entries()}" } }
        // cancelling in the middle of every flow
        listOf("Erstelle einen neuen Eintrag", "Erstelle eine Erinnerung", "Erstelle einen Timer", "Neue Notiz", "Setze Hund auf die Liste").forEach { start ->
            listOf("Abbrechen", "Stopp", "Vergiss es", "Lass gut sein", "Nein danke", "Doch nicht", "Brich ab").forEach { stop ->
                fresh(); say(start); val r = say(stop)
                check("“$start” then “$stop”", entries().isEmpty()) { "-> ${entries()} | ${r.text}" } } }
        // what is not ours must stay with the other skills
        listOf("Wie wird das Wetter morgen", "Wie spät ist es", "Stelle einen Wecker auf 7 Uhr", "Zeig mir meinen Stundenplan für morgen", "Was habe ich heute für Termine", "Spiel Musik", "Rufe Anna an", "Wer war der zweite Präsident von Uganda",
            "Wo muss ich als nächstes hin", "Taschenlampe an", "Wie geht es dir", "Zeige mir die Hausaufgaben", "Was ist 5 mal 7").forEach { u -> fresh(); val r = say(u); check("foreign: “$u”", entries().isEmpty()) { "-> ${entries()} | ${r.text} | ${assistant.lastLogNote().substringAfter("top3: ").substringBefore(" |")}" } }
        println("EndToEnd: $checks checks, ${failures.size} failures")
        failures.forEach { println("E2E-FAIL $it") }
        org.junit.Assert.assertTrue("${failures.size} of $checks end-to-end checks failed:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    @Test fun conversationsWithTheRealBrain() {
        fun script(name: String, vararg lines: String, ok: () -> Boolean) { fresh(); val log = lines.map { u -> val r = say(u); "$u -> ${r.text.take(50)}" }; check("script $name", ok()) { "${entries()} | ${log.joinToString(" / ")}" } }
        script("list", "Füge Milch zur Einkaufsliste hinzu", "und noch Brot", "dazu Eier", "Was steht auf der Liste", "Hake Brot ab", "Lösche Eier", "Was steht auf meiner Einkaufsliste", "Nein") {
            val l = store.all(EntryKind.LIST_ITEM).associate { it.title to it.pending }; l == mapOf("Milch" to true, "Brot" to false) }
        script("task", "Erstelle eine Aufgabe", "um 16:30 Uhr", "Hund rausbringen") { has("R:", "Hund rausbringen") }
        script("note", "Neue Notiz", "Milch kaufen", "Zeig meine Notizen") { has("N:", "Milch kaufen") && store.all(EntryKind.NOTE).size == 1 }
        script("timer", "Timer für 5 Minuten", "Wie lange läuft der Timer noch", "Beende den Timer") { store.all(EntryKind.TIMER).isEmpty() }
        script("games", "Erstelle einen neuen Eintrag", "Spiele", "Zelda", "Und noch Mario auf die Liste", "ja", "Tetris und Pong", "Das war's", "Setze Katze auf die Liste") {
            store.all(EntryKind.LIST_ITEM).map { it.title }.sorted() == listOf("Katze", "Mario", "Pong", "Tetris", "Zelda") && store.collections().size == 1 }
        script("homework", "Ich habe meine Hausaufgaben für heute schon erledigt, hake sie ab") { entries().isEmpty() }
        script("today", "Erinnere mich in 30 Minuten an die Wäsche", "Füge Milch zur Einkaufsliste hinzu", "Was muss ich heute tun") { has("R:", "Wäsche") }
        script("today empties", "Füge Milch zur Einkaufsliste hinzu", "Füge Brot zur Einkaufsliste hinzu", "Lösche alle Einträge von heute", "Ja") { entries().isEmpty() }
        script("today ticks", "Füge Milch zur Einkaufsliste hinzu", "Füge Brot zur Einkaufsliste hinzu", "Hake alle Einträge von heute ab") { store.all(EntryKind.LIST_ITEM).size == 2 && store.all(EntryKind.LIST_ITEM).none { it.pending } }
        script("mixed day", "Timer für 10 Minuten", "Notiere Zahnarzt anrufen", "Erinnere mich morgen um 8 Uhr an die Blumen", "Setze Zelda auf die Spieleliste", "Was steht auf der Spieleliste", "Lösche Zelda", "Zeig meine Notizen") {
            store.all(EntryKind.TIMER).size == 1 && has("N:", "Zahnarzt anrufen") && has("R:", "Blumen") && store.all(EntryKind.LIST_ITEM).isEmpty() }
        script("cancel in the middle", "Erstelle eine Erinnerung", "um 16:30 Uhr", "Abbrechen", "Erstelle einen Timer", "Stopp", "Neue Notiz", "Vergiss es") { entries().isEmpty() }
        script("undo", "Füge Milch zur Einkaufsliste hinzu", "Rückgängig") { entries().isEmpty() }
        println("EndToEnd conversations: $checks checks, ${failures.size} failures")
        failures.forEach { println("E2E-FAIL $it") }
        org.junit.Assert.assertTrue("${failures.size} conversation checks failed:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    @Test fun randomConversationsWithTheRealBrain() {
        val rnd = java.util.Random(77)
        val things = listOf("Milch", "Brot", "Eier", "Käse", "Zelda", "Hund rausbringen", "Zahnarzt anrufen", "Wäsche", "16 Brötchen", "Butter")
        val lists = listOf("Einkaufsliste", "Spieleliste", "Liste Einkauf", "Einkaufszettel", "Liste Spiele")
        val ends = listOf("Das war's", "Nein", "Stop", "Abbrechen", "Das reicht", "Bin zufrieden", "Egal", "Danke", "Ja")
        val junk = Regex("(?iu)^(?:und|noch|ja|nein|setze?|füge?|bitte|dazu|das war|stop|stopp|abbrechen|danke|egal|ok|okay|hake|lösche)\\b|\\b(?:hinzu|liste|einkaufsliste|zettel)\\b|^$")
        var made = 0
        repeat(25) { run ->
            fresh(); val log = mutableListOf<String>()
            repeat(12) {
                val thing = things[rnd.nextInt(things.size)]; val list = lists[rnd.nextInt(lists.size)]
                val u = when (rnd.nextInt(16)) {
                    0 -> "Füge $thing zur $list hinzu"; 1 -> "Setze $thing auf die $list"; 2 -> "Was steht auf der $list"; 3 -> "Hake $thing ab"; 4 -> "Lösche $thing"; 5 -> "Lösche alles auf der $list"
                    6 -> ends[rnd.nextInt(ends.size)]; 7 -> "Erinnere mich in ${5 + rnd.nextInt(50)} Minuten an $thing"; 8 -> "Notiere $thing"; 9 -> "Timer für ${1 + rnd.nextInt(30)} Minuten"
                    10 -> "Und noch $thing"; 11 -> "Erstelle einen neuen Eintrag"; 12 -> "Ich habe $thing gekauft"; 13 -> "Was muss ich heute tun"; 14 -> "Zeig meine Notizen"; else -> thing
                }
                log += u; val r = say(u); if (r.text.contains("<<")) failures += "random #$run “$u” -> ${r.text}"
            }
            made += EntryKind.entries.sumOf { store.all(it).size }
            val bad = EntryKind.entries.flatMap { store.all(it) }.filter { it.kind != EntryKind.TIMER && junk.containsMatchIn(it.title) }
            check("random #$run keeps junk out", bad.isEmpty()) { "junk=${bad.map { it.title }} after ${log.takeLast(6)}" }
        }
        check("the conversations made entries", made >= 80) { "only $made" }
        println("EndToEnd random: $checks checks, ${failures.size} failures, $made entries")
        failures.forEach { println("E2E-FAIL $it") }
        org.junit.Assert.assertTrue("${failures.size} random checks failed:\n" + failures.joinToString("\n"), failures.isEmpty())
    }
}
