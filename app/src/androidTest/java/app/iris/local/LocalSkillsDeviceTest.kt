package app.iris.local

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import androidx.test.ext.junit.runners.AndroidJUnit4

/** Run on a device: exercises real SQLite and notification scheduling, without changing other entries. */
@RunWith(AndroidJUnit4::class)
class LocalSkillsDeviceTest {
    private val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun createEditReadDeleteKeepsTheSameId() {
        val store = LocalStore(context)
        val entry = LocalEntry(kind = EntryKind.LIST_ITEM, title = "native storage fixture", collection = "fixture")
        try {
            store.put(entry)
            assertEquals(entry, LocalStore(context).get(entry.id))
            store.put(entry.copy(title = "edited fixture"))
            assertEquals("edited fixture", store.get(entry.id)?.title)
            assertEquals(1, store.all().count { it.id == entry.id })
            assertTrue(store.delete(entry.id))
            assertNull(store.get(entry.id))
        } finally { store.delete(entry.id) }
    }

    @Test fun assistantCreatesReminderFromOriginalTimeWordsWithoutTheModel() = kotlinx.coroutines.runBlocking {
        val store = LocalStore(context)
        val title = "integration-${java.util.UUID.randomUUID()}"
        val scheduler = ReminderScheduler(context)
        try {
            val response = app.iris.assistant.Assistant(context).respond("Erinnere mich morgen um acht an $title")
            assertTrue(response.card is app.iris.assistant.ChatCard.LocalItems)
            val entry = store.all(EntryKind.REMINDER).single { it.title == title }
            assertEquals(8, java.time.Instant.ofEpochMilli(entry.dueAt!!).atZone(java.time.ZoneId.of(entry.zone)).hour)
        } finally {
            store.all().filter { it.title == title }.forEach { scheduler.cancel(it); store.delete(it.id) }
        }
    }

    @Test fun staleReminderBroadcastCannotCompleteAnEditedEntry() {
        val store = LocalStore(context)
        val scheduler = ReminderScheduler(context)
        val oldTime = System.currentTimeMillis() - 60_000
        val entry = LocalEntry(kind = EntryKind.REMINDER, title = "stale broadcast fixture", dueAt = oldTime + 3_600_000)
        try {
            store.put(entry)
            scheduler.deliver(entry.id, oldTime)
            assertEquals(entry, store.get(entry.id))
            store.delete(entry.id)
            scheduler.deliver(entry.id, entry.dueAt!!)
            assertNull(store.get(entry.id))
        } finally { scheduler.cancel(entry); store.delete(entry.id) }
    }
}
