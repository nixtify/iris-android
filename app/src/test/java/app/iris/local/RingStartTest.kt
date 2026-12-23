package app.iris.local

import android.content.Context
import android.content.Intent
import android.os.UserManager
import androidx.test.core.app.ApplicationProvider
import com.anisync.android.IrisApplication
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowUserManager
import org.stypox.dicio.iris.memory.MemoryContext
import org.stypox.dicio.iris.memory.MemoryStore

/** Iris' own start, with everything the app does in it, while the phone was not unlocked since the restart. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = IrisApplication::class, shadows = [RingStartTest.LockedPhone::class, ClosedStorage::class])
class RingStartTest {
    private val context = ApplicationProvider.getApplicationContext<IrisApplication>()

    @After fun tearDown() { MemoryContext.provider = { "" }; Thread.setDefaultUncaughtExceptionHandler(handler) }

    @Test fun beforeTheUnlockingNothingButTheAlarmsRuns() {
        // the start itself would have failed at the first setting it reads
        assertTrue(runCatching { context.getSharedPreferences("anisync_settings", Context.MODE_PRIVATE) }.exceptionOrNull() is IllegalStateException)
        Phone.allowNotifications(context)
        val soon = System.currentTimeMillis() + 600_000; val due = System.currentTimeMillis() - 1000
        RingPlan(context).replace(listOf(LocalEntry(id = "t", kind = EntryKind.TIMER, title = "Nudeln", dueAt = due)))
        Phone.sends(context, Intent.ACTION_LOCKED_BOOT_COMPLETED)
        Phone.rings(context, "t")
        assertEquals(listOf("iris-timer-alarm"), Phone.shown(context))
        context.onTrimMemory(android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND)

        unlocked = true
        MemoryStore.write(context, "- Beispiel: ja")
        assertFalse("not caught up yet", MemoryContext.provider().contains("Beispiel"))
        val entry = LocalEntry(id = "r", kind = EntryKind.REMINDER, title = "Beispiel", dueAt = soon + 600_000)
        // the database outlives a test: what an earlier one left would be planned too
        LocalStore(context).run { all().forEach { delete(it.id) }; put(entry) }
        Phone.loseAlarms(context)
        repeat(2) { Phone.sends(context, Intent.ACTION_USER_UNLOCKED) }
        assertTrue("the rest of the start is caught up", MemoryContext.provider().contains("Beispiel"))
        assertEquals(listOf(entry.dueAt), Phone.alarms(context).map { it.triggerAtMs })
    }

    /** Locked from the first moment on, before the test itself runs. */
    @Implements(UserManager::class)
    class LockedPhone : ShadowUserManager() {
        @Implementation public override fun isUserUnlocked(): Boolean = unlocked
    }

    companion object {
        private var unlocked = false
        private var handler: Thread.UncaughtExceptionHandler? = null

        /** Iris' own handler ends the process, and with it every test that comes after this one. */
        @BeforeClass @JvmStatic fun rememberHandler() { handler = Thread.getDefaultUncaughtExceptionHandler() }
    }
}
