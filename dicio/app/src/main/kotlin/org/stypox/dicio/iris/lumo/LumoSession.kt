package org.stypox.dicio.iris.lumo

import android.webkit.WebView
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject
import org.json.JSONTokener
import java.net.URI
import kotlin.coroutines.resume

class LumoUnavailable(val code: String) : Exception(code)
enum class LumoPhase { IDLE, PREPARING, WAITING }
data class LumoConnection(val pageReady: Boolean = false, val model: String = "", val error: String? = null, val tested: Boolean = false, val nativeToolSeen: Boolean = false)

/** No service/idle polling. A native call can read only its new assistant response on the exact Lumo origin. */
object LumoSession {
    @Volatile private var web: WebView? = null
    @Volatile private var foreground = false
    @Volatile private var active: Deferred<String>? = null
    @Volatile private var nativePendingRequest: String? = null
    @Volatile private var lastReceipt: String? = null
    private var script = ""
    @Volatile var nativeTools = false; private set
    private val main by lazy { android.os.Handler(android.os.Looper.getMainLooper()) }
    private val _phase = MutableStateFlow(LumoPhase.IDLE)
    val phase: StateFlow<LumoPhase> = _phase
    private val _connection = MutableStateFlow(LumoConnection())
    val connection: StateFlow<LumoConnection> = _connection
    @Synchronized fun takeReceipt(): String? { val value = lastReceipt; lastReceipt = null; return value }
    fun rememberReceipt(id: String, text: String?, dialog: Boolean = false) {
        val receipt = LumoProtocol.receipt(id, text, dialog); lastReceipt = receipt
        val token = nativePendingRequest ?: return
        main.post {
            web?.takeIf { isLumo(it.url) }?.evaluateJavascript("window.__irisLumo && window.__irisLumo.finishTool(" + JSONObject.quote(token) + "," + JSONObject.quote(receipt) + ")", null)
            if (nativePendingRequest == token) nativePendingRequest = null
        }
    }
    fun rejectNative(reason: String) {
        val receipt = JSONObject().put("status", "not_executed").put("reason", reason).toString()
        val token = nativePendingRequest ?: return
        main.post {
            web?.takeIf { isLumo(it.url) }?.evaluateJavascript("window.__irisLumo && window.__irisLumo.finishTool(" + JSONObject.quote(token) + "," + JSONObject.quote(receipt) + ")", null)
            if (nativePendingRequest == token) nativePendingRequest = null
        }
    }
    fun clearReceipt() { lastReceipt = null }
    fun clearWebCache() { web?.clearCache(true) }
    fun reload() { cancel(); web?.loadUrl("https://lumo.proton.me/") }
    fun isLumo(url: String?): Boolean = runCatching { URI(url.orEmpty()) }.getOrNull()?.let {
        it.scheme == "https" && it.host == "lumo.proton.me" && it.port in setOf(-1, 443) && it.rawUserInfo == null
    } == true
    fun allowedPage(url: String?): Boolean = runCatching { URI(url.orEmpty()) }.getOrNull()?.let {
        it.scheme == "https" && it.host in setOf("lumo.proton.me", "account.proton.me", "accounts.proton.me") && it.port in setOf(-1,443) && it.rawUserInfo == null
    } == true
    fun attach(view: WebView, source: String, supportsNative: Boolean = false) { web = view; script = source; nativeTools = supportsNative; _connection.value = LumoConnection(); if (foreground) { view.onResume(); view.resumeTimers() } }
    fun detach(view: WebView) { if (web === view) { nativePendingRequest = null; cancel(); web = null; script = ""; nativeTools = false; _connection.value = LumoConnection() } }
    fun onForeground() { foreground = true; web?.onResume(); web?.resumeTimers() }
    fun onBackground() { nativePendingRequest = null; web?.takeIf { isLumo(it.url) }?.evaluateJavascript("window.__irisLumo && window.__irisLumo.cancel()", null); foreground = false; cancel(); web?.onPause(); web?.pauseTimers(); web?.stopLoading() }
    fun pageError(code: String) { _connection.value = LumoConnection(error = code) }
    fun pageLoaded(view: WebView) {
        if (web !== view) return
        if (!isLumo(view.url)) { _connection.value = LumoConnection(error = "connect"); return }
        view.evaluateJavascript(script) {
            if (web === view && isLumo(view.url)) view.evaluateJavascript("JSON.stringify(window.__irisLumo.status())") { raw ->
                val value = runCatching { JSONObject(JSONTokener(raw).nextValue() as String) }.getOrNull()
                if (web === view && value != null) _connection.value = _connection.value.copy(pageReady = value.optString("status") == "ready", model = value.optString("model").take(80), error = null)
            }
        }
    }
    fun cancel() { active?.cancel() }
    suspend fun ask(prompt: String, request: String): String = supervisorScope {
        if (!foreground || web == null) throw LumoUnavailable("connect")
        cancel()
        val task = async(Dispatchers.Main.immediate) {
            val view = web ?: throw LumoUnavailable("connect")
            var handedOffNative = false
            try { withTimeout(110_000) {
                _phase.value = LumoPhase.PREPARING
                nativePendingRequest = null
                if (isLumo(view.url)) evaluate(view, "window.__irisLumo && window.__irisLumo.cancel()")
                withTimeout(25_000) {
                    while (true) {
                        ensureActive()
                        if (!foreground || web !== view) throw LumoUnavailable("connect")
                        if (isLumo(view.url)) {
                            evaluate(view, script)
                            val state = json(view, "window.__irisLumo.status()")
                            if (state.optString("status") == "ready" && !state.optBoolean("busy")) {
                                _connection.value = LumoConnection(true, state.optString("model").take(80))
                                break
                            }
                        }
                        delay(400)
                    }
                }
                val start = json(view, "window.__irisLumo.start(" + JSONObject.quote(request) + "," + JSONObject.quote(prompt) + ")")
                if (start.optString("status") != "sent") throw LumoUnavailable(start.optString("status", "failed"))
                _phase.value = LumoPhase.WAITING
                while (true) {
                    delay(400)
                    if (!foreground || web !== view || !isLumo(view.url)) throw LumoUnavailable("connect")
                    val result = json(view, "window.__irisLumo.read(" + JSONObject.quote(request) + ")")
                    when (result.optString("status")) {
                        "waiting" -> Unit
                        "native_tool" -> {
                            val text = result.opt("text") as? String ?: throw LumoUnavailable("failed")
                            handedOffNative = true
                            nativePendingRequest = request
                            _connection.value = _connection.value.copy(tested = true, nativeToolSeen = true)
                            return@withTimeout text
                        }
                        "done" -> {
                            val text = result.opt("text") as? String ?: throw LumoUnavailable("failed")
                            _connection.value = _connection.value.copy(tested = true)
                            return@withTimeout text
                        }
                        else -> throw LumoUnavailable(result.optString("status", "failed"))
                    }
                }
                @Suppress("UNREACHABLE_CODE") ""
            } } finally {
                if (!handedOffNative && web === view && isLumo(view.url)) view.evaluateJavascript("window.__irisLumo && window.__irisLumo.cancel()", null)
            }
        }
        active = task
        try { task.await() }
        catch (_: TimeoutCancellationException) { throw LumoUnavailable("timeout") }
        catch (e: CancellationException) { if (currentCoroutineContext().isActive) throw LumoUnavailable("cancelled") else throw e }
        finally {
            if (active === task) {
                active = null; _phase.value = LumoPhase.IDLE

            }
        }
    }
    private suspend fun json(view: WebView, expression: String): JSONObject {
        val raw = evaluate(view, "JSON.stringify(" + expression + ")")
        return runCatching { JSONObject(JSONTokener(raw).nextValue() as String) }.getOrElse { throw LumoUnavailable("page_changed") }
    }
    private suspend fun evaluate(view: WebView, source: String): String = suspendCancellableCoroutine { c ->
        if (!foreground || web !== view || !isLumo(view.url)) { c.resume("null"); return@suspendCancellableCoroutine }
        view.evaluateJavascript(source) { result -> if (c.isActive) c.resume(result) }
    }
    suspend fun test(): Boolean {
        val request = java.util.UUID.randomUUID().toString()
        val prompt = "Return exactly this JSON and nothing else: " + JSONObject().put("request", request).put("type", "reply").put("text", "Iris connection test").toString()
        return LumoProtocol.parse(ask(prompt, request), request, emptySet()) is LumoReply.Text
    }
}
