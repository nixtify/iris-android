package app.marmalade.stt.benchmark

import app.marmalade.stt.speech.MIC_SAMPLE_RATE
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Reads 16 kHz mono 16-bit PCM WAV files, the only format the benchmark takes. */
object Wav16k {

    /** The samples of [bytes] in [-1, 1]. Throws [IllegalArgumentException] for any other format. */
    fun decode(bytes: ByteArray): FloatArray {
        val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        require(bytes.size >= 12 && tag(b, 0) == "RIFF" && tag(b, 8) == "WAVE") { "not a WAV file" }
        var pos = 12
        var formatOk = false
        while (pos + 8 <= bytes.size) {
            val id = tag(b, pos)
            val size = b.getInt(pos + 4)
            val body = pos + 8
            // A streamed WAV may leave the data size at -1 or too large: the data runs to the end.
            require(id == "data" || size >= 0 && body + size <= bytes.size) { "chunk $id runs past the end" }
            when (id) {
                "fmt " -> {
                    val format = b.getShort(body).toInt()
                    val channels = b.getShort(body + 2).toInt()
                    val rate = b.getInt(body + 4)
                    val bits = b.getShort(body + 14).toInt()
                    require(format == 1 && channels == 1 && rate == MIC_SAMPLE_RATE && bits == 16) {
                        "need 16 kHz mono 16-bit PCM, got format=$format channels=$channels rate=$rate bits=$bits"
                    }
                    formatOk = true
                }
                "data" -> {
                    require(formatOk) { "data before fmt" }
                    val avail = bytes.size - body
                    val n = (if (size < 0 || size > avail) avail else size) / 2
                    return FloatArray(n) { b.getShort(body + 2 * it) / 32768f }
                }
            }
            pos = body + size + (size and 1) // chunks are word-aligned
        }
        throw IllegalArgumentException("no data chunk")
    }

    private fun tag(b: ByteBuffer, at: Int) = String(ByteArray(4) { b.get(at + it) }, Charsets.US_ASCII)
}
