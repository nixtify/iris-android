package app.iris.agent

import java.io.IOException
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import okhttp3.Call
import okio.Buffer
import okio.Source
import okio.Timeout
import org.json.JSONArray
import org.json.JSONObject

/** One answer of a [FakeModel] while it is written: each piece reaches the core when the test writes it. */
internal class Pen {
    private val pieces = LinkedBlockingQueue<() -> String>()

    // The made-up model is a server of the user's own. The core shows such an answer only once it knows that no thought is in it, and a
    // server that sends its thinking in a field of its own says so with the first piece.
    init { event(JSONObject().put("reasoning_content", "Hm."), null) }

    fun write(text: String) = event(JSONObject().put("content", text), null)

    /** The answer is complete. */
    fun done() = event(JSONObject(), "stop", END)

    /** After what it wrote, the model calls [name]. */
    fun calls(name: String, args: JSONObject) {
        val call = JSONObject().put("index", 0).put("id", "call_$name").put("type", "function").put("function", JSONObject().put("name", name).put("arguments", args.toString()))
        event(JSONObject().put("tool_calls", JSONArray().put(call)), "tool_calls", END)
    }

    /** The connection breaks. */
    fun breaks() { pieces += { throw IOException("connection reset") } }

    /** The core has taken every piece. */
    val empty: Boolean get() = pieces.isEmpty()

    private fun event(delta: JSONObject, finish: String?, end: String = "") {
        val event = JSONObject().put("choices", JSONArray().put(JSONObject().put("index", 0).put("delta", delta).put("finish_reason", finish ?: JSONObject.NULL)))
        pieces += { "data: $event\n\n$end" }
    }

    /** What the pen writes, as the body of the answer to [call]; it ends when the core reads no further or the call is cancelled. */
    fun source(call: Call): Source = object : Source {
        private var over = false
        override fun read(sink: Buffer, byteCount: Long): Long {
            if (over) return -1
            while (!call.isCanceled()) {
                val piece = pieces.poll(5, TimeUnit.MILLISECONDS)?.invoke() ?: continue
                over = piece.endsWith(END)
                val bytes = piece.encodeToByteArray()
                sink.write(bytes)
                return bytes.size.toLong()
            }
            throw IOException("Canceled")
        }
        override fun timeout(): Timeout = Timeout.NONE
        override fun close() = Unit
    }

    private companion object { const val END = "data: [DONE]\n\n" }
}
