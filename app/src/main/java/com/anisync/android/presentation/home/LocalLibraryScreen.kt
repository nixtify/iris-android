@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.anisync.android.presentation.home

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.snap
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.unit.Dp
import com.anisync.android.presentation.util.AppMotion
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.iris.local.EntryKind
import app.iris.local.LocalEntry
import app.iris.local.LocalStore
import app.iris.local.ReminderScheduler
import app.iris.local.RingAccess
import app.iris.local.RingObstacle
import com.anisync.android.R
import com.anisync.android.presentation.components.orion.OrionAccent
import com.anisync.android.presentation.components.orion.OrionPageHero
import com.anisync.android.presentation.components.orion.orionBleed
import com.anisync.android.presentation.home.cards.entryIcon
import com.anisync.android.presentation.util.LocalAppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The two libraries, each with its two tabs. Grouping is presentation only; the entries share one store. */
enum class LibrarySection(val kinds: List<EntryKind>, val title: Int) {
    PLANS(listOf(EntryKind.REMINDER, EntryKind.TIMER), R.string.library_plans),
    NOTES(listOf(EntryKind.LIST_ITEM, EntryKind.NOTE), R.string.library_notes);

    companion object { fun forKind(kind: EntryKind) = entries.first { kind in it.kinds } }
}

internal fun kindLabel(kind: EntryKind): Int = when (kind) {
    EntryKind.REMINDER -> R.string.local_reminders
    EntryKind.TIMER -> R.string.local_timers
    EntryKind.NOTE -> R.string.local_notes
    EntryKind.LIST_ITEM -> R.string.local_lists
}

private fun newLabel(kind: EntryKind): Int = when (kind) {
    EntryKind.REMINDER -> R.string.local_new_reminder
    EntryKind.TIMER -> R.string.timer_new
    EntryKind.NOTE -> R.string.local_new_note
    EntryKind.LIST_ITEM -> R.string.list_add_items
}

/** The editor that is open: for a new entry of [kind] ([entry] null) or an existing one. [list] presets the list name. */
internal data class Editing(val kind: EntryKind, val entry: LocalEntry? = null, val list: String = "")

/**
 * What the pages show and what can be done to it. Everything is read once and again whenever the store changes, so a
 * tab switch never empties the page, and voice, notification and conversation cards stay in step with this screen.
 */
@Stable
internal class LibraryModel(
    private val store: LocalStore,
    private val scheduler: ReminderScheduler,
    private val scope: CoroutineScope,
    val snackbar: SnackbarHostState,
    private val messages: Messages,
) {
    class Messages(val deleted: String, val undo: String, val storageError: String, val scheduleFailed: String)

    var entries by mutableStateOf<List<LocalEntry>>(emptyList())
        private set
    var loaded by mutableStateOf(false)
        private set

    /** Raised when a delete failed, so a row that already slid away is composed afresh and comes back. */
    var generation by mutableIntStateOf(0)
        private set

    /** List names, the fullest first. */
    val lists: List<String> by derivedStateOf {
        of(EntryKind.LIST_ITEM).groupingBy { it.collection }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
    }

    fun of(kind: EntryKind): List<LocalEntry> = entries.filter { it.kind == kind }

    suspend fun reload() {
        val read = withContext(Dispatchers.IO) { runCatching { store.all() }.getOrNull() }
        if (read != null) entries = read
        loaded = true
    }

    fun replan() { scope.launch(Dispatchers.IO) { runCatching { scheduler.replan() } } }

    /** Runs [work] off the main thread; a storage failure is said once at the bottom instead of crashing the page. */
    private fun change(onFailure: () -> Unit = {}, work: suspend () -> Unit) {
        scope.launch {
            try { work() } catch (_: RuntimeException) { onFailure(); snackbar.showSnackbar(messages.storageError) }
        }
    }

    fun save(entry: LocalEntry, previous: LocalEntry?, done: () -> Unit) = change {
        val scheduled = withContext(Dispatchers.IO) {
            previous?.let(scheduler::cancel)
            store.put(entry)
            entry.dueAt == null || scheduler.schedule(entry)
        }
        done()
        if (!scheduled) snackbar.showSnackbar(messages.scheduleFailed)
    }

    fun saveAll(batch: List<LocalEntry>, done: () -> Unit) = change {
        withContext(Dispatchers.IO) { store.putAll(batch) }
        done()
    }

    fun delete(entry: LocalEntry) = change(onFailure = { generation++ }) {
        withContext(Dispatchers.IO) { scheduler.cancel(entry); store.delete(entry.id) }
        // A stopped timer is not brought back: its time has moved on.
        if (entry.kind == EntryKind.TIMER) return@change
        snackbar.currentSnackbarData?.dismiss()
        if (snackbar.showSnackbar(messages.deleted, messages.undo, duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) {
            withContext(Dispatchers.IO) { store.put(entry); if (entry.pending && entry.dueAt != null) scheduler.schedule(entry) }
        }
    }

    fun toggle(entry: LocalEntry) = change { withContext(Dispatchers.IO) { store.put(entry.copy(pending = !entry.pending)) } }

    fun clearDone(list: String) = change {
        withContext(Dispatchers.IO) { of(EntryKind.LIST_ITEM).filter { it.collection == list && !it.pending }.forEach { store.delete(it.id) } }
    }

    fun startTimer(minutes: Int) {
        scope.launch {
            val started = withContext(Dispatchers.IO) { runCatching { scheduler.startTimer(minutes * 60L, "Timer") }.isSuccess }
            if (!started) snackbar.showSnackbar(messages.scheduleFailed)
        }
    }
}

/**
 * Iris' own reminders and timers, or lists and notes: a full page with two tabs. The add button and a tap on an entry
 * open the editor in place of the list. Swiping an entry to the left deletes it; the bar at the bottom takes it back.
 */
@Composable
fun LocalLibraryScreen(initialKind: EntryKind = EntryKind.REMINDER, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val motion by LocalAppSettings.current.bouncyAnimations.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val messages = LibraryModel.Messages(
        stringResource(R.string.local_deleted), stringResource(R.string.local_undo),
        stringResource(R.string.local_storage_error), stringResource(R.string.local_schedule_failed),
    )
    val scheduler = remember { ReminderScheduler(context) }
    val model = remember { LibraryModel(LocalStore(context), scheduler, scope, snackbar, messages) }
    val changes by LocalStore.changes.collectAsStateWithLifecycle()
    LaunchedEffect(changes) { model.reload() }

    val section = remember(initialKind) { LibrarySection.forKind(initialKind) }
    var kind by rememberSaveable(initialKind) { mutableStateOf(initialKind) }
    var editing by remember { mutableStateOf<Editing?>(null) }
    // The list that was written to last: the next new entry starts there.
    var activeList by rememberSaveable { mutableStateOf("") }
    // One scroll position per tab, kept while the other tab or the editor is in front.
    val scroll = section.kinds.associateWith { rememberLazyListState() }

    var notifications by remember { mutableStateOf(scheduler.notificationsAllowed()) }
    var exact by remember { mutableStateOf(scheduler.exactAllowed()) }
    var ring by remember { mutableStateOf(scheduler.ringProblem()) }
    val access = remember { RingAccess(context) }
    var battery by remember { mutableStateOf(access.batteryRestricted()) }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        notifications = scheduler.notificationsAllowed(); model.replan()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        notifications = scheduler.notificationsAllowed(); exact = scheduler.exactAllowed(); ring = scheduler.ringProblem(); battery = access.batteryRestricted(); model.replan()
    }

    BackHandler(enabled = editing != null) { editing = null }

    // Measured once, here: an inset read inside a list item is lost when the list composes that item anew, which left the
    // back arrow inside the status bar after entries were deleted.
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val slide = AppMotion.rememberOffsetSpatialSpec()
    val fade = AppMotion.rememberEffectsSpec()
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("library-window")) {
        // The editor is a page of its own that comes in from the side and leaves the same way, like a settings page. The list
        // underneath keeps its layout, so nothing jumps when the editor opens.
        AnimatedContent(
            targetState = editing,
            transitionSpec = {
                val forward = targetState != null
                if (!motion) fadeIn(snap()) togetherWith fadeOut(snap())
                else (slideInHorizontally(slide) { if (forward) it / 4 else -it / 4 } + fadeIn(fade)) togetherWith
                    (slideOutHorizontally(slide) { if (forward) -it / 4 else it / 4 } + fadeOut(fade))
            },
            label = "library-page",
        ) { page ->
            if (page != null) EntryEditor(
                page = page,
                title = stringResource(if (page.entry != null) R.string.local_edit else newLabel(page.kind)),
                lists = model.lists, topInset = statusBar,
                onBack = { editing = null },
                onDelete = page.entry?.let { entry -> { editing = null; model.delete(entry) } },
                onSave = { entry -> model.save(entry, page.entry) { if (entry.kind == EntryKind.LIST_ITEM) activeList = entry.collection; editing = null } },
                onSaveAll = { batch -> model.saveAll(batch) { activeList = batch.first().collection; editing = null } },
            )
            else Box(Modifier.fillMaxSize()) {
                AnimatedContent(
                    targetState = kind,
                    transitionSpec = { fadeIn(if (motion) fade else snap()) togetherWith fadeOut(if (motion) fade else snap()) },
                    label = "library-tab",
                ) { shown ->
                    LibraryPage(
                        kind = shown, model = model, state = scroll.getValue(shown),
                        notice = planNotice(context, shown, notifications, exact, battery, ring, scheduler) { askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS) },
                        onEdit = { entry -> editing = Editing(entry.kind, entry, entry.collection) },
                        header = {
                            LibraryHero(shown, open = model.of(shown).count { it.pending }, topInset = statusBar, onBack = onDismiss)
                            KindTabs(section.kinds, shown, onSelect = { kind = it }, Modifier.padding(top = 4.dp, bottom = 12.dp))
                        },
                    )
                }
                ExtendedFloatingActionButton(
                    onClick = { editing = Editing(kind, list = activeList.ifBlank { model.lists.firstOrNull().orEmpty() }) },
                    icon = { Icon(Icons.Outlined.Add, null) },
                    text = { Text(stringResource(newLabel(kind)), maxLines = 1) },
                    expanded = !scroll.getValue(kind).canScrollBackward,
                    modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(16.dp).testTag("library-add"),
                )
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding())
    }
}

/** Accent and shape of each page's hero, from Orion's palette. */
internal fun heroLook(kind: EntryKind) = when (kind) {
    EntryKind.REMINDER -> OrionAccent.Orange to MaterialShapes.Sunny
    EntryKind.TIMER -> OrionAccent.Blue to MaterialShapes.Cookie9Sided
    EntryKind.LIST_ITEM -> OrionAccent.Green to MaterialShapes.Gem
    EntryKind.NOTE -> OrionAccent.Purple to MaterialShapes.Flower
}

/** The page's tinted opening: back, the turning shape with the kind's icon, its name in display type and how much is open. */
@Composable
private fun LibraryHero(kind: EntryKind, open: Int, topInset: Dp, onBack: () -> Unit) {
    val (accent, shape) = heroLook(kind)
    OrionPageHero(
        entryIcon(kind), stringResource(kindLabel(kind)), pluralStringResource(R.plurals.library_entry_count, open, open), accent, shape,
        Modifier.orionBleed(16.dp), topInset = topInset,
    ) {
        IconButton(onClick = onBack, Modifier.padding(start = 8.dp, top = 4.dp)) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.local_back)) }
    }
}

/** The two tabs as one connected pair of toggle buttons: equal widths, one line each, nothing that changes size. */
@Composable
private fun KindTabs(kinds: List<EntryKind>, selected: EntryKind, onSelect: (EntryKind) -> Unit, modifier: Modifier = Modifier) {
    // Large type on a narrow phone: the label needs the room the icon would take.
    val roomy = LocalConfiguration.current.screenWidthDp >= 360 * LocalDensity.current.fontScale
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        kinds.forEachIndexed { index, kind ->
            ToggleButton(
                checked = kind == selected,
                onCheckedChange = { onSelect(kind) },
                modifier = Modifier.weight(1f).heightIn(min = 52.dp).semantics { role = Role.Tab }.testTag("library-tab-${kind.name}"),
                shapes = if (index == 0) ButtonGroupDefaults.connectedLeadingButtonShapes() else ButtonGroupDefaults.connectedTrailingButtonShapes(),
                contentPadding = PaddingValues(horizontal = 12.dp),
            ) {
                if (roomy) { Icon(entryIcon(kind), null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
                Text(
                    stringResource(kindLabel(kind)), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = MaterialTheme.typography.titleSmall.fontSize),
                )
            }
        }
    }
}

/** What keeps reminders and timers from arriving on time, with the one tap that fixes it. Null: nothing is in the way. */
internal class PlanNotice(val urgent: Boolean, val title: Int, val text: Int, val fix: () -> Unit)

private fun planNotice(context: Context, kind: EntryKind, notifications: Boolean, exact: Boolean, battery: Boolean, ring: app.iris.local.ReminderScheduler.RingProblem?, scheduler: app.iris.local.ReminderScheduler, ask: () -> Unit): PlanNotice? = when {
    kind != EntryKind.REMINDER && kind != EntryKind.TIMER -> null
    !notifications -> PlanNotice(true, R.string.library_notifications, R.string.local_notifications_blocked) {
        // Android only shows its own question while it may still be asked; afterwards the app's settings are the way.
        val askable = Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (askable) ask()
        else runCatching { context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)) }
    }
    // While it is restricted, Android may hold back what is due until Iris is opened.
    battery -> PlanNotice(true, R.string.library_battery, R.string.ring_reason_battery) {
        runCatching { context.startActivity(RingAccess(context).settings(RingObstacle.BATTERY, setOf(kind))) }
    }
    !exact -> PlanNotice(false, R.string.setup_exact, R.string.local_exact_info) {
        runCatching { context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))) }
    }
    // The timer channel was changed in the system settings: say so, and open exactly that page. No promise about Do Not Disturb.
    kind == EntryKind.TIMER && ring != null -> PlanNotice(false, R.string.local_ring_title, when (ring) {
        app.iris.local.ReminderScheduler.RingProblem.SILENT -> R.string.local_ring_silent
        app.iris.local.ReminderScheduler.RingProblem.NOT_ALARM -> R.string.local_ring_not_alarm
        app.iris.local.ReminderScheduler.RingProblem.LOW_IMPORTANCE -> R.string.local_ring_low
    }) { runCatching { context.startActivity(scheduler.ringSettings()) } }
    else -> null
}
