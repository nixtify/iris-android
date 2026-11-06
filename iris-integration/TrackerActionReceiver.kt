package com.axiel7.anihyou

// DRAFT, uncompiled. Runs in the MAIN process (normal Koin/network available), not exported.

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class TrackerActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = TrackerAction.fromBundle(intent.extras ?: return) ?: return
        // TODO: enqueue a one-time WorkManager job (unique per media id) that
        //   - for SetProgress/SetStatus: re-validates against the signed-in user's list, calls the same update use case as the edit-media screen,
        //     then republishes the tracker snapshot (TrackerSnapshotStore.recordPage) so reads agree;
        //   - for Refresh: runs the existing list refresh + extension sync once.
        // Log only the method name and the result code. Never log titles or ids together with an account.
    }
}

/** Validated, minimal action: the only thing that ever crosses the process boundary. */
sealed interface TrackerAction {
    data class SetProgress(val mediaId: Long, val progress: Int) : TrackerAction
    data class SetStatus(val mediaId: Long, val status: String) : TrackerAction
    data object Refresh : TrackerAction
    fun toBundle(): android.os.Bundle = android.os.Bundle().apply {
        when (this@TrackerAction) {
            is SetProgress -> { putString("m", "set_progress"); putLong("media_id", mediaId); putInt("progress", progress) }
            is SetStatus -> { putString("m", "set_status"); putLong("media_id", mediaId); putString("status", status) }
            Refresh -> putString("m", "refresh")
        }
    }
    companion object {
        private val STATUSES = setOf("CURRENT", "PLANNING", "COMPLETED", "PAUSED", "DROPPED")
        fun parse(method: String, extras: android.os.Bundle?): TrackerAction? = when (method) {
            "set_progress" -> extras?.let { e -> val id = e.getLong("media_id", -1); val p = e.getInt("progress", -1); if (id > 0 && p in 0..5000) SetProgress(id, p) else null }
            "set_status" -> extras?.let { e -> val id = e.getLong("media_id", -1); val s = e.getString("status"); if (id > 0 && s in STATUSES) SetStatus(id, s!!) else null }
            "refresh" -> Refresh
            else -> null
        }
        fun fromBundle(b: android.os.Bundle): TrackerAction? = parse(b.getString("m") ?: return null, b)
    }
}
