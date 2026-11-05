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
    lateinit var imageLoader: ImageLoader

    @Inject
    lateinit var marmaladeStt: app.marmalade.stt.MarmaladeSttApplication

    @Inject
    lateinit var marmaladeTts: app.marmalade.tts.MarmaladeTtsApplication

    @Inject
    lateinit var appIconManager: com.anisync.android.data.AppIconManager

    override fun newImageLoader(context: PlatformContext): ImageLoader = imageLoader

    override fun onCreate() {
        super.onCreate()

        if (currentProcessName().endsWith(":crash")) return

        // Apply the saved light/dark choice before any window is drawn so the splash follows the
        // in-app theme (same approach as upstream).
        AppCompatDelegate.setDefaultNightMode(AppSettings.persistedNightMode(this))

        installCrashHandler()
        app.iris.log.IrisLog.i(
            "App",
            "start v${BuildConfig.VERSION_NAME} sdk=${android.os.Build.VERSION.SDK_INT} " +
                "device=${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} " +
                "fullLogs=${BuildConfig.FULL_LOGS}"
        )

        app.iris.log.IrisLog.i("App", "assistant status: " + com.anisync.android.overlay.AssistantStatus.describe(this))

        // A system assistant-service bind can start this process without a visible activity.
        // Speech initialisation is explicitly deferred until Main or the overlay is opened.
        org.stypox.dicio.iris.memory.MemoryStore.install(this)

        appIconManager.bindTo(androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle)
    }

    private var speechInitialized = false
    @Synchronized fun initializeVisibleSpeech() {
        if (speechInitialized) return
        speechInitialized = true
        marmaladeStt.initialize()
        marmaladeTts.initialize()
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
        when (level) {
            ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW,
            ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL,
            ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN,
            ComponentCallbacks2.TRIM_MEMORY_BACKGROUND,
            ComponentCallbacks2.TRIM_MEMORY_MODERATE,
            ComponentCallbacks2.TRIM_MEMORY_COMPLETE -> imageLoader.memoryCache?.clear()
        }
    }
}
