package org.stypox.dicio.iris

import android.content.Context
import android.content.Intent
import app.marmalade.stt.install.InstallState
import app.marmalade.stt.install.ModelInstaller
import app.marmalade.stt.speech.ListenSurface
import app.marmalade.stt.speech.SpeechEngineManager
import app.marmalade.stt.speech.SttEvent
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.stypox.dicio.di.SttInputDeviceWrapper
import org.stypox.dicio.io.input.InputEvent
import org.stypox.dicio.io.input.SttState

@Singleton
class MarmaladeInput @Inject constructor(
    @ApplicationContext private val context: Context,
    private val engines: SpeechEngineManager,
    private val installer: ModelInstaller,
    private val localeManager: org.stypox.dicio.di.LocaleManager,
    private val speech: org.stypox.dicio.di.SpeechOutputDeviceWrapper,
) : SttInputDeviceWrapper {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val state = MutableStateFlow<SttState?>(SttState.Loaded)
    override val uiState: StateFlow<SttState?> = state
    private var job: Job? = null
    private fun sttReady() = installer.state(engines.activeEngine.value.id).value == InstallState.Installed

    private fun openSttSetup() {
        context.startActivity(Intent(context, org.stypox.dicio.MainActivity::class.java).putExtra("iris.route", "iris/stt-setup").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    override fun tryLoad(thenStartListeningEventListener: ((InputEvent) -> Unit)?): Boolean {
        if (!sttReady()) {
            // only interrupt the user with the Marmalade setup when they actually want to speak;
            // a silent preload at app start must not open another screen
            if (thenStartListeningEventListener != null) openSttSetup()
            return false
        }
        if (thenStartListeningEventListener != null) onClick(thenStartListeningEventListener)
        return true
    }
    override fun onClick(eventListener: (InputEvent) -> Unit) {
        if (job?.isActive == true) { stopListening(); return }
        if (!sttReady()) { openSttSetup(); return }
        // tapping the microphone interrupts the assistant (and keeps it from hearing itself)
        speech.stopSpeaking()
        job = scope.launch {
            state.value = SttState.Loading(true)
            try {
                engines.listen(ListenSurface.APPS, language = localeManager.locale.value.language, shortCommand = true).collect { event ->
                    when (event) {
                        SttEvent.Listening -> state.value = SttState.Listening
                        is SttEvent.Partial -> eventListener(InputEvent.Partial(event.text))
                        is SttEvent.Final -> {
                            if (event.text.isNotBlank()) eventListener(InputEvent.Final(listOf(event.text to 1f)))
                            engines.stop()
                        }
                        is SttEvent.Error -> eventListener(InputEvent.Error(IllegalStateException(event.message)))
                        SttEvent.NoSpeech -> eventListener(InputEvent.None)
                        else -> Unit
                    }
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { eventListener(InputEvent.Error(e)) }
            finally { state.value = SttState.Loaded }
        }
    }
    override fun stopListening() { engines.stop() }
    override fun reinitializeToReleaseResources() { engines.stop(); engines.releaseModel() }
}
