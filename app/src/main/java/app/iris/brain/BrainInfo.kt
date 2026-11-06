package app.iris.brain

import android.content.Context

/** A one-line description of the shipped network for the version block and the log: size and its layout version. No content. */
object BrainInfo {
    fun line(context: Context): String = try {
        val a = context.applicationContext.assets
        val size = a.openFd("brain/brain.onnx").use { it.length }
        val meta = a.open("brain/meta.txt").bufferedReader().readLines()
        val build = meta.firstOrNull { it.startsWith("built:") }?.substringAfter(':')?.trim().orEmpty()
        "iris-brain ${size / 1_000_000} MB${if (build.isNotEmpty()) " built $build" else ""}${if (BrainRuntime.loaded) ", loaded" else ", idle"}"
    } catch (_: Exception) { "iris-brain not found" }
}
