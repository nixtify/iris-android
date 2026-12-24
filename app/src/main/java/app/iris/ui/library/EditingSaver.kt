package app.iris.ui.library

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import app.iris.core.CoreBridge
import app.iris.local.EntryKind
import app.iris.local.LocalEntry
import com.anisync.android.presentation.home.Editing
import org.json.JSONObject

/** Keeps the editor open when the phone is turned, or when Android ends Iris in the background: which one, with the entry it changes as it was opened. */
internal val EditingSaver: Saver<Editing?, Any> = listSaver(
    save = { page -> page?.let { listOf(it.kind.name, it.list, it.entry?.let(::written).orEmpty()) }.orEmpty() },
    restore = { (kind, list, entry) -> Editing(EntryKind.valueOf(kind), entry.takeIf { it.isNotEmpty() }?.let(::read), list) },
)

private fun written(entry: LocalEntry) = CoreBridge.json(entry).put("at_time", entry.atTime).toString()

private fun read(text: String) = JSONObject(text).let { CoreBridge.entryOf(it).copy(atTime = it.getString("at_time")) }
