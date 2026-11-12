package app.iris.brain

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import java.io.File
import kotlin.math.exp

/** The loaded network: tokenizer + ONNX session (int8, about 23 MB). One forward pass per sentence, tens of milliseconds. */
class BrainModel private constructor(private val env: OrtEnvironment, private val session: OrtSession, private val meta: BrainMeta, val tokenizer: Tokenizer) : AutoCloseable {
    fun encode(ctx: BrainContext, text: String): Pair<LongArray, Int> {
        val c = tokenizer.encode(ctx.compose()).take(MAX_CTX)
        val u = tokenizer.encode(text).take(MAX_UTT)
        val ids = ArrayList<Long>(c.size + u.size + 4)
        ids.add(0); c.forEach { ids.add(it.toLong()) }; ids.add(2); ids.add(2); u.forEach { ids.add(it.toLong()) }; ids.add(2)
        return ids.toLongArray() to (1 + c.size + 2)
    }

    fun logits(ids: LongArray, ustart: Int): FloatArray {
        val mask = LongArray(ids.size) { 1 }
        OnnxTensor.createTensor(env, arrayOf(ids)).use { i ->
            OnnxTensor.createTensor(env, arrayOf(mask)).use { m ->
                OnnxTensor.createTensor(env, longArrayOf(ustart.toLong())).use { u ->
                    session.run(mapOf("ids" to i, "mask" to m, "ustart" to u)).use { r ->
                        @Suppress("UNCHECKED_CAST") return (r[0].value as Array<FloatArray>)[0]
                    }
                }
            }
        }
    }

    fun understand(ctx: BrainContext, text: String): Understanding {
        val (ids, us) = encode(ctx, text)
        return decode(logits(ids, us))
    }

    fun decode(logits: FloatArray): Understanding {
        fun slice(name: String): List<Understanding.Scored> {
            val labels = meta.labels.getValue(name); val o = meta.offsets.getValue(name)
            var max = Float.NEGATIVE_INFINITY
            for (k in labels.indices) max = maxOf(max, logits[o + k])
            val e = DoubleArray(labels.size) { exp((logits[o + it] - max).toDouble()) }
            val sum = e.sum()
            return labels.indices.map { Understanding.Scored(labels[it], (e[it] / sum).toFloat()) }.sortedByDescending { it.p }
        }
        val heads = meta.labels.keys.filter { it != "act" }.associateWith { slice(it).first() }
        return Understanding(slice("act").take(3), heads)
    }

    override fun close() { session.close() }

    companion object {
        const val MAX_CTX = 52
        const val MAX_UTT = 28
        fun fromAssets(context: Context): BrainModel {
            val a = context.applicationContext.assets
            val tok = a.open("brain/pieces.tsv").bufferedReader().useLines { Tokenizer.parse(it) }
            val meta = a.open("brain/meta.txt").bufferedReader().readLines().let { BrainMeta.parse(it) }
            // ONNX Runtime reads from a file; copy once per app update (assets are compressed in the APK, so no file descriptor is available).
            val f = File(context.applicationContext.filesDir, "brain.onnx")
            val updated = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
            if (!f.exists() || f.lastModified() < updated) {
                val tmp = File(f.parentFile, "brain.onnx.tmp")
                a.open("brain/brain.onnx").use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
                if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
            }
            val env = OrtEnvironment.getEnvironment()
            val opts = OrtSession.SessionOptions().apply { setIntraOpNumThreads(2) }
            return BrainModel(env, env.createSession(f.absolutePath, opts), meta, tok)
        }
    }
}
