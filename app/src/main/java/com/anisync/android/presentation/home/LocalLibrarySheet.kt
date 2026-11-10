package com.anisync.android.presentation.home

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AlarmOff
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.iris.local.EntryKind
import app.iris.local.LocalCommands
import app.iris.local.LocalEntry
import app.iris.local.LocalFormat
import app.iris.local.LocalStore
import app.iris.local.ReminderScheduler
import com.anisync.android.R
import com.anisync.android.presentation.components.AppModalBottomSheet as ModalBottomSheet
import com.anisync.android.presentation.components.SegmentedTabGroup
import com.anisync.android.presentation.home.cards.entryIcon
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Iris' own reminders, timers, notes and lists in one sheet. The list and the editor are two pages of the same
 * sheet, so nothing is stacked on top of it. Deleting is immediate and can be undone from the bar at the bottom.
 */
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
    var lists by remember { mutableStateOf<List<String>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    /** Null: the list is shown. Otherwise the editor, for a new entry ([Editing.entry] null) or an existing one. */
    var editing by remember { mutableStateOf<Editing?>(null) }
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
        val (found, names) = withContext(Dispatchers.IO) { runCatching { store.all(kind) to store.collections() }.getOrDefault(emptyList<LocalEntry>() to emptyList()) }
        entries = found; lists = names; loaded = true
    }

    fun save(entry: LocalEntry, previous: LocalEntry?) {
        scope.launch {
            try {
                val scheduled = withContext(Dispatchers.IO) {
                    previous?.let(scheduler::cancel)
                    store.put(entry)
                    entry.dueAt == null || scheduler.schedule(entry)
                }
                editing = null
                if (!scheduled) snackbar.showSnackbar(scheduleFailed)
            } catch (_: RuntimeException) { snackbar.showSnackbar(storageError) }
        }
    }
    fun delete(entry: LocalEntry) {
        scope.launch {
            try {
                withContext(Dispatchers.IO) { scheduler.cancel(entry); store.delete(entry.id) }
                // A stopped timer is not brought back: its time has moved on.
                if (entry.kind == EntryKind.TIMER) return@launch
                snackbar.currentSnackbarData?.dismiss()
                if (snackbar.showSnackbar(deletedMessage, undoLabel, duration = androidx.compose.material3.SnackbarDuration.Short) == SnackbarResult.ActionPerformed) withContext(Dispatchers.IO) {
                    store.put(entry); if (entry.pending && entry.dueAt != null) scheduler.schedule(entry)
                }
            } catch (_: RuntimeException) { snackbar.showSnackbar(storageError) }
        }
    }
    fun toggle(entry: LocalEntry) {
        scope.launch { try { withContext(Dispatchers.IO) { store.put(entry.copy(pending = !entry.pending)) } } catch (_: RuntimeException) { snackbar.showSnackbar(storageError) } }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Box(Modifier.fillMaxWidth().navigationBarsPadding()) {
            AnimatedContent(targetState = editing, transitionSpec = { fadeIn() togetherWith fadeOut() }, contentKey = { it != null }, label = "entries-page") { page ->
                if (page != null) {
                    BackHandler { editing = null }
                    EntryEditor(page, lists, onBack = { editing = null }, onSave = { save(it, page.entry) })
                } else Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(Modifier.padding(start = 24.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.local_library), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        if (kind != EntryKind.TIMER) FilledTonalButton(onClick = { editing = Editing(kind, null, entries.lastOrNull { it.kind == EntryKind.LIST_ITEM }?.collection.orEmpty()) }, contentPadding = PaddingValues(start = 12.dp, end = 16.dp)) {
                            Icon(Icons.Outlined.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.local_add))
                        }
                    }
                    SegmentedTabGroup(
                        options = listOf(EntryKind.REMINDER, EntryKind.TIMER, EntryKind.NOTE, EntryKind.LIST_ITEM),
                        selected = kind,
                        onSelect = { loaded = false; entries = emptyList(); kind = it },
                        label = { stringResource(when (it) { EntryKind.REMINDER -> R.string.local_reminders; EntryKind.TIMER -> R.string.local_timers; EntryKind.NOTE -> R.string.local_notes; EntryKind.LIST_ITEM -> R.string.local_lists }) },
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                    if (kind == EntryKind.REMINDER || kind == EntryKind.TIMER) {
                        if (!notifications) Notice(Icons.Outlined.NotificationsOff, stringResource(R.string.local_notifications_blocked), stringResource(R.string.local_allow_notifications), urgent = true) {
                            if (Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                            else runCatching { context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)) }
                        }
                        else if (!exact && Build.VERSION.SDK_INT >= 31) Notice(Icons.Outlined.AlarmOff, stringResource(R.string.local_exact_info), stringResource(R.string.local_allow_exact), urgent = false) {
                            runCatching { context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))) }
                        }
                    }
                    LazyColumn(
                        Modifier.fillMaxWidth().heightIn(min = 220.dp, max = 460.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 72.dp),
                    ) {
                        when (kind) {
                            EntryKind.LIST_ITEM -> entries.groupBy { it.collection }.forEach { (name, group) ->
                                item(key = "list:$name") {
                                    val ticked = group.filter { !it.pending }
                                    SectionHeader(name, "${group.count { it.pending }}", if (ticked.isEmpty()) null else stringResource(R.string.local_clear_done)) {
                                        scope.launch { try { withContext(Dispatchers.IO) { ticked.forEach { store.delete(it.id) } } } catch (_: RuntimeException) { snackbar.showSnackbar(storageError) } }
                                    }
                                }
                                items(group.sortedBy { !it.pending }, key = { it.id }) { entry -> EntryRow(entry, Modifier.animateItem(), onOpen = { editing = Editing(kind, entry, entry.collection) }, onDelete = { delete(entry) }, onToggle = { toggle(entry) }) }
                            }
                            EntryKind.REMINDER -> {
                                val open = entries.filter { it.pending }; val done = entries.filter { !it.pending }.sortedByDescending { it.dueAt }
                                if (open.isNotEmpty() && done.isNotEmpty()) item(key = "open") { SectionHeader(stringResource(R.string.local_upcoming), "${open.size}", null) {} }
                                items(open, key = { it.id }) { entry -> EntryRow(entry, Modifier.animateItem(), onOpen = { editing = Editing(kind, entry, "") }, onDelete = { delete(entry) }, onToggle = null) }
                                if (done.isNotEmpty()) item(key = "done") { SectionHeader(stringResource(R.string.local_done), "${done.size}", null) {} }
                                items(done, key = { it.id }) { entry -> EntryRow(entry, Modifier.animateItem(), onOpen = { editing = Editing(kind, entry, "") }, onDelete = { delete(entry) }, onToggle = null) }
                            }
                            EntryKind.TIMER -> {
                                item(key = "quick") {
                                    // A timer in one tap; any other length is said or typed in the conversation.
                                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(1, 3, 5, 10, 15, 30, 60).forEach { minutes ->
                                            androidx.compose.material3.AssistChip(
                                                onClick = { scope.launch(Dispatchers.IO) { runCatching { scheduler.startTimer(minutes * 60L, "Timer") } } },
                                                label = { Text(stringResource(R.string.local_timer_minutes, minutes)) },
                                                leadingIcon = { Icon(Icons.Outlined.Add, null, Modifier.size(18.dp)) },
                                            )
                                        }
                                    }
                                }
                                items(entries.sortedBy { !it.pending }, key = { it.id }) { entry ->
                                    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.animateItem().fillMaxWidth()) {
                                        com.anisync.android.presentation.home.cards.TimerPanel(entry, showTitle = !entry.title.equals("Timer", true), modifier = Modifier.padding(start = 18.dp, end = 12.dp, top = 14.dp, bottom = 12.dp))
                                    }
                                }
                            }
                            EntryKind.NOTE -> items(entries, key = { it.id }) { entry -> EntryRow(entry, Modifier.animateItem(), onOpen = { editing = Editing(kind, entry, "") }, onDelete = { delete(entry) }, onToggle = null) }
                        }
                        if (loaded && entries.isEmpty()) item(key = "empty") { EmptyState(kind) }
                    }
                }
            }
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp))
        }
    }
}

private data class Editing(val kind: EntryKind, val entry: LocalEntry?, val list: String)

/** A hint above the list that something keeps reminders from arriving, with the one button that fixes it. */
@Composable
private fun Notice(icon: ImageVector, text: String, action: String, urgent: Boolean, onAction: () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = if (urgent) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (urgent) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
    ) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, null, Modifier.size(22.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = onAction) { Text(action, color = if (urgent) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold) }
        }
    }
}

@Composable
private fun SectionHeader(title: String, count: String, action: String?, onAction: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp).heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        Spacer(Modifier.width(8.dp))
        Text(count, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.weight(1f))
        if (action != null) TextButton(onClick = onAction) { Text(action) }
    }
}

@Composable
private fun EmptyState(kind: EntryKind) {
    Column(Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh, contentColor = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(64.dp)) {
            Box(contentAlignment = Alignment.Center) { Icon(entryIcon(kind), null, Modifier.size(30.dp)) }
        }
        Text(stringResource(when (kind) { EntryKind.REMINDER -> R.string.local_empty_reminders; EntryKind.TIMER -> R.string.local_empty_timers; EntryKind.NOTE -> R.string.local_empty_notes; EntryKind.LIST_ITEM -> R.string.local_empty_lists }),
            style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(stringResource(when (kind) { EntryKind.REMINDER -> R.string.local_hint_reminders; EntryKind.TIMER -> R.string.local_hint_timers; EntryKind.NOTE -> R.string.local_hint_notes; EntryKind.LIST_ITEM -> R.string.local_hint_lists }),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp))
    }
}

/** One entry. A list entry has its tick box in front; a timer shows the time left and a stop button; a tap on the others opens the editor. */
@Composable
private fun EntryRow(entry: LocalEntry, modifier: Modifier, onOpen: (() -> Unit)?, onDelete: () -> Unit, onToggle: (() -> Unit)?) {
    val locale = LocalConfiguration.current.locales[0]
    val de = locale.language == "de"
    val faded = !entry.pending
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer, modifier = modifier.fillMaxWidth()) {
        Row(
            Modifier.then(if (onOpen != null) Modifier.clickable(onClick = onOpen) else Modifier).padding(start = if (onToggle != null) 4.dp else 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp).heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onToggle != null) Checkbox(checked = !entry.pending, onCheckedChange = { onToggle() })
            else if (entry.kind != EntryKind.NOTE) { Icon(entryIcon(entry.kind), null, Modifier.size(22.dp), tint = if (faded) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary); Spacer(Modifier.width(14.dp)) }
            Column(Modifier.weight(1f).padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (entry.kind == EntryKind.TIMER && entry.pending && entry.dueAt != null) {
                    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
                    LaunchedEffect(entry.dueAt) { while (now < entry.dueAt) { delay(250); now = System.currentTimeMillis() } }
                    Text(LocalFormat.clock((entry.dueAt - now + 999).coerceAtLeast(0) / 1000), style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"), fontWeight = FontWeight.SemiBold)
                    Text(entry.title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                } else {
                    Text(
                        entry.title,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = if (entry.kind == EntryKind.NOTE) 6 else 3, overflow = TextOverflow.Ellipsis,
                        color = if (faded) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        textDecoration = if (faded && entry.kind == EntryKind.LIST_ITEM) TextDecoration.LineThrough else null,
                    )
                    val detail = listOfNotNull(
                        if (entry.kind == EntryKind.TIMER) stringResource(R.string.local_timer_ended) else entry.dueAt?.let { LocalFormat.whenLabel(it, entry.zone, locale) },
                        LocalFormat.repeatLabel(entry.repeat, de).takeIf { it.isNotEmpty() },
                    )
                    if (detail.isNotEmpty()) Text(detail.joinToString(" · "), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            IconButton(onClick = onDelete) {
                if (entry.kind == EntryKind.TIMER) Icon(Icons.Outlined.Stop, stringResource(R.string.local_timer_stop))
                else Icon(Icons.Outlined.DeleteOutline, stringResource(R.string.local_delete), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/**
 * The editor page. A reminder's time is chosen, not typed: today, tomorrow or a date from the calendar, the clock
 * time in two fields, and how often it repeats. A list entry names its list, with the existing lists one tap away.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EntryEditor(page: Editing, lists: List<String>, onBack: () -> Unit, onSave: (LocalEntry) -> Unit) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val entry = page.entry
    val kind = page.kind
    val zone = remember { ZoneId.systemDefault() }
    // An existing reminder opens with its own time; a new one with the next full hour.
    val initial = remember { entry?.dueAt?.let { Instant.ofEpochMilli(it).atZone(zone) } ?: java.time.ZonedDateTime.now(zone).plusHours(1).withMinute(0).withSecond(0).withNano(0) }
    var title by remember { mutableStateOf(entry?.title.orEmpty()) }
    val defaultList = stringResource(R.string.local_default_list)
    var collection by remember { mutableStateOf(entry?.collection ?: page.list.ifBlank { lists.firstOrNull() ?: defaultList }) }
    var date by remember { mutableStateOf(initial.toLocalDate().let { if (it.isBefore(LocalDate.now(zone))) LocalDate.now(zone) else it }) }
    val time = rememberTimePickerState(initialHour = initial.hour, initialMinute = initial.minute, is24Hour = DateFormat.is24HourFormat(context))
    var repeat by remember { mutableStateOf(entry?.repeat.orEmpty()) }
    var pickDate by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Int?>(null) }

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(Modifier.padding(start = 8.dp, end = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.local_back)) }
            Text(
                stringResource(if (entry != null) R.string.local_edit else when (kind) { EntryKind.NOTE -> R.string.local_new_note; EntryKind.LIST_ITEM -> R.string.local_new_item; else -> R.string.local_new_reminder }),
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
            )
        }
        OutlinedTextField(
            value = title, onValueChange = { if (it.length <= 500) { title = it; error = null } },
            label = { Text(stringResource(when (kind) { EntryKind.NOTE -> R.string.local_title_note; EntryKind.LIST_ITEM -> R.string.local_title_item; else -> R.string.local_title_reminder })) },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            minLines = if (kind == EntryKind.NOTE) 3 else 1, maxLines = if (kind == EntryKind.NOTE) 8 else 3,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
        )
        if (kind == EntryKind.LIST_ITEM) {
            OutlinedTextField(
                value = collection, onValueChange = { collection = it.take(100); error = null },
                label = { Text(stringResource(R.string.local_collection)) }, singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            )
            if (lists.size > 1 || lists.any { !it.equals(collection, true) }) ChipRow {
                lists.take(8).forEach { name -> FilterChip(selected = name.equals(collection, true), onClick = { collection = name }, label = { Text(name) }) }
            }
        }
        if (kind == EntryKind.REMINDER) {
            Label(stringResource(R.string.local_when))
            val today = LocalDate.now(zone)
            ChipRow {
                FilterChip(selected = date == today, onClick = { date = today; error = null }, label = { Text(stringResource(R.string.local_today)) })
                FilterChip(selected = date == today.plusDays(1), onClick = { date = today.plusDays(1); error = null }, label = { Text(stringResource(R.string.local_tomorrow)) })
                val other = date != today && date != today.plusDays(1)
                FilterChip(
                    selected = other, onClick = { pickDate = true },
                    label = { Text(if (other) date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)) else stringResource(R.string.local_pick_date)) },
                    leadingIcon = { Icon(Icons.Outlined.CalendarMonth, null, Modifier.size(18.dp)) },
                )
            }
            Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp), contentAlignment = Alignment.Center) { TimeInput(state = time) }
            Label(stringResource(R.string.local_repeat))
            ChipRow {
                listOf("" to R.string.local_repeat_once, "daily" to R.string.local_repeat_daily, "weekdays" to R.string.local_repeat_weekdays, "weekly" to R.string.local_repeat_weekly).forEach { (rule, label) ->
                    FilterChip(selected = repeat == rule, onClick = { repeat = rule; error = null }, label = { Text(stringResource(label)) })
                }
            }
        }
        error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 24.dp)) }
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text(stringResource(R.string.local_cancel)) }
            Button(onClick = {
                val text = title.trim()
                val list = LocalCommands.collectionName(collection)
                if (text.isEmpty() || (kind == EntryKind.LIST_ITEM && list.isEmpty())) { error = R.string.local_required; return@Button }
                val base = entry ?: LocalEntry(kind = kind, title = text)
                if (kind != EntryKind.REMINDER) { onSave(base.copy(title = text, collection = if (kind == EntryKind.LIST_ITEM) list else "")); return@Button }
                val local = date.atTime(LocalTime.of(time.hour, time.minute))
                // A clock time inside a clock change is not guessed.
                if (zone.rules.getValidOffsets(local).size != 1) { error = R.string.local_invalid_dst; return@Button }
                val at = local.atZone(zone).toInstant().toEpochMilli()
                var planned = base.copy(title = text, dueAt = at, repeat = repeat, pending = true, zone = zone.id, atTime = local.toLocalTime().toString())
                if (at <= System.currentTimeMillis()) {
                    // A repeating reminder simply starts with its next turn; a single one must lie ahead.
                    planned = planned.nextAfter(System.currentTimeMillis()) ?: run { error = R.string.local_invalid_time; return@Button }
                } else if (repeat == "weekdays" && local.dayOfWeek.value > 5) planned = planned.nextAfter(at) ?: planned
                onSave(planned)
            }) { Text(stringResource(R.string.local_save)) }
        }
        Spacer(Modifier.height(4.dp))
    }

    if (pickDate) {
        val startOfToday = remember { LocalDate.now(zone).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }
        val state = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = object : SelectableDates { override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= startOfToday },
        )
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = { TextButton(onClick = {
                state.selectedDateMillis?.let { date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate(); error = null }
                pickDate = false
            }) { Text(stringResource(R.string.local_ok)) } },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text(stringResource(R.string.local_cancel)) } },
        ) { DatePicker(state = state) }
    }
}

@Composable
private fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 24.dp))
}

@Composable
private fun ChipRow(content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { content() }
}
