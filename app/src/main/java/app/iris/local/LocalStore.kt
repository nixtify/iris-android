package app.iris.local

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.flow.MutableStateFlow

/** A separate, versioned SQLite store; no destructive fallback or changes to other Iris databases. */
class LocalStore(context: Context) {
    private val db = helper(context.applicationContext)

    fun all(kind: EntryKind? = null): List<LocalEntry> = synchronized(lock) {
        db.readableDatabase.query("entries", null, kind?.let { "kind=?" }, kind?.let { arrayOf(it.name) }, null, null,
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
                ))
            }
        }
    }
    fun get(id: String): LocalEntry? = all().firstOrNull { it.id == id }
    fun put(entry: LocalEntry) = synchronized(lock) {
        require(entry.title.isNotBlank() && entry.title.length <= 500)
        require(entry.collection.length <= 100)
        val v = ContentValues().apply {
            put("id", entry.id); put("kind", entry.kind.name); put("title", entry.title)
            put("collection_name", entry.collection); put("due_at", entry.dueAt)
            put("anchor_time", entry.atTime); put("zone", entry.zone); put("repeat_rule", entry.repeat); put("pending", if (entry.pending) 1 else 0)
        }
        val writable = db.writableDatabase
        if (writable.update("entries", v, "id=?", arrayOf(entry.id)) == 0) writable.insertOrThrow("entries", null, v)
        changes.value += 1
    }
    fun delete(id: String): Boolean = synchronized(lock) {
        (db.writableDatabase.delete("entries", "id=?", arrayOf(id)) > 0).also { if (it) changes.value += 1 }
    }

    private class Database(context: Context) : SQLiteOpenHelper(context, "iris-local.db", null, 1) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL("CREATE TABLE entries(id TEXT PRIMARY KEY NOT NULL, kind TEXT NOT NULL, title TEXT NOT NULL, collection_name TEXT NOT NULL, due_at INTEGER, zone TEXT NOT NULL, repeat_rule TEXT NOT NULL, pending INTEGER NOT NULL, anchor_time TEXT NOT NULL)")
            db.execSQL("CREATE INDEX entries_due ON entries(pending, due_at)")
        }
        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
    }
    companion object {
        internal val lock = Any()
        val changes = MutableStateFlow(0L)
        @Volatile private var database: Database? = null
        private fun helper(context: Context): Database = synchronized(lock) { database ?: Database(context).also { database = it } }
    }
}
