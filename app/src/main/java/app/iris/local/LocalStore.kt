package app.iris.local

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.annotation.VisibleForTesting
import app.iris.log.IrisLog
import kotlinx.coroutines.flow.MutableStateFlow

/** A separate, versioned SQLite store; no destructive fallback or changes to other Iris databases. */
class LocalStore(context: Context) {
    private val db = helper(context.applicationContext)
    private val plan = RingPlan(context.applicationContext)

    fun all(kind: EntryKind? = null): List<LocalEntry> = query(kind?.let { "kind=?" }, kind?.let { arrayOf(it.name) })
    fun get(id: String): LocalEntry? = query("id=?", arrayOf(id)).firstOrNull()

    /** The names of the lists that hold at least one entry, most used first. */
    fun collections(): List<String> = all(EntryKind.LIST_ITEM).groupingBy { it.collection }.eachCount().entries.sortedByDescending { it.value }.map { it.key }

    private fun query(where: String?, args: Array<String>?): List<LocalEntry> = synchronized(lock) {
        db.readableDatabase.query("entries", null, where, args, null, null,
            "CASE WHEN due_at IS NULL THEN 1 ELSE 0 END, due_at, rowid").use { c ->
            buildList {
                while (c.moveToNext()) add(LocalEntry(
                    id = c.getString(c.getColumnIndexOrThrow("id")),
                    kind = EntryKind.valueOf(c.getString(c.getColumnIndexOrThrow("kind"))),
                    title = c.getString(c.getColumnIndexOrThrow("title")),
                    collection = c.getString(c.getColumnIndexOrThrow("collection_name")),
                    dueAt = c.getColumnIndexOrThrow("due_at").let { if (c.isNull(it)) null else c.getLong(it) },
                    zone = c.getString(c.getColumnIndexOrThrow("zone")),
                    repeat = c.getString(c.getColumnIndexOrThrow("repeat_rule")),
                    pending = c.getInt(c.getColumnIndexOrThrow("pending")) != 0,
                    atTime = c.getString(c.getColumnIndexOrThrow("anchor_time")),
                    createdAt = c.getLong(c.getColumnIndexOrThrow("created_at")),
                    remainingMs = c.getLong(c.getColumnIndexOrThrow("remaining_ms")),
                    durationMs = c.getLong(c.getColumnIndexOrThrow("duration_ms")),
                    sequence = sequence(c.getString(c.getColumnIndexOrThrow("sequence"))),
                ))
            }
        }
    }

    /** The stored steps. What cannot be read leaves a plain timer of the step that ran, and the other entries with it. */
    private fun sequence(stored: String): TimerSequence? {
        if (stored.isEmpty()) return null
        return TimerSequence.of(stored).also { if (it == null) IrisLog.w("Reminder", "the steps of a timer are unreadable, it goes on as a plain one") }
    }

    fun put(entry: LocalEntry) = synchronized(lock) {
        write(entry)
        if (entry.kind in RINGING) mirror()
    }
    private fun write(entry: LocalEntry) {
        // the core keeps the notes; one that is written here would be out of sight
        require(entry.kind != EntryKind.NOTE)
        require(entry.title.isNotBlank() && entry.title.length <= 500)
        require(entry.collection.length <= 100)
        val v = ContentValues().apply {
            put("id", entry.id); put("kind", entry.kind.name); put("title", entry.title)
            put("collection_name", entry.collection); put("due_at", entry.dueAt)
            put("anchor_time", entry.atTime); put("zone", entry.zone); put("repeat_rule", entry.repeat); put("pending", if (entry.pending) 1 else 0); put("created_at", entry.createdAt); put("remaining_ms", entry.remainingMs); put("duration_ms", entry.durationMs)
            put("sequence", entry.sequence?.json()?.toString().orEmpty())
        }
        val writable = db.writableDatabase
        if (writable.update("entries", v, "id=?", arrayOf(entry.id)) == 0) writable.insertOrThrow("entries", null, v)
        changes.value += 1
    }
    fun putAll(entries: List<LocalEntry>) = synchronized(lock) {
        val writable = db.writableDatabase
        writable.beginTransaction()
        try { entries.forEach(::write); writable.setTransactionSuccessful() }
        finally { writable.endTransaction() }
        changes.value += 1
        if (entries.any { it.kind in RINGING }) mirror()
    }
    fun delete(id: String): Boolean = synchronized(lock) {
        (db.writableDatabase.delete("entries", "id=?", arrayOf(id)) > 0).also { if (it) { changes.value += 1; mirror() } }
    }

    /** Old notes that the core has now: all of them go, or none. */
    fun deleteNotes(ids: List<String>) = synchronized(lock) {
        val writable = db.writableDatabase
        writable.beginTransaction()
        try {
            ids.forEach { writable.delete("entries", "id=? AND kind=?", arrayOf(it, EntryKind.NOTE.name)) }
            writable.setTransactionSuccessful()
        } finally { writable.endTransaction() }
        changes.value += 1
    }

    /** Tests put rows here that the app itself does not write any more. */
    @VisibleForTesting internal val rows: SQLiteDatabase get() = db.writableDatabase

    /** The copy for the time between a restart and the first unlocking follows every change, whoever makes it. */
    private fun mirror() = plan.mirror(all().filter { it.rings })

    private class Database(context: Context) : SQLiteOpenHelper(context, "iris-local.db", null, 4) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL("CREATE TABLE entries(id TEXT PRIMARY KEY NOT NULL, kind TEXT NOT NULL, title TEXT NOT NULL, collection_name TEXT NOT NULL, due_at INTEGER, zone TEXT NOT NULL, repeat_rule TEXT NOT NULL, pending INTEGER NOT NULL, anchor_time TEXT NOT NULL, created_at INTEGER NOT NULL DEFAULT 0, remaining_ms INTEGER NOT NULL DEFAULT 0, duration_ms INTEGER NOT NULL DEFAULT 0, sequence TEXT NOT NULL DEFAULT '')")
            db.execSQL("CREATE INDEX entries_due ON entries(pending, due_at)")
        }
        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            // Version 2 adds the creation time; existing entries keep everything else.
            if (oldVersion < 2) db.execSQL("ALTER TABLE entries ADD COLUMN created_at INTEGER NOT NULL DEFAULT 0")
            // Version 3 lets a timer be paused and started again.
            if (oldVersion < 3) {
                db.execSQL("ALTER TABLE entries ADD COLUMN remaining_ms INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE entries ADD COLUMN duration_ms INTEGER NOT NULL DEFAULT 0")
            }
            // Version 4 lets several timers run one after the other as one entry.
            if (oldVersion < 4) db.execSQL("ALTER TABLE entries ADD COLUMN sequence TEXT NOT NULL DEFAULT ''")
        }
    }
    companion object {
        internal val lock = Any()
        private val RINGING = setOf(EntryKind.REMINDER, EntryKind.TIMER)
        val changes = MutableStateFlow(0L)
        @Volatile private var database: Database? = null
        /** The next use opens the file again, as a new version of the app does. */
        @VisibleForTesting internal fun closeForTests() = synchronized(lock) { database?.close(); database = null }
        private fun helper(context: Context): Database = synchronized(lock) { database ?: Database(context).also { database = it } }
    }
}
