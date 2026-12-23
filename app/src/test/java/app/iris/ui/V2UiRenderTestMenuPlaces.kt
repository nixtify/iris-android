package app.iris.ui

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Application
import android.view.View
import android.view.accessibility.AccessibilityManager
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.core.app.ApplicationProvider
import app.iris.local.EntryKind.NOTE
import app.iris.local.EntryKind.REMINDER
import app.iris.local.EntryKind.TIMER
import app.iris.local.Phone
import com.anisync.android.R
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What comes up in a menu while it is open lands where it can be seen, a page is found as it was left, and TalkBack reads it from its top. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h850dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTestMenuPlaces {
    @get:Rule val compose = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val stage by lazy { MenuStage(compose, context) }
    @After fun clear() = stage.clear()

    /** Leaves the app and comes back, as from Android's settings. */
    private val visit = object : LifecycleOwner {
        override val lifecycle = LifecycleRegistry(this)
        fun to(state: Lifecycle.State) = compose.runOnUiThread { lifecycle.currentState = state }
    }
    private fun back() = compose.onNodeWithContentDescription(context.getString(R.string.local_back)).performClick()

    private fun showAndLeave() {
        visit.to(Lifecycle.State.RESUMED)
        stage.kind = TIMER
        compose.setContent { CompositionLocalProvider(LocalLifecycleOwner provides visit) { stage.Content() } }
        stage.settle()
    }
    private fun switchNotificationsOff() {
        visit.to(Lifecycle.State.STARTED)
        Phone.allowNotifications(context, false)
        visit.to(Lifecycle.State.RESUMED)
        stage.settle()
    }
    private fun theNoticeIsInSight() = assertTrue(
        "It starts at ${stage.top("library-notice")}, the tabs end at ${stage.bottom("library-tabs")}",
        stage.top("library-notice") >= stage.bottom("library-tabs"),
    )

    @Test fun aNoticeThatComesUpIsInSight() {
        stage.fill(); showAndLeave()
        switchNotificationsOff()
        theNoticeIsInSight()
        // The other page had not been looked at yet, and this one is found again the same way.
        stage.tab(REMINDER); theNoticeIsInSight()
        stage.tab(TIMER); theNoticeIsInSight()
    }

    @Test fun alsoOnAPageThatWasNotInFront() {
        stage.fill(); showAndLeave()
        stage.tab(REMINDER)
        switchNotificationsOff()
        stage.tab(TIMER); theNoticeIsInSight()
    }

    /** At its end a list has no room to spare: a first picture without the tabs would push it down by their height. */
    @Test fun theEditorGivesBackTheEndOfAPageToo() {
        stage.fill(); stage.show(NOTE)
        repeat(12) { stage.drag(-350f) }
        val before = stage.bottom("entry-NOTE-13")
        compose.onNodeWithTag("entry-NOTE-13").performClick(); stage.settle()
        back(); stage.settle()
        assertEquals(before, stage.bottom("entry-NOTE-13"), .5f)
    }

    /** In the order Android is told: name and way back, the tabs, the entries, the add button. */
    @Test fun talkBackReachesTheTabsBeforeTheEntries() {
        val manager = shadowOf(context.getSystemService(AccessibilityManager::class.java))
        manager.setEnabled(true); manager.setTouchExplorationEnabled(true); manager.setEnabledAccessibilityServiceList(listOf(AccessibilityServiceInfo()))
        stage.fill(); stage.kind = NOTE
        lateinit var view: View
        compose.setContent { view = LocalView.current; stage.Content() }
        stage.settle()
        val read = spoken(view)
        val places = listOf("page-title", "library-tab-LIST_ITEM", "library-tab-NOTE", "entry-NOTE-0", "entry-NOTE-3", "library-add").map(read::indexOf)
        assertTrue("$places in $read", places.first() >= 0 && places == places.sorted() && places.toSet().size == places.size)
    }

    /** The test tags in the order in which a swipe to the right goes through them. */
    private fun spoken(view: View): List<String> {
        val tags = HashMap<Int, String>()
        fun note(node: SemanticsNode) {
            tags[node.id] = node.config.getOrNull(SemanticsProperties.TestTag) ?: node.config.getOrNull(SemanticsProperties.ContentDescription)?.first() ?: "-"
            node.children.forEach(::note)
        }
        note(compose.onRoot().fetchSemanticsNode())
        val next = HashMap<Int, Int>()
        val key = "android.view.accessibility.extra.EXTRA_DATA_TEST_TRAVERSALBEFORE_VAL"
        compose.runOnUiThread {
            val provider = view.accessibilityNodeProvider
            tags.keys.forEach { id ->
                val info = provider.createAccessibilityNodeInfo(id) ?: return@forEach
                provider.addExtraDataToAccessibilityNodeInfo(id, info, key, null)
                if (info.extras.containsKey(key)) next[id] = info.extras.getInt(key)
            }
        }
        val start = (next.keys - next.values.toSet()).single()
        return generateSequence(start) { next[it] }.map { tags[it] ?: "?" }.toList()
    }
}
