@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.anisync.android.presentation.home

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBars
import com.anisync.android.presentation.util.AppMotion
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.iris.core.CoreWorkspace
import app.iris.core.CoreWorkspace.Access
import app.iris.lists.ItemEditor
import app.iris.lists.ListBook
import app.iris.lists.ListsModel
import app.iris.lists.ListsPage
import app.iris.lists.OpenedItem
import app.iris.local.EntryKind
import app.iris.local.LocalEntry
import app.iris.local.LocalStore
import app.iris.local.ReminderScheduler
import app.iris.local.RingAccess
import app.iris.local.RingFinding
import app.iris.local.RingObstacle
import app.iris.local.RingOutcome
import app.iris.notes.Note
import app.iris.notes.CoreShelf
import app.iris.notes.NotePage
import app.iris.notes.OpenNotes
import app.iris.notes.NotesActions
import app.iris.notes.NotesModel
import app.iris.notes.NotesView
import app.iris.ui.library.EditingSaver
import com.anisync.android.R
import com.anisync.android.presentation.components.orion.OrionAccent
import com.anisync.android.presentation.home.cards.ringReason
import app.iris.ui.header.FrontList
import app.iris.ui.library.LibraryFrame
import app.iris.ui.library.atStart
import app.iris.ui.library.rememberLibraryHeader
import app.iris.ui.list.rememberDayWords
import app.iris.ui.motion.IrisMotion
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The two libraries, each with its two tabs. */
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

/**
 * The editor that is open: for a new entry of [kind], or for the existing [entry], [note] or [item]. [list] is where a new item goes,
 * [folder] where a new note does. [key] tells this page from the next one for the same thing.
 */
internal data class Editing(val kind: EntryKind, val entry: LocalEntry? = null, val list: String = "", val note: Note? = null, val folder: String? = null, val item: OpenedItem? = null, val key: String = UUID.randomUUID().toString())

/** A sequence that would not be heard, to ask what is in its way. */
private val steppedRing = setOf(RingFinding(EntryKind.TIMER, RingOutcome.SILENT, steps = true))

/** No quick timer to compare the next tap with. */
private val NoStart = 0 to 0L

/**
 * What the pages of the reminders and the timers show and what can be done to it. Everything is read once and again whenever the store changes, so a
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
    /** [timerStarted] gets the minutes; [timerNotSet] is asked when it happens and says why. */
    class Messages(
        val deleted: String, val undo: String, val storageError: String, val scheduleFailed: String,
        val timerStarted: (Int) -> String, val timerNotSet: () -> String,
    )

    var entries by mutableStateOf<List<LocalEntry>>(emptyList())
        private set
    var loaded by mutableStateOf(false)
        private set

    /** Raised when a delete failed or was taken back, so a row that already slid away is composed afresh and comes back. */
    var generation by mutableIntStateOf(0)
        private set

    fun of(kind: EntryKind): List<LocalEntry> = entries.filter { it.kind == kind }

    suspend fun reload() {
        val read = withContext(Dispatchers.IO) { runCatching { store.all() }.getOrNull() }
        // The lists are measured on the main thread and must not change under it. In the app this is that thread already; where a
        // caller's coroutine goes on somewhere else, as in Compose's tests, a list came out shorter than it had just been counted.
        withContext(Dispatchers.Main.immediate) {
            if (read != null) entries = read
            loaded = true
        }
    }

    fun replan() { scope.launch(Dispatchers.IO) { runCatching { scheduler.replan() } } }

    /** Runs [work] off the main thread; a storage failure is said once at the bottom instead of crashing the page. */
    private fun change(onFailure: () -> Unit = {}, work: suspend () -> Unit) {
        scope.launch {
            try { work() } catch (_: RuntimeException) { onFailure(); snackbar.showSnackbar(messages.storageError) }
        }
    }

    /** The editor pages whose entry is on its way into the store or in it: a second tap on their save button stores nothing. */
    private val sent = HashSet<String>()

    fun save(page: Editing, entry: LocalEntry, done: () -> Unit) {
        if (sent.add(page.key)) change(onFailure = { sent.remove(page.key) }) { keep(entry, page.entry, done) }
    }

    private suspend fun keep(entry: LocalEntry, previous: LocalEntry?, done: () -> Unit) {
        val scheduled = withContext(Dispatchers.IO) {
            previous?.let(scheduler::cancel)
            store.put(entry)
            entry.dueAt == null || scheduler.schedule(entry)
        }
        done()
        if (!scheduled) snackbar.showSnackbar(messages.scheduleFailed)
    }

    fun delete(entry: LocalEntry) = change(onFailure = { generation++ }) {
        withContext(Dispatchers.IO) { scheduler.cancel(entry); store.delete(entry.id) }
        // A stopped timer is not brought back: its time has moved on.
        if (entry.kind == EntryKind.TIMER) return@change
        snackbar.currentSnackbarData?.dismiss()
        if (snackbar.showSnackbar(messages.deleted, messages.undo, duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) {
            withContext(Dispatchers.IO) { store.put(entry); if (entry.pending && entry.dueAt != null) scheduler.schedule(entry) }
            // when the page had not read the delete yet, nothing in its list changed, and only the row knows that it slid away
            generation++
        }
    }

    /** The last chip that was tapped, and when; [NoStart] once its timer was taken back or never came to be, so that the next tap counts. */
    private var lastStart = NoStart

    /** A quick timer. The bar at the bottom says it runs and stops exactly this one again, or says why there is none. */
    fun startTimer(minutes: Int) {
        val now = SystemClock.elapsedRealtime()
        // A double tap means one timer.
        if (minutes == lastStart.first && now - lastStart.second < 1000) return
        lastStart = minutes to now
        change {
            val timer = withContext(Dispatchers.IO) { scheduler.startHeard(minutes * 60L, "Timer") }
            snackbar.currentSnackbarData?.dismiss()
            if (timer == null) {
                lastStart = NoStart
                snackbar.showSnackbar(messages.timerNotSet(), duration = SnackbarDuration.Long)
            } else if (snackbar.showSnackbar(messages.timerStarted(minutes), messages.undo, duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) {
                lastStart = NoStart
                withContext(Dispatchers.IO) { scheduler.done(timer.id) }
            }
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
    val moves = IrisMotion.level.moves
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val resources = LocalResources.current
    val access = remember { RingAccess(context) }
    val messages = LibraryModel.Messages(
        stringResource(R.string.local_deleted), stringResource(R.string.local_undo),
        stringResource(R.string.local_storage_error), stringResource(R.string.local_schedule_failed),
        timerStarted = { resources.getQuantityString(R.plurals.timer_started, it, it) },
        timerNotSet = {
            val refused = access.notificationsAllowed(EntryKind.TIMER)
            val obstacle = access.obstacle(setOf(RingFinding(EntryKind.TIMER, RingOutcome.NOT_SET, refused)))
            resources.getString(R.string.ring_timer_not_set) + " " + resources.getString(ringReason(obstacle, timer = true, access))
        },
    )
    val scheduler = remember { ReminderScheduler(context) }
    val model = remember { LibraryModel(LocalStore(context), scheduler, scope, snackbar, messages) }
    val changes by LocalStore.changes.collectAsStateWithLifecycle()
    LaunchedEffect(changes) { model.reload() }
    // Both outlive a turn of the phone, and end with the menu.
    val browser = viewModel { NotesModel(CoreShelf(context.applicationContext)) }.browser
    val openNotes = viewModel { OpenNotes(CoreShelf(context.applicationContext)) }
    val lists = remember {
        ListsModel(ListBook(context), scope, snackbar, ListsModel.Words(
            messages.deleted, resources.getString(R.string.list_deleted), messages.undo, resources.getString(R.string.notes_undo_late), resources.getString(R.string.notes_gone), messages.storageError,
        ))
    }
    val coreChanges by CoreWorkspace.changes.collectAsStateWithLifecycle()
    // Also on every return: what kept the old notes and lists from moving may be over.
    var returns by remember { mutableIntStateOf(0) }

    val section = remember(initialKind) { LibrarySection.forKind(initialKind) }
    var kind by rememberSaveable(initialKind) { mutableStateOf(initialKind) }
    var editing by rememberSaveable(stateSaver = EditingSaver) { mutableStateOf<Editing?>(null) }
    // The list that was written to last: the next new entry starts there.
    var activeList by rememberSaveable { mutableStateOf("") }
    // How much of the editor's lower edge its save button takes, in pixels.
    var saveArea by remember { mutableIntStateOf(0) }
    // One scroll position per tab, kept while the other tab or the editor is in front.
    val scroll = section.kinds.associateWith { rememberLazyListState() }

    var notifications by remember { mutableStateOf(scheduler.notificationsAllowed()) }
    var exact by remember { mutableStateOf(scheduler.exactAllowed()) }
    var ring by remember { mutableStateOf(scheduler.ringProblem()) }
    var battery by remember { mutableStateOf(access.batteryRestricted()) }
    // What a sequence sounds with between its steps. Nobody needs it as long as there is none.
    var steps by remember { mutableStateOf(access.obstacle(steppedRing)) }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        notifications = scheduler.notificationsAllowed(); model.replan()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        notifications = scheduler.notificationsAllowed(); exact = scheduler.exactAllowed(); ring = scheduler.ringProblem(); battery = access.batteryRestricted(); steps = access.obstacle(steppedRing); model.replan(); returns++
    }

    var folder by rememberSaveable { mutableStateOf<String?>(null) }
    val days = rememberDayWords(returns)
    val notes = if (EntryKind.NOTE !in section.kinds) null else remember(browser, days) {
        NotesView(browser, NotesActions(onDismiss, onNote = { browser.changes.read(it) }, onNewNote = { editing = Editing(EntryKind.NOTE, folder = it) }), days, ZoneId.systemDefault())
    }
    if (notes != null) {
        LaunchedEffect(coreChanges, returns) { if (browser.folder == null) browser.open(folder) else browser.reload() }
        browser.folder?.let { LaunchedEffect(it.at.id) { folder = it.at.id } }
        // it may have taken a while, and something else may be in front by now
        LaunchedEffect(browser.changes.opened) { browser.changes.takeOpened()?.let { if (editing == null && kind == EntryKind.NOTE) editing = Editing(EntryKind.NOTE, note = it) } }
    }
    if (EntryKind.LIST_ITEM in section.kinds) LaunchedEffect(coreChanges, returns) { lists.reload() }
    BackHandler(enabled = editing != null) { editing = null }

    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    fun list(of: EntryKind) = if (of == EntryKind.NOTE) browser.list(browser.folder?.at?.id) else scroll.getValue(of)
    val front = remember(initialKind) { FrontList { list(kind) } }
    val header = rememberLibraryHeader(front, statusBar, selecting = kind == EntryKind.NOTE && browser.selected != null)
    val slide = AppMotion.rememberOffsetSpatialSpec()
    val fade = AppMotion.rememberEffectsSpec()
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("library-window")) {
        // The editor is a page of its own that comes in from the side and leaves the same way, like a settings page. The list
        // underneath keeps its layout, so nothing jumps when the editor opens.
        AnimatedContent(
            targetState = editing,
            transitionSpec = {
                val forward = targetState != null
                if (!moves) fadeIn(fade) togetherWith fadeOut(fade)
                else (slideInHorizontally(slide) { if (forward) it / 4 else -it / 4 } + fadeIn(fade)) togetherWith
                    (slideOutHorizontally(slide) { if (forward) -it / 4 else it / 4 } + fadeOut(fade))
            },
            label = "library-page",
            // what a page has saved is found by this again, also when the page itself was written down without the text of its note
            contentKey = { it?.key },
        ) { page ->
            if (page?.kind == EntryKind.NOTE) NotePage(page, isOpen = page == editing, browser, openNotes, days, statusBar) { if (editing == page) editing = null }
            else if (page?.kind == EntryKind.LIST_ITEM) ItemEditor(page.item, page.list, lists, statusBar, onClose = { editing = null }, onSaved = { activeList = it; editing = null }, onFooter = { saveArea = it })
            else if (page != null) EntryEditor(
                page = page,
                title = stringResource(if (page.entry != null) R.string.local_edit else newLabel(page.kind)),
                topInset = statusBar,
                onBack = { editing = null },
                onDelete = page.entry?.let { entry -> { editing = null; model.delete(entry) } },
                onSave = { entry -> model.save(page, entry) { editing = null } },
                onFooter = { saveArea = it },
            )
            else Box(Modifier.fillMaxSize()) {
                LibraryFrame(
                    kinds = section.kinds, kind = kind, open = { of -> if (of == EntryKind.LIST_ITEM) lists.open else model.of(of).count { it.pending } }, notes = notes, header = header, statusBar = statusBar, onBack = onDismiss,
                    onKind = { next ->
                        // Never an open header above a list that has been scrolled; above the start of one it stays as it is.
                        if (!list(next).atStart) header.collapse()
                        browser.endSelection()
                        kind = next
                    },
                ) { shown, top ->
                    if (shown == EntryKind.LIST_ITEM) ListsPage(lists, scroll.getValue(shown), top) { editing = Editing(shown, item = it) }
                    else LibraryPage(
                        kind = shown, model = model, state = scroll.getValue(shown), topPadding = top,
                        notice = planNotice(context, shown, notifications, exact, battery, ring, scheduler, steps.takeIf { model.of(EntryKind.TIMER).any { it.sequence != null } }) { askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS) },
                        onEdit = { entry -> editing = Editing(entry.kind, entry) },
                    )
                }
                if (kind != EntryKind.NOTE && (kind != EntryKind.LIST_ITEM || lists.access == Access.Full)) ExtendedFloatingActionButton(
                    onClick = { editing = Editing(kind, list = activeList) },
                    // The button takes its name for TalkBack from the icon: Material hides the text from it.
                    icon = { Icon(Icons.Outlined.Add, stringResource(newLabel(kind))) },
                    // "Einträge hinzufügen" in large type is wider than a small phone.
                    text = { Text(stringResource(newLabel(kind)), maxLines = 1, overflow = TextOverflow.Ellipsis, autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = LocalTextStyle.current.fontSize)) },
                    expanded = !scroll.getValue(kind).canScrollBackward,
                    modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(16.dp).testTag("library-add"),
                )
            }
        }
        // Above the add button, and in the editor above its save button: a tap there must not land on "Undo". Read while placing, so
        // that it is right in the first picture of the editor too.
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding().offset {
            IntOffset(0, -(if (editing == null) 0 else saveArea).coerceAtLeast(72.dp.roundToPx()))
        })
    }
}

/** Accent and shape of each page's hero, from Orion's palette. */
internal fun heroLook(kind: EntryKind) = when (kind) {
    EntryKind.REMINDER -> OrionAccent.Orange to MaterialShapes.Sunny
    EntryKind.TIMER -> OrionAccent.Blue to MaterialShapes.Cookie9Sided
    EntryKind.LIST_ITEM -> OrionAccent.Green to MaterialShapes.Gem
    EntryKind.NOTE -> OrionAccent.Purple to MaterialShapes.Flower
}

/** What keeps reminders and timers from arriving on time, with the one tap that fixes it. Null: nothing is in the way. */
internal class PlanNotice(val urgent: Boolean, val title: Int, val text: Int, val fix: () -> Unit)

private fun planNotice(context: Context, kind: EntryKind, notifications: Boolean, exact: Boolean, battery: Boolean, ring: app.iris.local.ReminderScheduler.RingProblem?, scheduler: app.iris.local.ReminderScheduler, steps: RingObstacle?, ask: () -> Unit): PlanNotice? = when {
    kind != EntryKind.REMINDER && kind != EntryKind.TIMER -> null
    !notifications -> PlanNotice(true, R.string.library_notifications, R.string.local_notifications_blocked) {
        // Android only shows its own question while it may still be asked; afterwards the app's settings are the way.
        val askable = Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (askable) ask()
        else runCatching { context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)) }
    }
    // While it is restricted, Android may hold back what is due until Iris is opened.
    battery -> PlanNotice(true, R.string.library_battery, RingAccess(context).batteryReason()) {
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
    kind == EntryKind.TIMER && (steps == RingObstacle.CHANNEL || steps == RingObstacle.SOUND) -> PlanNotice(false, R.string.sequence_silent_title, R.string.sequence_silent) {
        runCatching { context.startActivity(RingAccess(context).settings(steps, setOf(kind), steps = true)) }
    }
    else -> null
}
