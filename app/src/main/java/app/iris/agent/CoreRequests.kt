package app.iris.agent

import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSource
import uniffi.iris_ffi.HttpHeader
import uniffi.iris_ffi.HttpRequest

// What every carrier of the core's requests does the same way, to the model as to an MCP server.

/** The request for OkHttp, with [key] as its bearer token. The core never sends one; anything that looks like it is dropped. */
internal fun HttpRequest.forOkHttp(url: HttpUrl, key: String?): Request {
    val builder = Request.Builder().url(url)
    headers.filterNot { it.name.equals("Authorization", true) }.forEach { builder.addHeader(it.name, it.value) }
    key?.let { builder.header("Authorization", "Bearer $it") }
    val type = headers.firstOrNull { it.name.equals("Content-Type", true) }?.value?.toMediaTypeOrNull()
    return builder.method(method, if (method == "GET" || method == "HEAD") null else body.toRequestBody(type)).build()
}

internal fun Headers.forCore(): List<HttpHeader> = map { (name, value) -> HttpHeader(name, value) }

/** The whole body, or null when it is longer than [limit]. */
internal fun BufferedSource.readAtMost(limit: Long): ByteArray? {
    // one byte more than allowed tells that the answer is too long; it is not read further
    request(limit + 1)
    return if (buffer.size > limit) null else buffer.readByteArray()
}

/** Hands the body to [chunk] as it arrives, until it answers false. Returns an empty body, or null when it was longer than [limit]. */
internal fun BufferedSource.handTo(limit: Long, chunk: (ByteArray) -> Boolean): ByteArray? {
    val buffer = ByteArray(8192)
    var total = 0L
    while (true) {
        val n = read(buffer)
        if (n < 0) break
        total += n
        if (total > limit) return null
        if (!chunk(buffer.copyOf(n))) break
    }
    return ByteArray(0)
}
