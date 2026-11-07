package org.stypox.dicio.iris.music

import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import app.iris.log.IrisLog
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.ZoneId
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.sqrt

/** A bounded visible session, no service, file storage, retries or background recognition. */
object MusicRecognition {
    private val _phase=MutableStateFlow(MusicPhase.IDLE)
    val phase: StateFlow<MusicPhase> = _phase
    /** Loudness of the sound being recorded, 0..1, for the live wave while listening. */
    private val _level=MutableStateFlow(0f)
    val level: StateFlow<Float> = _level
    /** Iris-rebuild: recognition runs only while the app is on screen (no background listening), read from the process lifecycle. */
    private val visible: Boolean get() = androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)
    @Volatile private var current: Deferred<MusicResult>?=null
    @Volatile private var recorder: AudioRecord?=null
    /** Recording like Audile: a blocking read on its own thread, so the microphone never waits on the UI or on coroutine workers. */
    private val audioDispatcher get() = Executors.newSingleThreadExecutor { r -> Thread(r, "iris-song-audio").apply { isDaemon = true } }.asCoroutineDispatcher()

    fun cancel() {
        current?.cancel()
        runCatching { recorder?.stop() }
    }
    suspend fun recognize(context: Context, provider: SongProvider = SongProvider.SHAZAM, auddToken: String? = null): MusicResult = supervisorScope {
        IrisLog.d("Song", "recognize: visible=$visible")
        if(!visible) return@supervisorScope MusicResult.Failed(MusicFailure.NOT_VISIBLE)
        cancel()
        val app=context.applicationContext
        val task=async(Dispatchers.Default) {
            IrisLog.d("Song", "task started")
            try { recognizeOnce(app, provider, auddToken) }
            catch (e: CancellationException) { IrisLog.w("Song", "task cancelled"); throw e }
            catch (e: Throwable) { IrisLog.w("Song", "task failed: ${e.javaClass.name}: ${e.message?.take(80)}"); MusicResult.Failed(MusicFailure.NATIVE) }
        }
        IrisLog.d("Song", "task created active=${task.isActive}")
        current=task
        try { task.await() }
        catch(e: CancellationException) { if(currentCoroutineContext().isActive)MusicResult.Cancelled else throw e }
        finally { if(current===task) { current=null;_phase.value=MusicPhase.IDLE;_level.value=0f } }
    }

    private const val RATE = 16_000
    private const val SECONDS = 8

    /** Records [SECONDS] seconds, or null with the reason logged. Every step is logged (no audio content) to show where a failure is. */
    private suspend fun record(context: Context): ShortArray? = withContext(audioDispatcher) {
        val target = SECONDS * RATE
        val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        IrisLog.d("Song", "record: min buffer=$min")
        if (min <= 0) return@withContext null
        val format = AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_IN_MONO).build()
        val audio = try {
            val builder = AudioRecord.Builder().setAudioSource(MediaRecorder.AudioSource.MIC).setAudioFormat(format)
                .setBufferSizeInBytes(maxOf(min * 10, RATE * 2))
            // Android 12+: the recording belongs to this app, like in Audile.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) builder.setContext(context)
            builder.build()
        } catch (e: Exception) { IrisLog.w("Song", "record: AudioRecord not created: ${e.javaClass.simpleName}"); return@withContext null }
        val samples = ShortArray(target)
        var offset = 0
        // A watchdog stops a read that never returns, so a blocked microphone cannot hang the chat.
        val watchdog = CoroutineScope(Dispatchers.Default).launch { delay(14_000); IrisLog.w("Song", "record: watchdog stop at offset=$offset"); runCatching { audio.stop() } }
        try {
            IrisLog.d("Song", "record: state=${audio.state}")
            if (audio.state != AudioRecord.STATE_INITIALIZED) return@withContext null
            recorder = audio
            audio.startRecording()
            IrisLog.d("Song", "record: started recordingState=${audio.recordingState}")
            if (audio.recordingState != AudioRecord.RECORDSTATE_RECORDING) return@withContext null
            _phase.value = MusicPhase.RECORDING
            val chunk = ShortArray(2048)
            while (offset < target) {
                if (!isActive) break
                val read = audio.read(chunk, 0, minOf(chunk.size, target - offset), AudioRecord.READ_BLOCKING)
                if (read <= 0) { IrisLog.w("Song", "record: read=$read at offset=$offset"); break }
                System.arraycopy(chunk, 0, samples, offset, read)
                offset += read
                var sum = 0.0
                for (i in 0 until read) sum += chunk[i].toDouble() * chunk[i]
                _level.value = (sqrt(sum / read) / 6000.0).toFloat().coerceIn(0f, 1f)
            }
            var peak = 0
            for (i in 0 until offset) peak = maxOf(peak, abs(samples[i].toInt()))
            IrisLog.d("Song", "record: done samples=$offset peak=$peak")
            // All zeros means the microphone was captured by something else.
            if (offset < target || peak < 20) null else samples
        } catch (e: Exception) { IrisLog.w("Song", "record: failed ${e.javaClass.simpleName}"); null }
        finally { watchdog.cancel(); runCatching { audio.stop() }; audio.release(); if (recorder === audio) recorder = null; _level.value = 0f }
    }

    private suspend fun recognizeOnce(context: Context, provider: SongProvider, auddToken: String?): MusicResult {
        // The speech recogniser that just heard the question may still be letting go of the microphone.
        delay(250)
        IrisLog.d("Song", "recognizeOnce: recording starts")
        val samples = withTimeoutOrNull(25_000) { record(context) } ?: run { IrisLog.w("Song", "recording failed or timed out"); return MusicResult.Failed(MusicFailure.MICROPHONE) }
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
            catch(e:LinkageError) { IrisLog.w("Song", "fingerprint: native library ${e.javaClass.simpleName}"); return MusicResult.Failed(MusicFailure.NATIVE) }
            catch(e:Exception) { IrisLog.w("Song", "fingerprint failed: ${e.javaClass.simpleName}"); return MusicResult.Failed(MusicFailure.NATIVE) }
        samples.fill(0)
        IrisLog.d("Song", "fingerprint: signature chars=${signature.length}")
        currentCoroutineContext().ensureActive()
        if(!visible)return MusicResult.Failed(MusicFailure.NOT_VISIBLE)
        val body=ShazamProtocol.request(signature,8_000,System.currentTimeMillis(),ZoneId.systemDefault().id)
        _phase.value=MusicPhase.NETWORK
        val result = ShazamClient.recognize(body)
        IrisLog.d("Song", "shazam result: ${result.javaClass.simpleName}" + ((result as? MusicResult.Failed)?.let { " " + it.reason } ?: ""))
        return result
    }
}
