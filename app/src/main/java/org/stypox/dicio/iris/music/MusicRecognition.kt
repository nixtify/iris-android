package org.stypox.dicio.iris.music

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.ZoneId

/** A bounded visible session, no service, file storage, retries or background recognition. */
object MusicRecognition {
    private val _phase=MutableStateFlow(MusicPhase.IDLE)
    val phase: StateFlow<MusicPhase> = _phase
    /** Iris-rebuild: recognition runs only while the app is on screen (no background listening), read from the process lifecycle. */
    private val visible: Boolean get() = androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)
    @Volatile private var current: Deferred<MusicResult>?=null
    @Volatile private var recorder: AudioRecord?=null
    fun cancel() {
        current?.cancel()
        runCatching { recorder?.stop() }
    }
    suspend fun recognize(provider: SongProvider = SongProvider.SHAZAM, auddToken: String? = null): MusicResult = supervisorScope {
        if(!visible) return@supervisorScope MusicResult.Failed(MusicFailure.NOT_VISIBLE)
        cancel()
        val task=async(Dispatchers.Default) { recognizeOnce(provider, auddToken) }
        current=task
        try { task.await() }
        catch(e: CancellationException) { if(currentCoroutineContext().isActive)MusicResult.Cancelled else throw e }
        finally { if(current===task) { current=null;_phase.value=MusicPhase.IDLE } }
    }
    private suspend fun recognizeOnce(provider: SongProvider, auddToken: String?): MusicResult {
        val samples=ShortArray(12*16_000)
        val min=AudioRecord.getMinBufferSize(16_000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT)
        if(min<=0)return MusicResult.Failed(MusicFailure.MICROPHONE)
        val audio=try { AudioRecord(MediaRecorder.AudioSource.MIC,16_000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,maxOf(min,16_384)) }
            catch(_:Exception) { return MusicResult.Failed(MusicFailure.MICROPHONE) }
        var offset=0
        try {
            if(audio.state!=AudioRecord.STATE_INITIALIZED)return MusicResult.Failed(MusicFailure.MICROPHONE)
            recorder=audio;audio.startRecording()
            if(audio.recordingState!=AudioRecord.RECORDSTATE_RECORDING)return MusicResult.Failed(MusicFailure.MICROPHONE)
            _phase.value=MusicPhase.RECORDING
            withTimeout(10_000) {
                while(offset<8*16_000) {
                    ensureActive();if(!visible)throw CancellationException("Iris is not visible")
                    val read=audio.read(samples,offset,minOf(2048,8*16_000-offset),AudioRecord.READ_NON_BLOCKING)
                    if(read<0)throw IllegalStateException("Microphone read failed")
                    if(read==0)delay(10) else offset+=read
                }
            }
        } catch(e: CancellationException) { throw e }
          catch(_:Exception) { return MusicResult.Failed(MusicFailure.MICROPHONE) }
        finally { runCatching { audio.stop() };audio.release();if(recorder===audio)recorder=null }
        currentCoroutineContext().ensureActive()
        if(!visible)return MusicResult.Failed(MusicFailure.NOT_VISIBLE)
        if (provider == SongProvider.AUDD) {
            // AudD takes the audio itself (not a fingerprint), so the user must have chosen it knowingly in Settings.
            val token = auddToken ?: return MusicResult.Failed(MusicFailure.NETWORK)
            _phase.value=MusicPhase.NETWORK
            val wav = AuddClient.wav(samples.copyOf(8*16_000))
            samples.fill(0)
            return AuddClient.recognize(token, wav)
        }
        _phase.value=MusicPhase.FINGERPRINT
        val signature=try { SongRecSignature.fromPcm16Mono16kHz(samples) }
            catch(_:LinkageError) { return MusicResult.Failed(MusicFailure.NATIVE) }
            catch(_:Exception) { return MusicResult.Failed(MusicFailure.NATIVE) }
        samples.fill(0)
        currentCoroutineContext().ensureActive()
        if(!visible)return MusicResult.Failed(MusicFailure.NOT_VISIBLE)
        val body=ShazamProtocol.request(signature,8_000,System.currentTimeMillis(),ZoneId.systemDefault().id)
        _phase.value=MusicPhase.NETWORK
        return ShazamClient.recognize(body)
    }
}
