package org.stypox.dicio.di

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import org.dicio.skill.context.SpeechOutputDevice
import org.stypox.dicio.io.speech.AndroidTtsSpeechDevice
import org.stypox.dicio.io.speech.NothingSpeechDevice
import org.stypox.dicio.io.speech.SnackbarSpeechDevice
import org.stypox.dicio.io.speech.ToastSpeechDevice
import org.stypox.dicio.settings.datastore.SpeechOutputDevice.SPEECH_OUTPUT_DEVICE_ANDROID_TTS
import org.stypox.dicio.settings.datastore.SpeechOutputDevice.SPEECH_OUTPUT_DEVICE_NOTHING
import org.stypox.dicio.settings.datastore.SpeechOutputDevice.SPEECH_OUTPUT_DEVICE_SNACKBAR
import org.stypox.dicio.settings.datastore.SpeechOutputDevice.SPEECH_OUTPUT_DEVICE_TOAST
import org.stypox.dicio.settings.datastore.SpeechOutputDevice.SPEECH_OUTPUT_DEVICE_UNSET
import org.stypox.dicio.settings.datastore.SpeechOutputDevice.UNRECOGNIZED
import org.stypox.dicio.settings.datastore.UserSettings
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SpeechOutputDeviceWrapper @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val dataStore: DataStore<UserSettings>,
    private val localeManager: LocaleManager,
    private val ttsSettings: app.marmalade.tts.data.SettingsRepository, // Iris: same selected voice as embedded settings.
    // this is always instantiated, but will do nothing if
    // it is not the speech device chosen by the user
    private val snackbarSpeechDevice: SnackbarSpeechDevice,
) : SpeechOutputDevice {

    // instantiate SpeechOutputDevices on the main thread
    private val scope = CoroutineScope(Dispatchers.Main)
    private var wrappedSpeechDevice: SpeechOutputDevice = NothingSpeechDevice()
    // Iris: do not keep a bound TTS engine after the visible assistant leaves the foreground.
    private val _phase = kotlinx.coroutines.flow.MutableStateFlow(org.stypox.dicio.iris.speech.SpeechPhase.IDLE)
    val phase: kotlinx.coroutines.flow.StateFlow<org.stypox.dicio.iris.speech.SpeechPhase> = _phase
    private var foreground = false
    private var selection: Triple<org.stypox.dicio.settings.datastore.SpeechOutputDevice, java.util.Locale, String>? = null
    fun onForeground() { foreground = true; selection?.let { replaceDevice(it.first, it.second, it.third) } }
    fun onBackground() { foreground = false; wrappedSpeechDevice.stopSpeaking(); wrappedSpeechDevice.cleanup(); wrappedSpeechDevice = NothingSpeechDevice() }
    private fun replaceDevice(setting: org.stypox.dicio.settings.datastore.SpeechOutputDevice, locale: java.util.Locale, voiceId: String) {
        val previous = wrappedSpeechDevice
        wrappedSpeechDevice = when (setting) {
            UNRECOGNIZED, SPEECH_OUTPUT_DEVICE_UNSET, SPEECH_OUTPUT_DEVICE_ANDROID_TTS -> AndroidTtsSpeechDevice(context, locale, voiceId) { _phase.value = it }
            SPEECH_OUTPUT_DEVICE_NOTHING -> NothingSpeechDevice()
            SPEECH_OUTPUT_DEVICE_TOAST -> ToastSpeechDevice(context)
            SPEECH_OUTPUT_DEVICE_SNACKBAR -> snackbarSpeechDevice
        }
        previous.cleanup()
    }

    init {
        scope.launch {
            dataStore.data
                .combine(localeManager.locale) { userSettings, locale ->
                    Pair(userSettings.speechOutputDevice, locale)
                }
                .combine(ttsSettings.defaultVoiceId) { selected, voice -> Triple(selected.first, selected.second, voice) }
                .distinctUntilChanged()
                .collect { (setting, locale, voice) ->
                    selection = Triple(setting, locale, voice)
                    if (foreground) replaceDevice(setting, locale, voice)
                }
        }
    }


    override fun speak(speechOutput: String) {
        wrappedSpeechDevice.speak(speechOutput)
    }

    override fun stopSpeaking() {
        wrappedSpeechDevice.stopSpeaking()
    }

    override val isSpeaking: Boolean
        get() = wrappedSpeechDevice.isSpeaking

    override fun runWhenFinishedSpeaking(runnable: Runnable) {
        if (foreground) wrappedSpeechDevice.runWhenFinishedSpeaking(runnable)
    }

    override fun cleanup() {
        // never called, nothing to do
        Log.w(TAG, "Unexpected call to SpeechOutputDeviceWrapper.cleanup()")
    }

    companion object {
        val TAG: String = SpeechOutputDeviceWrapper::class.simpleName!!
    }
}
