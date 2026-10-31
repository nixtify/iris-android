package org.stypox.dicio.iris.core

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

sealed interface DownloadState {
    data object Idle : DownloadState
    data class Running(val modelId: String, val done: Long, val total: Long) : DownloadState
    data class Failed(val modelId: String, val message: String) : DownloadState
}

/** Downloads, verifies, imports and deletes model files in app-private storage (`filesDir/iris-models`). */
class ModelManager(private val context: Context) {
    private val client = OkHttpClient.Builder().connectTimeout(30, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()
    private val _state = MutableStateFlow<DownloadState>(DownloadState.Idle)
    val state: StateFlow<DownloadState> = _state

    private val dir get() = File(context.filesDir, "iris-models").apply { mkdirs() }
    fun file(model: CatalogModel) = File(dir, model.fileName)
    private fun partial(model: CatalogModel) = File(dir, model.fileName + ".part")
    val customFile get() = File(dir, "custom-import.task")

    fun isInstalled(model: CatalogModel) = file(model).let { it.isFile && it.length() == model.sizeBytes }
    fun partialBytes(model: CatalogModel) = partial(model).takeIf { it.isFile }?.length() ?: 0L
    fun freeBytes(): Long = dir.usableSpace

    fun delete(model: CatalogModel) { file(model).delete(); partial(model).delete() }
    fun deleteCustom() { customFile.delete() }

    /** Resumable download, SHA-256 verified. Throws on failure after publishing [DownloadState.Failed]. */
    suspend fun download(model: CatalogModel) = withContext(Dispatchers.IO) {
        val part = partial(model)
        try {
            val have = if (part.isFile) part.length() else 0L
            require(dir.usableSpace > model.sizeBytes - have + 200_000_000L) { "Zu wenig freier Speicher (benötigt ${(model.sizeBytes - have) / 1_000_000} MB)" }
            _state.value = DownloadState.Running(model.id, have, model.sizeBytes)
            val req = Request.Builder().url(model.url).apply { if (have > 0) header("Range", "bytes=$have-") }.build()
            client.newCall(req).execute().use { resp ->
                check(resp.code == 200 || resp.code == 206) { "Server antwortete mit HTTP ${resp.code}" }
                val resume = resp.code == 206
                if (!resume) part.delete()
                var done = if (resume) have else 0L
                RandomAccessFile(part, "rw").use { raf ->
                    raf.seek(done)
                    val buf = ByteArray(256 * 1024)
                    val src = resp.body!!.byteStream()
                    var last = 0L
                    while (true) {
                        val n = src.read(buf)
                        if (n < 0) break
                        raf.write(buf, 0, n)
                        done += n
                        if (done - last > 2_000_000) { last = done; _state.value = DownloadState.Running(model.id, done, model.sizeBytes) }
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    }
                }
            }
            check(part.length() == model.sizeBytes) { "Download unvollständig (${part.length()} von ${model.sizeBytes} Bytes)" }
            _state.value = DownloadState.Running(model.id, model.sizeBytes, model.sizeBytes)
            check(sha256(part).equals(model.sha256, ignoreCase = true)) { "Prüfsumme stimmt nicht; Datei wurde verworfen" }
            check(part.renameTo(file(model))) { "Modell konnte nicht gespeichert werden" }
            _state.value = DownloadState.Idle
        } catch (e: CancellationException) {
            _state.value = DownloadState.Idle; throw e
        } catch (e: Exception) {
            // keep a partial file for resuming, but drop a file that failed verification
            if (e.message?.startsWith("Prüfsumme") == true) part.delete()
            _state.value = DownloadState.Failed(model.id, e.message ?: e::class.java.simpleName)
            throw e
        }
    }

    /** Copies a user selected file in (Storage Access Framework, no storage permission needed). */
    suspend fun importCustom(uri: android.net.Uri) = withContext(Dispatchers.IO) {
        val tmp = File(dir, "custom-import.tmp")
        try {
            context.contentResolver.openInputStream(uri).use { input ->
                requireNotNull(input) { "Datei kann nicht gelesen werden" }
                tmp.outputStream().use { input.copyTo(it) }
            }
            require(tmp.length() > 1_000_000) { "Datei ist zu klein für ein Sprachmodell" }
            check(tmp.renameTo(customFile)) { "Import konnte nicht gespeichert werden" }
        } catch (e: Exception) { tmp.delete(); throw e }
    }

    companion object {
        fun sha256(f: File): String {
            val md = MessageDigest.getInstance("SHA-256")
            f.inputStream().use { s -> val b = ByteArray(1 shl 20); while (true) { val n = s.read(b); if (n < 0) break; md.update(b, 0, n) } }
            return md.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
