package app.iris.local

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A database of the version before still opens with everything in it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class LocalStoreUpgradeTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    @Test fun version3KeepsItsEntriesAndTakesASequence() {
        LocalStore.closeForTests()
        val file = context.getDatabasePath("iris-local.db").apply { parentFile!!.mkdirs(); delete() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL("CREATE TABLE entries(id TEXT PRIMARY KEY NOT NULL, kind TEXT NOT NULL, title TEXT NOT NULL, collection_name TEXT NOT NULL, due_at INTEGER, zone TEXT NOT NULL, repeat_rule TEXT NOT NULL, pending INTEGER NOT NULL, anchor_time TEXT NOT NULL, created_at INTEGER NOT NULL DEFAULT 0, remaining_ms INTEGER NOT NULL DEFAULT 0, duration_ms INTEGER NOT NULL DEFAULT 0)")
            db.execSQL("CREATE INDEX entries_due ON entries(pending, due_at)")
            db.execSQL("INSERT INTO entries VALUES('t','TIMER','Tee','',5000,'Europe/Berlin','',1,'',7,90000,600000)")
            db.version = 3
        }
        val store = LocalStore(context)
        val old = store.get("t")!!
        assertEquals(LocalEntry("t", EntryKind.TIMER, "Tee", dueAt = 5000, zone = "Europe/Berlin", atTime = "", createdAt = 7, remainingMs = 90_000, durationMs = 600_000), old)
        val steps = TimerSequence(listOf(SequenceStep("Nudeln", 600_000, wait = true), SequenceStep("", 300_000)), rounds = 3, at = 4)
        store.put(old.copy(sequence = steps))
        assertEquals(steps, store.get("t")!!.sequence)

        // what cannot be read leaves a plain timer, and the others with it
        store.put(old.copy(id = "u", title = "Reis"))
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use { it.execSQL("UPDATE entries SET sequence='{\"steps\": [' WHERE id='t'") }
        assertEquals(setOf("t", "u"), store.all().map { it.id }.toSet())
        assertNull(store.get("t")!!.sequence)
        assertEquals(90_000L, store.get("t")!!.remainingMs)
        store.all().forEach { store.delete(it.id) }
        LocalStore.closeForTests()
    }
}
