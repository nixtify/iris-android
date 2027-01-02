package com.anisync.android

import android.app.Application
import android.content.ComponentCallbacks2
import android.os.Process
import android.util.Log
import androidx.appcompat.app.AppCompatDelegate
import com.anisync.android.data.AppSettings
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlin.system.exitProcess

/**
 * Application entry. Derived from AniSync's application class (GPL-3.0): the same theme, crash
 * handler and app-lock / icon wiring, minus everything that only served AniList (workers, widgets,
 * option sync). Nothing is scheduled in the background here.
 */
@HiltAndroidApp
class IrisApplication : Application(), SingletonImageLoader.Factory {

    @Inject
    lateinit var imageLoader: dagger.Lazy<ImageLoader>

    @Inject
    lateinit var appIconManager: dagger.Lazy<com.anisync.android.data.AppIconManager>

    /** Settings and files can be read, see [startUnlocked]. */
    private var started = false

    override fun newImageLoader(context: PlatformContext): ImageLoader = imageLoader.get()

    override fun onCreate() {
        super.onCreate()

        if (currentProcessName().endsWith(":crash")) return

        installCrashHandler()
        app.iris.work.AppSight.follow(this) { it is MainActivity || it is com.anisync.android.overlay.OverlayActivity }
        app.iris.start.FirstUnlock.then(this, ::startUnlocked)
    }

    /** Everything that needs the app's storage. After a restart that is closed until the phone is unlocked, and until then only ReminderReceiver runs. */
    private fun startUnlocked() {
        started = true
        // Apply the saved light/dark choice before any window is drawn so the splash follows the
        // in-app theme (same approach as upstream).
        AppCompatDelegate.setDefaultNightMode(AppSettings.persistedNightMode(this))

        app.iris.log.IrisLog.i(
            "App",
            "start v${BuildConfig.VERSION_NAME} sdk=${android.os.Build.VERSION.SDK_INT} " +
                "device=${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} " +
                "fullLogs=${BuildConfig.FULL_LOGS}"
        )

        app.iris.log.IrisLog.i("App", "assistant status: " + com.anisync.android.overlay.AssistantStatus.describe(this))

        org.stypox.dicio.iris.memory.MemoryStore.install(this)

        app.iris.voice.SpeechChoice.leaveBuiltIn(this)
        app.iris.voice.FormerSpeechModels.removeSoon(this)

        // "Force stop" removes an app's alarms, and Iris may be opened again through the assistant's window or the tile, not only
        // through its home page: whatever starts the process, open timers and reminders are planned again.
        app.iris.local.ReminderScheduler.replanSoon(this)

        appIconManager.get().bindTo(androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle)
    }

    private fun currentProcessName(): String = try {
        java.io.File("/proc/self/cmdline").readText().trim('\u0000').trim()
    } catch (_: Throwable) {
        ""
    }

    private fun installCrashHandler() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            if (throwable is OutOfMemoryError) {
                app.iris.log.IrisLog.e("Crash", "Out of memory — skipping crash report UI")
                previous?.uncaughtException(thread, throwable)
                Process.killProcess(Process.myPid())
                exitProcess(10)
                return@setDefaultUncaughtExceptionHandler
            }
            try {
                app.iris.log.IrisLog.e("Crash", "Uncaught exception on ${thread.name}", throwable)
                startActivity(CrashReportActivity.newIntent(this, throwable))
            } catch (t: Throwable) {
                app.iris.log.IrisLog.e("Crash", "Failed to launch CrashReportActivity", t)
                previous?.uncaughtException(thread, throwable)
            } finally {
                Process.killProcess(Process.myPid())
                exitProcess(10)
            }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (!started) return
        when (level) {
            ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW,
            ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL,
            ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN,
            ComponentCallbacks2.TRIM_MEMORY_BACKGROUND,
            ComponentCallbacks2.TRIM_MEMORY_MODERATE,
            ComponentCallbacks2.TRIM_MEMORY_COMPLETE -> imageLoader.get().memoryCache?.clear()
        }
    }
}
