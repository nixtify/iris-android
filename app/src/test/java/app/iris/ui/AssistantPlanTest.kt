package app.iris.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.assistant.Assistant
import app.iris.assistant.Reply
import app.iris.local.EntryKind
import app.iris.local.LocalStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/** The AI-use plan flow at the real `Assistant` entry, with a fake provider: dismissing a question, a rejected plan, a failing action. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AssistantPlanTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val store = LocalStore(context)
    private lateinit var assistant: Assistant
    private val replies = ArrayDeque<String>()
    private var providerCalls = 0

    @Before fun setUp() {
        org.robolectric.Shadows.shadowOf(context.packageManager).setSystemFeature(android.content.pm.PackageManager.FEATURE_CAMERA_FLASH, true)
        app.iris.core.CoreBridge.reset()
        java.util.Locale.setDefault(java.util.Locale.GERMAN)
        EntryKind.entries.forEach { k -> store.all(k).forEach { store.delete(it.id) } }
        org.stypox.dicio.iris.provider.IrisCloudPreferences.setOpenRouterConsent(context, true)
        org.stypox.dicio.iris.lumo.LumoPreferences.setEnabled(context, true)
        org.stypox.dicio.iris.provider.IrisCloudPreferences.setAiLevel(context, 4)
        replies.clear(); providerCalls = 0
        assistant = Assistant(context)
        assistant.planTransport = { _, _ -> providerCalls++; replies.removeFirst() }
    }

    @org.junit.After fun reset() {
        // the settings objects keep state across tests of one run: leave them as a fresh install has them
        org.stypox.dicio.iris.provider.IrisCloudPreferences.setAiLevel(context, 2)
        org.stypox.dicio.iris.provider.IrisCloudPreferences.setOpenRouterConsent(context, false)
        org.stypox.dicio.iris.lumo.LumoPreferences.setEnabled(context, false)
        app.iris.core.CoreBridge.eventWriterForTests = null
        app.iris.assistant.PlannerPrivacy.contactNamesForTests = null
        org.stypox.dicio.iris.memory.MemoryStore.write(context, "")
    }

    private fun say(text: String): Reply {
        val out = java.util.concurrent.atomic.AtomicReference<Reply>()
        val t = Thread { out.set(try { runBlocking { assistant.respond(text) } } catch (e: Throwable) { Reply("<<CRASH ${e.javaClass.simpleName}: ${e.message?.take(80)}>>") }) }
        t.start()
        val end = System.currentTimeMillis() + 30_000
        while (t.isAlive && System.currentTimeMillis() < end) { org.robolectric.shadows.ShadowLooper.idleMainLooper(50, java.util.concurrent.TimeUnit.MILLISECONDS); t.join(10) }
        return out.get() ?: Reply("<<TIMEOUT>>")
    }

    @Test fun aLongDismissalEndsTheQuestionWithoutAnotherProviderCall() {
        replies += """{"version":2,"actions":[{"type":"timer.set","seconds":600,"label":"Nudeln"}]}"""
        say("Stell mir einen Timer auf zehn Minuten für die Nudeln")
        val timers = store.all(EntryKind.TIMER).size
        assertEquals(1, timers)
        val before = providerCalls
        replies += """{"version":2,"ask":{"slot":"time"}}"""
        val asked = say("Erinnere mich bitte morgen an den Termin beim Zahnarzt")
        assertEquals(asked.text, before + 1, providerCalls)
        val r = say("Es reicht, ich brauche keinen Timer mehr")
        assertEquals("the dismissal must not reach the provider", before + 1, providerCalls)
        assertFalse(r.text, assistant.awaitingAnswer)
        assertEquals(timers, store.all(EntryKind.TIMER).size)
        assertTrue(store.all(EntryKind.REMINDER).isEmpty())
    }

    @Test fun aRejectedPlanCreatesNothingAndIsNotReadLocally() {
        replies += "das ist kein json"
        val r = say("Erinnere mich morgen um neun Uhr an den Zahnarzt bitte")
        assertEquals(1, providerCalls)
        assertFalse(r.text, r.ok)
        assertTrue(store.all(EntryKind.REMINDER).isEmpty())
    }

    @Test fun anActionThatDoesNotWorkStopsTheRestAndNothingIsRepeated() {
        // the first action names a reminder that does not exist: it fails, so the timer after it must not be started
        replies += """{"version":2,"actions":[{"type":"reminder.delete","title":"Frisör"},{"type":"timer.set","seconds":600,"label":"Nudeln"}]}"""
        val r = say("Lösche die Erinnerung Frisör und stelle danach einen Timer auf zehn Minuten für die Nudeln bitte")
        assertEquals(r.text, 1, providerCalls)
        assertTrue(r.text, store.all(EntryKind.TIMER).isEmpty())
        assertFalse(r.text, r.ok)
        assertTrue(r.text, r.text.contains("Noch offen: ein Schritt"))
    }

    @Test fun whatWasDoneIsReportedWhenALaterStepFails() {
        replies += """{"version":2,"actions":[{"type":"timer.set","seconds":600,"label":"Nudeln"},{"type":"reminder.delete","title":"Frisör"}]}"""
        val r = say("Stelle einen Timer auf zehn Minuten für die Nudeln und lösche danach die Erinnerung Frisör bitte")
        assertEquals(1, store.all(EntryKind.TIMER).size)
        assertFalse(r.text, r.ok)
        assertTrue(r.text, r.text.contains("Nudeln"))
    }

    @Test fun theActionsAreCarriedOutThroughTheCoreWithoutBeingReadAgain() {
        replies += """{"version":2,"actions":[{"type":"timer.set","seconds":600,"label":"Nudeln"},{"type":"timer.set","seconds":300,"label":"Eier"}]}"""
        val r = say("Mach einen Timer für zehn Minuten Nudeln und einen für fünf Minuten Eier bitte")
        assertTrue(r.text, r.ok)
        val timers = store.all(EntryKind.TIMER)
        assertEquals(r.text, 2, timers.size)
        assertEquals(setOf(600_000L, 300_000L), timers.map { it.durationMs }.toSet())
    }

    @Test fun aTitleThatSoundsLikeACommandIsOnlyATitle() {
        replies += """{"version":2,"actions":[{"type":"note.add","text":"Wecker für 16 und 1"}]}"""
        say("Notiere mir bitte Wecker für 16 und 1 und danach noch etwas anderes was ich dir später sage")
        assertEquals(1, providerCalls)
        assertEquals(1, store.all(EntryKind.NOTE).size)
        assertEquals("Wecker für 16 und 1", store.all(EntryKind.NOTE)[0].title)
    }

    // ---- a plan that waits for a confirmation goes on exactly once ----

    private val zone = java.time.ZoneId.of("America/New_York")
    private val written = mutableListOf<Triple<String, Long, Int>>()   // title, start, reminders that existed when it was written

    private fun calendarAllowed() {
        org.robolectric.Shadows.shadowOf(context).grantPermissions(android.Manifest.permission.WRITE_CALENDAR)
        org.stypox.dicio.iris.provider.IrisCloudPreferences.setOpenRouterConsent(context, true)
        app.iris.core.CoreBridge.eventWriterForTests = { e -> written += Triple(e.getString("title"), e.getLong("start_at"), store.all(EntryKind.REMINDER).size); "Test" }
    }

    private fun at(day: LocalDate, hh: Int, mm: Int) = day.atTime(hh, mm).atZone(zone).toInstant().toEpochMilli()

    private fun eventAndReminder(): String {
        val day = java.time.LocalDate.now(zone).plusDays(1)
        return """{"version":2,"actions":[{"type":"calendar.event","title":"Zahnarzt","date":"$day","time":"16:30"},{"type":"reminder.create","title":"Zahnarzt","date":"$day","time":"16:00"}]}"""
    }

    private val order = "Leg morgen um 16:30 einen Termin an und erinnere mich 30 Minuten vorher."

    @Test fun aYesAfterTheQuestionCreatesTheEventAndTheReminderExactlyOnceInTheDeviceZone() {
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone(zone))
        calendarAllowed()
        replies += eventAndReminder()
        val asked = say(order)
        assertTrue(asked.text, assistant.awaitingAnswer)
        assertEquals("one provider call for the order", 1, providerCalls)
        assertTrue("nothing before the answer", written.isEmpty() && store.all(EntryKind.REMINDER).isEmpty())
        val done = say("Ja")
        assertEquals("the answer is not planned again", 1, providerCalls)
        val day = java.time.LocalDate.now(zone).plusDays(1)
        assertEquals(done.text, listOf(Triple("Zahnarzt", at(day, 16, 30), 0)), written)   // the event came first: no reminder yet
        val reminders = store.all(EntryKind.REMINDER)
        assertEquals(done.text, listOf(at(day, 16, 0)), reminders.map { it.dueAt })
        // a second yes does nothing again
        say("Ja")
        assertEquals(1, written.size)
        assertEquals(1, store.all(EntryKind.REMINDER).size)
    }

    @Test fun aNoALetItBeOrAnUnclearResultStartsNothingThatWaits() {
        calendarAllowed()
        for (answer in listOf("Nein", "Lassen wir's")) {
            written.clear(); store.all(EntryKind.REMINDER).forEach { store.delete(it.id) }
            app.iris.core.CoreBridge.reset(); assistant = Assistant(context); assistant.planTransport = { _, _ -> providerCalls++; replies.removeFirst() }
            replies += eventAndReminder()
            say(order)
            say(answer)
            assertTrue(answer, written.isEmpty())
            assertTrue("$answer: the waiting reminder must not start", store.all(EntryKind.REMINDER).isEmpty())
            say("Ja")
            assertTrue("$answer: and a later yes finds nothing waiting", store.all(EntryKind.REMINDER).isEmpty() && written.isEmpty())
        }
        // the calendar cannot be written: the confirmed step has an unclear result, so the reminder after it does not start
        written.clear()
        app.iris.core.CoreBridge.reset(); assistant = Assistant(context); assistant.planTransport = { _, _ -> providerCalls++; replies.removeFirst() }
        app.iris.core.CoreBridge.eventWriterForTests = { null }
        replies += eventAndReminder()
        say(order)
        val failed = say("Ja")
        assertFalse(failed.text, failed.ok)
        assertTrue(store.all(EntryKind.REMINDER).isEmpty())
    }

    @Test fun anotherRequestInsteadOfTheAnswerDropsTheWaitingStep() {
        calendarAllowed()
        replies += eventAndReminder()
        say(order)
        say("Wie spät ist es")
        say("Ja")
        assertTrue(written.isEmpty() && store.all(EntryKind.REMINDER).isEmpty())
    }

    // ---- steps of the app, in order ----

    @Test fun aStepOfTheAppRunsInOrderAndTheRestFollowsOnce() {
        replies += """{"version":2,"actions":[{"type":"battery.show"},{"type":"timer.set","seconds":600,"label":"Nudeln"}]}"""
        val r = say("Wie voll ist der Akku und stelle danach einen Timer auf zehn Minuten für die Nudeln bitte")
        assertEquals(r.text, 1, providerCalls)
        assertEquals(r.text, 1, store.all(EntryKind.TIMER).size)
        assertTrue(r.text, r.ok)
        say("Ja")
        assertEquals("nothing runs twice", 1, store.all(EntryKind.TIMER).size)
    }

    @Test fun aStepOfTheAppThatFailsEndsThePlan() {
        // no flashlight in the test phone: the step fails, so the timer after it must not start
        replies += """{"version":2,"actions":[{"type":"flashlight.set","on":true},{"type":"timer.set","seconds":600,"label":"Nudeln"}]}"""
        val r = say("Mach die Taschenlampe an und danach stelle einen Timer auf zehn Minuten für die Nudeln bitte")
        assertEquals(r.text, 1, providerCalls)
        assertFalse(r.text, r.ok)
        assertTrue(store.all(EntryKind.TIMER).isEmpty())
        assertTrue(r.text, r.text.contains("Noch offen"))
    }

    // ---- a plain command needs no provider, at every level ----

    @Test fun aPlainCommandNeverCallsTheProviderAtAnyLevel() {
        for (level in 1..4) {
            org.stypox.dicio.iris.provider.IrisCloudPreferences.setAiLevel(context, level)
            say("Mach bitte mal die Taschenlampe an für mich")
            say("Wie voll ist der Akku")
        }
        assertEquals(0, providerCalls)
    }

    // ---- the provider does not answer: safe, and not the same as a rejected reply ----

    private fun clockApp() {
        val info = android.content.pm.ResolveInfo().apply { activityInfo = android.content.pm.ActivityInfo().apply { packageName = "com.test.clock"; name = "Clock" } }
        org.robolectric.Shadows.shadowOf(context.packageManager).addResolveInfoForIntent(android.content.Intent(android.provider.AlarmClock.ACTION_SET_ALARM), info)
    }

    private val ambiguousAlarm = "Kannst du bitte einen Wecker für 16 und 1 erstellen? Er soll mich wecken halt, das freue ich mich schon auf."

    @Test fun aTimeoutOfTheProviderNeverSetsAnAlarmThroughTheLocalReading() {
        assertTransportFailureLeavesAlarmUntouched(java.net.SocketTimeoutException("timeout"))
    }

    @Test fun aLumoTimeoutNeverSetsAnAlarmThroughTheLocalReading() {
        assertTransportFailureLeavesAlarmUntouched(org.stypox.dicio.iris.lumo.LumoUnavailable("timeout"))
    }

    private fun assertTransportFailureLeavesAlarmUntouched(failure: Exception) {
        clockApp()
        assistant.planTransport = { _, _ -> providerCalls++; throw failure }
        val r = say(ambiguousAlarm)
        assertEquals(1, providerCalls)
        assertFalse(r.text, r.ok)
        assertTrue(r.text, r.text.contains("nichts geändert"))
        assertNull("no alarm was asked of the clock app", org.robolectric.Shadows.shadowOf(context as android.app.Application).nextStartedActivity)
        assertTrue(store.all(EntryKind.REMINDER).isEmpty() && store.all(EntryKind.TIMER).isEmpty())
        assertFalse(assistant.awaitingAnswer)
    }

    @Test fun aFormallyRejectedAnswerIsAnotherCaseAndAlsoSetsNoAlarm() {
        clockApp()
        replies += """{"version":2,"actions":[{"type":"alarm.set","time":"7:00"}]}"""
        val r = say(ambiguousAlarm)
        assertEquals(1, providerCalls)
        assertFalse(r.text, r.ok)
        assertTrue(r.text, r.text.contains("nicht sicher"))
        assertNull(org.robolectric.Shadows.shadowOf(context as android.app.Application).nextStartedActivity)
    }

    // ---- what the online AI can be sent: the tools, the clock and the current sentence, with what is private replaced ----

    private val sent = mutableListOf<Pair<String, String>>()

    @Test fun theProviderGetsTheToolsTheClockAndTheMaskedSentenceOnly() {
        // everything the phone knows that is private: entries, a note, contacts, a memory, an account
        val now = System.currentTimeMillis()
        store.put(app.iris.local.LocalEntry(id = "r1", kind = EntryKind.REMINDER, title = "Geheim Zahnarzt Dr Weiss", collection = "", dueAt = now + 86_400_000, zone = "UTC", repeat = "", pending = true, createdAt = now, remainingMs = 0, durationMs = 0))
        store.put(app.iris.local.LocalEntry(id = "n1", kind = EntryKind.NOTE, title = "PIN 4711", collection = "", dueAt = null, zone = "UTC", repeat = "", pending = true, createdAt = now, remainingMs = 0, durationMs = 0))
        store.put(app.iris.local.LocalEntry(id = "l1", kind = EntryKind.LIST_ITEM, title = "Hämorrhoidensalbe", collection = "Einkauf", dueAt = null, zone = "UTC", repeat = "", pending = true, createdAt = now, remainingMs = 0, durationMs = 0))
        app.iris.assistant.PlannerPrivacy.contactNamesForTests = { listOf("Mama", "Ada Lovelace") }
        org.stypox.dicio.iris.memory.MemoryStore.write(context, "krankheit: Migräne")
        // every optional way of giving the AI more is switched on: none of them reaches the planner
        org.stypox.dicio.iris.provider.IrisCloudPreferences.setAiLevel(context, 4)
        assistant.planTransport = { system, user -> providerCalls++; sent += system to user; replies.removeFirst() }
        val day = LocalDate.now().plusDays(1)
        replies += """{"version":2,"actions":[{"type":"reminder.create","title":"Rechnung Kontakt1 Nummer1","date":"$day","time":"09:00"}]}"""
        val said = "Erinnere mich morgen um 9 Uhr an die Rechnung von Ada Lovelace unter 0171 2345678 und schreibe an ada@example.org und überweise auf DE89 3704 0044 0532 0130 00 wegen Migräne"
        val r = say(said)
        assertEquals(r.text, 1, sent.size)
        val (system, user) = sent.single()
        val all = system + "\n" + user
        for (secret in listOf("Ada", "Lovelace", "0171", "2345678", "ada@example.org", "DE89", "3704", "Migräne", "Geheim", "Dr Weiss", "4711", "Hämorrhoidensalbe", "Weiss")) {
            assertFalse("the provider must not get '$secret': $all", all.contains(secret))
        }
        assertTrue(user, user.contains("Kontakt1") && user.contains("Nummer1") && user.contains("Mail1") && user.contains("Konto1") && user.contains("Angabe1"))
        assertEquals("the system text is the planner prompt and nothing else", app.iris.core.CoreBridge.planPrompt(context, "de", said), system)
        // the order still works: the checked action got its own words back, on the phone only
        assertTrue(r.text, r.ok)
        val titles = store.all(EntryKind.REMINDER).map { it.title }
        assertTrue(titles.toString(), titles.any { it == "Rechnung Ada Lovelace 0171 2345678" })
    }

    @Test fun whatAReadingStepReturnsNeverGoesBackToTheProvider() {
        val now = System.currentTimeMillis()
        store.put(app.iris.local.LocalEntry(id = "r2", kind = EntryKind.REMINDER, title = "Geheimtermin Anwalt", collection = "", dueAt = now + 3_600_000, zone = "UTC", repeat = "", pending = true, createdAt = now, remainingMs = 0, durationMs = 0))
        assistant.planTransport = { system, user -> providerCalls++; sent += system to user; replies.removeFirst() }
        replies += """{"version":2,"actions":[{"type":"reminder.show"},{"type":"timer.set","seconds":600,"label":"Nudeln"}]}"""
        val r = say("Zeig mir meine Erinnerungen und stelle danach einen Timer auf zehn Minuten für die Nudeln bitte")
        assertEquals("the provider is asked once, never with the result", 1, providerCalls)
        assertTrue("the result is shown on the phone", r.text.contains("Geheimtermin"))
        assertFalse(sent.joinToString { it.first + it.second }.contains("Geheimtermin"))
        assertEquals(1, store.all(EntryKind.TIMER).size)
    }

    // ---- the cases of the acceptance log ----

    @Test fun twoListsWithSevenEntriesAreOneOrderNotARejection() {
        replies += """{"version":2,"actions":[{"type":"list.add","list":"Einkauf","items":["Döner","Waschmittel","Milch","Zucchini","Gurke","Paprika"]},{"type":"list.add","list":"Klamotten kaufen","items":["Schuhe"]}]}"""
        val r = say("Erstelle mir eine Liste für Döner, Waschmittel, Milch, Zucchini, Gurke, Paprika. Das kommt auf die Einkaufsliste. Und dann für Schuhe kaufen kommt auf die To-do-Liste Klamotten kaufen.")
        assertTrue(r.text, r.ok)
        val items = store.all(EntryKind.LIST_ITEM)
        assertEquals(r.text, listOf(6, 1), listOf(items.count { it.collection == "Einkauf" }, items.count { it.collection == "Klamotten kaufen" }))
    }

    @Test fun tickingOffWhatTwoListsShareNeverShowsTheListsToTheProvider() {
        val now = System.currentTimeMillis()
        for ((list, title) in listOf("Einkauf" to "Kürbiskern", "Einkauf" to "Zimtstern", "Essliste" to "Kürbiskern", "Essliste" to "Lebkuchen", "Essliste" to "Zimtstern")) {
            store.put(app.iris.local.LocalEntry(kind = EntryKind.LIST_ITEM, title = title, collection = list, createdAt = now))
        }
        assistant.planTransport = { system, user -> providerCalls++; sent += system to user; replies.removeFirst() }
        replies += """{"version":2,"actions":[{"type":"list.check_common","list":"Essliste","other":"Einkauf"}]}"""
        val r = say("Hake bitte alles, was auf meiner Einkaufsliste ist, von der Essliste ebenfalls ab.")
        assertEquals(r.text, 1, providerCalls)
        assertEquals(listOf("Lebkuchen"), store.all(EntryKind.LIST_ITEM).filter { it.collection == "Essliste" && it.pending }.map { it.title })
        assertFalse(sent.joinToString { it.first + it.second }.let { it.contains("Kürbiskern") || it.contains("Zimtstern") || it.contains("Lebkuchen") })
    }

    @Test fun theReasonOfARejectionAndOfAFailureIsInTheLog() {
        clockApp()
        replies += """{"version":2,"actions":[{"type":"alarm.set","time":"7:00"}]}"""
        say(ambiguousAlarm)
        assertTrue(assistant.lastLogNote(), assistant.lastLogNote().contains("plan rejected: "))
        clockApp()
        assistant.planTransport = { _, _ -> providerCalls++; throw java.net.SocketTimeoutException("timeout") }
        say(ambiguousAlarm)
        assertTrue(assistant.lastLogNote(), assistant.lastLogNote().contains("SocketTimeoutException"))
    }

    // ---- "smart": what the local side cannot place goes to the online AI, which asks back ----

    private val unplaced = "Mach das mit den Dingen für Samstag"

    @Test fun whatTheLocalSideCannotPlaceGoesToTheAiAtTheSmartLevelAndItAsksBack() {
        org.stypox.dicio.iris.provider.IrisCloudPreferences.setAiLevel(context, 3)
        replies += """{"version":2,"ask":{"slot":"other","question":"Was genau soll ich für Samstag tun?"}}"""
        val asked = say(unplaced)
        assertEquals(asked.text + " | " + assistant.lastLogNote(), 1, providerCalls)
        assertEquals("Was genau soll ich für Samstag tun?", asked.text)
        assertFalse(asked.text, asked.text.contains("nicht verstanden"))
        assertTrue(assistant.awaitingAnswer)
        // the answer completes the order: the AI is asked once more, and the timer is carried out on the phone
        replies += """{"version":2,"actions":[{"type":"timer.set","seconds":600,"label":"Nudeln"}]}"""
        val done = say("Einen Timer für zehn Minuten Nudeln")
        assertEquals(2, providerCalls)
        assertTrue(done.text, done.ok)
        assertEquals(1, store.all(EntryKind.TIMER).size)
    }

    @Test fun theSparingLevelsKeepTheLocalAnswerAndAskNothing() {
        for (level in 1..2) {
            org.stypox.dicio.iris.provider.IrisCloudPreferences.setAiLevel(context, level)
            val r = say(unplaced)
            assertEquals("level $level", 0, providerCalls)
            assertFalse(r.text, r.ok)
        }
    }
}
