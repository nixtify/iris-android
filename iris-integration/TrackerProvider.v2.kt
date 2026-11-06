package com.axiel7.anihyou

// DRAFT, uncompiled. Merge with the existing TrackerProvider.kt (query() for watching/airing stays as it is, plus the extension columns and the calendar path).

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.Bundle

class TrackerProviderV2 : ContentProvider() {
    override fun onCreate() = true

    private val read get() = requireNotNull(context).packageName + ".permission.READ_TRACKER_DATA"
    private val write get() = requireNotNull(context).packageName + ".permission.WRITE_TRACKER_ACTIONS"

    /** Fixed methods only. Anything else is rejected before any work is done. */
    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val ctx = requireNotNull(context)
        return when (method) {
            "capabilities" -> {
                ctx.enforceCallingPermission(read, "Tracker read permission required")
                Bundle().apply {
                    putInt("contract_version", 2)
                    putBoolean("write_progress", true); putBoolean("write_status", true); putBoolean("refresh", true)
                    putBoolean("extension_times", true); putBoolean("calendar", true)
                }
            }
            "set_progress", "set_status", "refresh" -> {
                ctx.enforceCallingPermission(write, "Tracker write permission required")
                val uid = Binder.getCallingUid()
                if (!Limits.allow(uid, method)) return result(false, "rate_limited")
                val action = TrackerAction.parse(method, extras) ?: return result(false, "invalid")   // media_id > 0, 0 <= progress <= 5000, status in the five allowed
                // Hand over to the main process; this process must stay credential- and network-free.
                ctx.sendBroadcast(Intent(ctx, TrackerActionReceiver::class.java).setPackage(ctx.packageName).putExtras(action.toBundle()))
                result(true, null)   // accepted, not yet carried out
            }
            else -> throw IllegalArgumentException("Unknown method")
        }
    }

    private fun result(ok: Boolean, error: String?) = Bundle().apply { putBoolean("ok", ok); error?.let { putString("error", it) } }

    // query(): keep the existing implementation and add:
    //  - "calendar" path: read calendar.json (see README step 5), params from/to (epoch s, [from,to), <= 31 days, <= 500 rows), scope=mine|all
    //  - extension columns on watching/airing/calendar: release_source, previous_airing_at, postponed, release_checked_at
    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor = TODO("merge with existing query()")
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = throw UnsupportedOperationException("Read only")
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = throw UnsupportedOperationException("Read only")
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = throw UnsupportedOperationException("Read only")
}

/** At most 30 writes per hour per calling uid; refresh at most once per 15 minutes. In-memory is enough (the provider process is short-lived). */
private object Limits {
    private val writes = HashMap<Int, ArrayDeque<Long>>()
    private var lastRefresh = 0L
    @Synchronized fun allow(uid: Int, method: String, now: Long = System.currentTimeMillis()): Boolean {
        if (method == "refresh") { if (now - lastRefresh < 15 * 60_000L) return false; lastRefresh = now; return true }
        val q = writes.getOrPut(uid) { ArrayDeque() }
        while (q.isNotEmpty() && now - q.first() > 3_600_000L) q.removeFirst()
        if (q.size >= 30) return false
        q.addLast(now); return true
    }
}
