package com.anisync.android.data

import app.marmalade.tts.install.EngineInstaller
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Runs voice-engine downloads on an app-wide scope, so leaving the settings screen does not cancel
 * them (the speech-model side has its own, [app.marmalade.stt.install.ModelDownloads]). Progress is
 * not tracked here: the installer's own state flow per engine carries it.
 */
@Singleton
class VoiceDownloads @Inject constructor(
    private val installer: EngineInstaller,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = mutableMapOf<String, Job>()
    private val _running = MutableStateFlow<Set<String>>(emptySet())
    val running: StateFlow<Set<String>> = _running.asStateFlow()

    fun start(engine: String) {
        synchronized(jobs) {
            if (jobs[engine]?.isActive == true) return
            val job = scope.launch { installer.install(engine) { } }
            jobs[engine] = job
            _running.value = jobs.keys.toSet()
            job.invokeOnCompletion {
                synchronized(jobs) {
                    if (jobs[engine] === job) jobs.remove(engine)
                    _running.value = jobs.keys.toSet()
                }
            }
        }
    }

    fun cancel(engine: String) = synchronized(jobs) { jobs[engine]?.cancel() }
}
