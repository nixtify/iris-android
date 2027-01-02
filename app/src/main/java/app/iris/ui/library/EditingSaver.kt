package app.iris.ui.library

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import app.iris.core.CoreBridge
import app.iris.lists.OpenedItem
import app.iris.local.EntryKind
import app.iris.local.LocalEntry
import com.anisync.android.presentation.home.Editing
import org.json.JSONObject

/** Keeps the editor open when the phone is turned, or when Android ends Iris in the background: which one, with what it changes as it was opened. The page of a note keeps that itself (`OpenNotes`). */
internal val EditingSaver: Saver<Editing?, Any> = listSaver(
    save = { page -> page?.let { listOf(it.kind.name, it.list, it.entry?.let(::written).orEmpty(), it.folder.orEmpty(), it.key, it.item?.let(::written).orEmpty()) }.orEmpty() },
    restore = { saved ->
        val (kind, list, entry, folder, key) = saved
        Editing(EntryKind.valueOf(kind), entry.takeIf { it.isNotEmpty() }?.let(::read), list, folder = folder.ifEmpty { null }, item = saved[5].takeIf { it.isNotEmpty() }?.let(::item), key = key)
    },
)

private fun written(entry: LocalEntry) = CoreBridge.json(entry).put("at_time", entry.atTime).toString()

private fun written(item: OpenedItem) = JSONObject().put("id", item.id).put("title", item.title).put("list", item.list).toString()

private fun item(text: String) = JSONObject(text).let { OpenedItem(it.getString("id"), it.getString("title"), it.getString("list")) }

private fun read(text: String) = JSONObject(text).let { CoreBridge.entryOf(it).copy(atTime = it.getString("at_time")) }
