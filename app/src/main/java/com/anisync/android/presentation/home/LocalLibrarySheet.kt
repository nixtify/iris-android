package com.anisync.android.presentation.home

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.iris.local.*
import com.anisync.android.R
import com.anisync.android.presentation.components.AppAlertDialog as AlertDialog
import com.anisync.android.presentation.components.AppModalBottomSheet as ModalBottomSheet
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Uses the same Material theme and surfaces as the Iris conversation. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocalLibrarySheet(initialKind: EntryKind = EntryKind.REMINDER, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val store = remember { LocalStore(context) }
    val scheduler = remember { ReminderScheduler(context) }
    val scope = rememberCoroutineScope()
    val changes by LocalStore.changes.collectAsStateWithLifecycle()
    var kind by remember { mutableStateOf(initialKind) }
    var entries by remember { mutableStateOf<List<LocalEntry>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<LocalEntry?>(null) }
    var creating by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<LocalEntry?>(null) }
    var notifications by remember { mutableStateOf(scheduler.notificationsAllowed()) }
    var exact by remember { mutableStateOf(scheduler.exactAllowed()) }
    val snackbar = remember { SnackbarHostState() }
    val deletedMessage = stringResource(R.string.local_deleted)
    val undoLabel = stringResource(R.string.local_undo)
    val storageError = stringResource(R.string.local_storage_error)
    val scheduleFailed = stringResource(R.string.local_schedule_failed)
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        notifications = scheduler.notificationsAllowed()
        scope.launch(Dispatchers.IO) { scheduler.replan() }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        notifications = scheduler.notificationsAllowed(); exact = scheduler.exactAllowed()
        scope.launch(Dispatchers.IO) { scheduler.replan() }
    }
    LaunchedEffect(changes, kind) {
        loaded = false
        entries = withContext(Dispatchers.IO) { store.all(kind) }
        loaded = true
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)), containerColor = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.local_library), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                if (kind != EntryKind.TIMER) IconButton(onClick = { editing = null; creating = true }) { Icon(Icons.Outlined.Add, stringResource(R.string.local_add)) }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(EntryKind.REMINDER to R.string.local_reminders, EntryKind.TIMER to R.string.local_timers, EntryKind.NOTE to R.string.local_notes, EntryKind.LIST_ITEM to R.string.local_lists).forEach { (k, label) ->
                    FilterChip(selected = kind == k, onClick = { kind = k }, label = { Text(stringResource(label)) })
                }
            }
            if (kind in setOf(EntryKind.REMINDER, EntryKind.TIMER)) {
                if (!notifications) {
                    Text(stringResource(R.string.local_notifications_blocked), style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = {
                        if (Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        else runCatching { context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)) }
                    }) { Text(stringResource(R.string.local_allow_notifications)) }
                }
                if (!exact && Build.VERSION.SDK_INT >= 31) {
                    Text(stringResource(R.string.local_exact_info), style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { runCatching { context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))) } }) { Text(stringResource(R.string.local_allow_exact)) }
                }
            }
            if (kind == EntryKind.TIMER) Text(stringResource(R.string.local_timer_hint), style = MaterialTheme.typography.bodySmall)
            LazyColumn(Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 420.dp), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
                if (loaded && entries.isEmpty()) item { Text(stringResource(R.string.local_empty), Modifier.padding(vertical = 24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                items(entries, key = { it.id }) { entry ->
                    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(entry.title, style = MaterialTheme.typography.bodyLarge)
                                val whenText = entry.dueAt?.let { Instant.ofEpochMilli(it).atZone(ZoneId.of(entry.zone)).format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)) }
                                val repeat = when(entry.repeat) { "daily" -> stringResource(R.string.local_repeat_daily); "weekly" -> stringResource(R.string.local_repeat_weekly); "weekdays" -> stringResource(R.string.local_repeat_weekdays); else -> "" }
                                val detail = listOfNotNull(entry.collection.takeIf { it.isNotBlank() }, whenText, repeat.takeIf { it.isNotBlank() }, if (!entry.pending) stringResource(R.string.local_done) else null)
                                if (detail.isNotEmpty()) Text(detail.joinToString(" · "), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (entry.kind != EntryKind.TIMER) IconButton(onClick = { editing = entry; creating = true }) { Icon(Icons.Outlined.Edit, stringResource(R.string.local_edit)) }
                            IconButton(onClick = { deleting = entry }) { Icon(Icons.Outlined.DeleteOutline, stringResource(R.string.local_delete)) }
                        }
                    }
                }
            }
            SnackbarHost(snackbar)
        }
    }
    if (creating) LocalEntryEditor(editing, kind, onDismiss = { creating = false }) { entry ->
        scope.launch {
            try {
                val scheduled = withContext(Dispatchers.IO) {
                    editing?.let(scheduler::cancel)
                    store.put(entry)
                    entry.dueAt == null || scheduler.schedule(entry)
                }
                creating = false
                if (!scheduled) snackbar.showSnackbar(scheduleFailed)
            } catch (_: RuntimeException) { snackbar.showSnackbar(storageError) }
        }
    }
    deleting?.let { entry ->
        AlertDialog(onDismissRequest = { deleting = null }, title = { Text(stringResource(R.string.local_delete)) }, text = { Text(stringResource(R.string.local_delete_question, entry.title)) },
            confirmButton = { TextButton(onClick = {
                deleting = null
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) { scheduler.cancel(entry); store.delete(entry.id) }
                        if (snackbar.showSnackbar(deletedMessage, undoLabel) == SnackbarResult.ActionPerformed) withContext(Dispatchers.IO) {
                            store.put(entry); if (entry.pending && entry.dueAt != null) scheduler.schedule(entry)
                        }
                    } catch (_: RuntimeException) { snackbar.showSnackbar(storageError) }
                }
            }) { Text(stringResource(R.string.local_delete)) } }, dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.local_cancel)) } })
    }
}

@Composable
private fun LocalEntryEditor(entry: LocalEntry?, kind: EntryKind, onDismiss: () -> Unit, onSave: (LocalEntry) -> Unit) {
    var title by remember { mutableStateOf(entry?.title.orEmpty()) }
    var collection by remember { mutableStateOf(entry?.collection.orEmpty()) }
    var whenText by remember { mutableStateOf(entry?.dueAt?.let {
        Instant.ofEpochMilli(it).atZone(ZoneId.of(entry.zone)).format(DateTimeFormatter.ofPattern("dd.MM.yyyy 'um' HH:mm")) + when(entry.repeat) { "daily" -> " täglich"; "weekdays" -> " werktags"; "weekly" -> " wöchentlich"; else -> "" }
    }.orEmpty()) }
    var error by remember { mutableStateOf<Int?>(null) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(if (entry == null) R.string.local_add else R.string.local_edit)) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(title, { if (it.length <= 500) title = it }, label = { Text(stringResource(R.string.local_title)) }, maxLines = 4, modifier = Modifier.fillMaxWidth())
            if (kind == EntryKind.REMINDER) OutlinedTextField(whenText, { whenText = it.take(120) }, label = { Text(stringResource(R.string.local_when)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            if (kind == EntryKind.LIST_ITEM) OutlinedTextField(collection, { collection = it.take(100) }, label = { Text(stringResource(R.string.local_collection)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
        } },
        confirmButton = { TextButton(onClick = {
            val parsed = if (kind == EntryKind.REMINDER) ReminderTime.parse(whenText) else null
            when {
                title.isBlank() || (kind == EntryKind.LIST_ITEM && collection.isBlank()) -> error = R.string.local_required
                kind == EntryKind.REMINDER && parsed == null -> error = R.string.local_invalid_time
                else -> onSave((entry ?: LocalEntry(kind = kind, title = title.trim())).copy(title = title.trim(), collection = LocalCommands.collectionName(collection), dueAt = parsed?.at, repeat = parsed?.repeat.orEmpty(), pending = true, zone = ZoneId.systemDefault().id, atTime = parsed?.at?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalTime().toString() }.orEmpty()))
            }
        }) { Text(stringResource(R.string.local_save)) } }, dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.local_cancel)) } })
}
