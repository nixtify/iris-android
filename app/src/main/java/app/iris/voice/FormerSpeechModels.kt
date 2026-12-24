package app.iris.voice

import android.content.Context
import app.iris.log.IrisLog
import java.io.File
import java.nio.file.Files
import kotlin.concurrent.thread

/**
 * The models of the speech recogniser that Iris once brought along. Nothing reads them any more, and one alone can take a gigabyte.
 *
 * Only the files that recogniser itself wrote are deleted, by name, and a folder only once it is empty: whatever else lies in
 * `files/models` stays. No note is kept of having done so. An app that ends in the middle goes on at its next start, and files that
 * arrive later from an old phone are found as well.
 */
internal object FormerSpeechModels {
    private const val ENCODER = "encoder.int8"
    private const val DECODER = "decoder.int8"
    private const val JOINER = "joiner.int8"
    private const val TOKENS = "tokens.txt"

    /** Every model the recogniser offered, with all the files it ever had: some came as `.onnx` first and as `.ort` later. */
    private val MODELS: Map<String, List<String>> = mapOf(
        "parakeet-ultra" to listOf("$ENCODER.onnx", "$DECODER.onnx", "$JOINER.onnx", TOKENS),
        "parakeet-tdt-110m-en" to both(ENCODER, DECODER, JOINER) + TOKENS,
        "parakeet-ja" to listOf("model.int8.onnx", TOKENS),
        "canary-180m-flash" to listOf("$ENCODER.onnx", "$DECODER.onnx", TOKENS),
        "nemotron-3-5-streaming-1120ms" to both(ENCODER, DECODER, JOINER) + TOKENS,
        "whisper-turbo" to listOf("turbo-$ENCODER.onnx", "turbo-$DECODER.onnx", "turbo-$TOKENS"),
        "granite-speech-5-470m" to listOf("model_int8.onnx", "tokenizer.json"),
        "qwen3-asr-0-6b" to both("conv_frontend", ENCODER, DECODER) + listOf("vocab.json", "merges.txt", "tokenizer_config.json"),
    )
    /** Its list of the files that belong to an installed model. */
    private const val RECORD = ".install.json"

    private fun both(vararg names: String) = names.flatMap { listOf("$it.onnx", "$it.ort") }

    /** The recogniser never made a link. What one leads to lies elsewhere and is not its own. */
    private fun ownFolder(folder: File) = folder.isDirectory && !Files.isSymbolicLink(folder.toPath())

    fun removeSoon(context: Context) {
        val files = context.applicationContext.filesDir
        thread(name = "iris-former-speech") { runCatching { remove(files) }.onFailure { IrisLog.w("Speech", "former models: ${it.javaClass.simpleName}") } }
    }

    /** Deletes what is left under [files]`/models`. */
    fun remove(files: File) {
        val root = File(files, "models")
        if (!ownFolder(root)) return
        var freed = 0L
        fun delete(file: File) { val size = file.length(); if (file.isFile && file.delete()) freed += size }
        for ((id, names) in MODELS) {
            // a download that was not finished lies next to the model, and in it the file it had come to
            for (folder in listOf(File(root, id), File(root, "$id.partial"))) {
                if (!ownFolder(folder)) continue
                for (name in names) { delete(File(folder, name)); delete(File(folder, "$name.part")) }
                delete(File(folder, RECORD))
                folder.delete() // only when nothing else is in it
            }
        }
        root.delete()
        if (freed > 0) IrisLog.i("Speech", "former models removed, ${freed / 1_000_000} MB")
    }
}
