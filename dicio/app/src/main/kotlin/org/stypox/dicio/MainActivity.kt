package org.stypox.dicio

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.*
import app.marmalade.stt.data.AppearanceSettings
import app.marmalade.stt.ui.theme.Appearance
import app.marmalade.stt.ui.theme.MarmaladeSttTheme
import dagger.hilt.android.AndroidEntryPoint
import org.stypox.dicio.util.BaseActivity
import org.stypox.dicio.iris.IrisAssistant
import org.stypox.dicio.iris.ui.IrisRoot
import javax.inject.Inject

/** Iris: one visible Activity/theme/navigation; Dicio supplies only backend skills. */
@AndroidEntryPoint
class MainActivity : BaseActivity() {
    @Inject lateinit var iris: IrisAssistant
    @Inject lateinit var appearanceSettings: AppearanceSettings
    @Inject lateinit var stt: org.stypox.dicio.di.SttInputDeviceWrapper
    @Inject lateinit var speech: org.stypox.dicio.di.SpeechOutputDeviceWrapper
    private var incoming by mutableStateOf<Intent?>(null)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        isCreated++
        // Iris: migrate obsolete backend selectors to the explicit unified voice path.
        lifecycleScope.launch {
            dataStore.updateData { old -> old.toBuilder()
                .setSpeechOutputDevice(org.stypox.dicio.settings.datastore.SpeechOutputDevice.SPEECH_OUTPUT_DEVICE_ANDROID_TTS)
                .setWakeDevice(org.stypox.dicio.settings.datastore.WakeDevice.WAKE_DEVICE_NOTHING)
                .build() }
        }
        incoming = if (savedInstanceState == null) intent else null
        updateAlarmWindow(intent)
        setContent {
            val appearance by appearanceSettings.appearance.collectAsState(initial = Appearance())
            MarmaladeSttTheme(darkTheme = appearance.mode.isDark(isSystemInDarkTheme()), themePreset = appearance.preset) {
                androidx.compose.runtime.CompositionLocalProvider(app.marmalade.tts.ui.theme.LocalWordmarkColor provides androidx.compose.material3.MaterialTheme.colorScheme.primary) {
                    IrisRoot(iris, incoming, onConsumed = { incoming = null })
                }
            }
        }
    }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); updateAlarmWindow(intent); incoming = intent }
    private fun updateAlarmWindow(intent: Intent?) {
        val ringing = org.stypox.dicio.iris.alarm.DatedAlarms.fired(this, intent?.getIntExtra("iris.alarm.id", -1) ?: -1)
        setShowWhenLocked(ringing); setTurnScreenOn(ringing)
    }
    override fun onStart() { super.onStart(); isInForeground++; speech.onForeground(); org.stypox.dicio.iris.music.MusicRecognition.onForeground(); org.stypox.dicio.iris.lumo.LumoSession.onForeground() }
    override fun onStop() {
        org.stypox.dicio.iris.lumo.LumoSession.onBackground()
        org.stypox.dicio.iris.music.MusicRecognition.onBackground()
        stt.reinitializeToReleaseResources()
        speech.onBackground()
        isInForeground--
        super.onStop()
    }
    override fun onDestroy() { isCreated--; super.onDestroy() }
    companion object {
        const val ACTION_WAKE_WORD = "org.stypox.dicio.MainActivity.ACTION_WAKE_WORD"
        var isCreated = 0; private set
        var isInForeground = 0; private set
    }
}
