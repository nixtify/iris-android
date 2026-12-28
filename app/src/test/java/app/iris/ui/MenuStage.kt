package app.iris.ui

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.iris.tasks.CoreTasks
import app.iris.core.CoreBridge
import app.iris.lists.ListFixtures
import app.iris.local.EntryKind
import app.iris.local.LocalEntry
import app.iris.local.LocalStore
import app.iris.notes.Answer
import app.iris.notes.NoteFixtures
import app.iris.local.Phone
import app.iris.ui.motion.LocalMotionLevel
import app.iris.ui.motion.MotionLevel
import com.anisync.android.data.AppSettings
import com.anisync.android.presentation.home.LocalLibraryScreen
import com.anisync.android.presentation.util.LocalAppSettings
import com.anisync.android.ui.theme.AppTheme

/** The two menus as the app shows them, over a store with invented entries. */
class MenuStage(private val compose: ComposeContentTestRule, private val context: Application) {
    private val settings = AppSettings(context)
    val store = LocalStore(context)
    internal val notes = NoteFixtures(context)
    internal val lists = ListFixtures(context)
    var kind by mutableStateOf(EntryKind.REMINDER)
    var dark by mutableStateOf(false)
    var fontScale by mutableFloatStateOf(1f)
    var level by mutableStateOf(MotionLevel.CALM)
    var left = 0

    /** Nothing is in the way of a ring, so the pages start without a notice. */
    init {
        Phone.allowNotifications(context); Phone.exactAlarms(true)
        // another test may have left the workspace of its own files open
        CoreBridge.reset()
    }

    @Composable fun Content() {
        CompositionLocalProvider(LocalAppSettings provides settings, LocalMotionLevel provides level, LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
            AppTheme(darkTheme = dark, dynamicColor = false) { Surface(color = MaterialTheme.colorScheme.background) { key(kind) { LocalLibraryScreen(kind, { left++ }) } } }
        }
    }

    fun show(kind: EntryKind = this.kind) { this.kind = kind; compose.setContent { Content() }; settle() }
    fun settle() {
        compose.waitForIdle()
        compose.waitUntil(20_000) { compose.onAllNodesWithTag("library-content-ready").fetchSemanticsNodes().isNotEmpty() || compose.onAllNodesWithTag("entry-save").fetchSemanticsNodes().isNotEmpty() }
        compose.mainClock.advanceTimeBy(1500)
        compose.waitForIdle()
    }
    /** A tap on what opens the editor, which comes once the entry was read. */
    fun edit(entry: String) { compose.onNodeWithTag(entry).performClick(); compose.waitUntil(10_000) { compose.mainClock.advanceTimeBy(50); has("entry-save") }; settle() }
    fun change(what: MenuStage.() -> Unit) { compose.runOnUiThread { what() }; settle() }
    fun tab(kind: EntryKind) { compose.onNodeWithTag("library-tab-${kind.name}").performClick(); settle() }

    /** Enough of each kind to scroll, or only [each]. The first one's id is "KIND-0". */
    fun fill(vararg kinds: EntryKind = EntryKind.entries.toTypedArray(), each: Int = 14) {
        clear()
        if (EntryKind.NOTE in kinds) {
            // They are taken over from the old table, the last one changed first.
            for (i in 0 until each) notes.old("${EntryKind.NOTE}-$i", title(EntryKind.NOTE, i), System.currentTimeMillis() - i * 60_000L)
            // out of the folder they come into, so that they are the first thing to see
            val all = notes.book.all().notes.map { it.id }
            val inbox = notes.shelf.folder(null)!!.folders.single().id
            // all of them change at the same moment, and what stands last then counts as the newest
            check(notes.shelf.move(all.reversed().toSet(), null) is Answer.Done && notes.shelf.delete(setOf(inbox)) is Answer.Done)
        }
        // they are taken over from the old table as well
        if (EntryKind.LIST_ITEM in kinds) for (i in 0 until each) lists.old("${EntryKind.LIST_ITEM}-$i", title(EntryKind.LIST_ITEM, i), if (i < 9) "Einkauf" else "Urlaub", done = i % 4 == 3)
        (kinds.toList() - EntryKind.NOTE - EntryKind.LIST_ITEM).flatMap { kind -> entries(kind, each) }.forEach(store::put)
    }

    private fun title(kind: EntryKind, i: Int) = Titles.getValue(kind)[i % 7] + if (i < 7) "" else " ${i / 7 + 1}"

    private fun entries(kind: EntryKind, each: Int) =
        List(each) { i ->
            val title = title(kind, i)
            val now = System.currentTimeMillis()
            when (kind) {
                EntryKind.REMINDER -> LocalEntry(id = "$kind-$i", kind = kind, title = title, dueAt = now + (i + 1) * 5 * 3_600_000L)
                EntryKind.TIMER -> LocalEntry(id = "$kind-$i", kind = kind, title = title, dueAt = now + (i + 1) * 400_000L, durationMs = (i + 1) * 600_000L)
                EntryKind.LIST_ITEM, EntryKind.NOTE -> error("not an entry")
            }
        }
    fun listId(name: String) = CoreTasks(context).lists().lists.first { it.name == name }.id
    fun clear() { notes.clear(); store.all().forEach { store.delete(it.id) } }

    fun has(tag: String): Boolean = compose.onAllNodesWithTag(tag).fetchSemanticsNodes().any { it.layoutInfo.isPlaced }
    /** In dp, measured from the upper edge of the window. */
    fun top(tag: String): Float = compose.onNodeWithTag(tag).getUnclippedBoundsInRoot().top.value
    fun bottom(tag: String): Float = compose.onNodeWithTag(tag).getUnclippedBoundsInRoot().bottom.value

    /** A finger on the page that moves by [dp], slow enough not to fling. */
    fun drag(dp: Float) {
        compose.onNodeWithTag("library-window").performTouchInput {
            down(center); moveBy(Offset(0f, if (dp < 0) -viewConfiguration.touchSlop else viewConfiguration.touchSlop))
            repeat(10) { moveBy(Offset(0f, dp.dp.toPx() / 10)) }
            advanceEventTime(300); moveBy(Offset.Zero); up()
        }
        settle()
    }

    companion object {
        val Titles = mapOf(
            EntryKind.REMINDER to listOf("Müll rausbringen", "Pflanzen gießen", "Bibliotheksbuch zurückgeben", "Zahnarzt anrufen", "Fahrrad aufpumpen", "Paket abholen", "Wäsche aufhängen"),
            EntryKind.TIMER to listOf("Timer", "Nudeln", "Lernpause", "Tee", "Pizza", "Waschmaschine", "Dehnen"),
            EntryKind.LIST_ITEM to listOf("Hafermilch", "Brot", "Äpfel", "Reis", "Tomaten", "Joghurt", "Nüsse"),
            EntryKind.NOTE to listOf("Geschenkideen\nPuzzle mit 1000 Teilen, Kochbuch", "Maße vom Regal\n80 breit, 30 tief, 202 hoch", "Film-Liste\nDer stille Hafen, Nordlicht", "Ausflug\nAm See entlang, danach essen", "Rezept Suppe\nKürbis, Ingwer, Kokosmilch", "Packliste\nZelt, Lampe, Regenjacke", "Buchtipps\nDie Uhrmacherin"),
        )
    }
}
