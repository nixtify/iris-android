package app.iris.core

import android.content.Context
import app.iris.log.IrisLog
import java.io.File

/**
 * The trained network on disk for the core. The APK carries it compressed in its assets (`assets/brain`), and ONNX Runtime reads a file,
 * so it is copied once per app update into the app's own storage. The core loads ONNX Runtime itself: on Android the library the app
 * ships for speech, found by its name; in JVM tests the desktop build named by `iris.ortLib`.
 */
object BrainFiles {
    private val FILES = listOf("brain.onnx", "meta.txt", "pieces.tsv")

    /** The directory with the network, copied from the assets if needed. Null when the APK has no network. */
    fun dir(context: Context): File? = try {
        val dir = File(context.filesDir, "brain")
        val updated = try { context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime } catch (_: Exception) { 0L }
        for (name in FILES) {
            val f = File(dir, name)
            if (f.exists() && f.lastModified() >= updated) continue
            dir.mkdirs()
            val tmp = File(dir, "$name.tmp")
            context.assets.open("brain/$name").use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
            if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        }
        // the copy of earlier versions (the Kotlin runtime kept the model next to the other files): 23 MB that nothing reads any more
        File(context.filesDir, "brain.onnx").delete()
        dir
    } catch (e: Exception) {
        IrisLog.w("Brain", "no network in the app: ${e.javaClass.simpleName}")
        null
    }

    /** Where ONNX Runtime is. On a phone it is loaded here first, so the core finds it among the libraries already in the process. */
    fun library(): String {
        System.getProperty("iris.ortLib")?.takeIf { it.isNotBlank() }?.let { return it }
        System.getenv("IRIS_ORT_LIB")?.takeIf { it.isNotBlank() }?.let { return it }
        try { System.loadLibrary("onnxruntime") } catch (_: Throwable) { }
        return "libonnxruntime.so"
    }
}
