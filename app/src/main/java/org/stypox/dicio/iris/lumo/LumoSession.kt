package org.stypox.dicio.iris.lumo

import android.webkit.WebView
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject
import org.json.JSONTokener
import java.net.URI
import kotlin.coroutines.resume

data class LumoConfiguration(val language: String, val capabilities: List<LumoCapability>)
data class LumoConversationInfo(val messages: Int = 0, val preparing: Boolean = false, val prepared: Boolean = false, val limited: Boolean = false, val restorePending: Boolean = false)

class LumoUnavailable(val code: String) : Exception(code)
enum class LumoPhase { IDLE, PREPARING, WAITING }
data class LumoConnection(val pageReady: Boolean = false, val model: String = "", val error: String? = null, val tested: Boolean = false, val nativeToolSeen: Boolean = false, val controls: LumoWebState = LumoWebState())

/** No service/idle polling. A native call can read only its new assistant response on the exact Lumo origin. */
object LumoSession {
    @Volatile private var web: WebView? = null
    /** True while the user is on a screen that has nothing to do with Lumo (settings): the page is paused so it costs the UI nothing. */
    @Volatile private var idle = false
    /** Main thread. A question wakes the page again by itself. */
    fun setIdle(value: Boolean) {
        if (idle == value) return
        idle = value
        web?.let { if (value) { it.onPause(); it.pauseTimers() } else if (foreground) { it.onResume(); it.resumeTimers() } }
    }
    @Volatile private var foreground = false
    private val requests = LumoRequestRunner()
    private val operations = LumoRequestRunner()
    private val conversation = LumoConversationState()
    private val preparation = LumoPreparation { hostScope }
    private val _timings = MutableStateFlow(LumoTimings())
    /** Durations only (no content, no credentials) of the latest cloud request. */
    val timings: StateFlow<LumoTimings> = _timings
    private val _conversationInfo = MutableStateFlow(LumoConversationInfo())
    val conversationInfo: StateFlow<LumoConversationInfo> = _conversationInfo
    private var configuration: (() -> LumoConfiguration)? = null
    private var hostScope: CoroutineScope? = null
    private var automaticPreparation: Job? = null
    private var readinessProbe: Job? = null
    private var maintenance: Job? = null
    private var maintenanceAttempted = false
    private var prepareAutomatically = true
    private var contextStamp = ""
    private var restorePreferences = true
    private var interactiveSelection = false
    private var selectionBeforeWeb: Pair<String,String>? = null
    fun beginInteractiveSelection() {
        interactiveSelection = true
        val controls=_connection.value.controls
        selectionBeforeWeb=if(controls.ready) controls.model to controls.responseMode else null
    }
    private val _resetting = MutableStateFlow(false)
    val resetting: StateFlow<Boolean> = _resetting

    private fun publishConversation(preparing: Boolean = _conversationInfo.value.preparing, prepared: Boolean = _conversationInfo.value.prepared) {
        _conversationInfo.value = LumoConversationInfo(conversation.sent, preparing, prepared, conversation.limitBlocked, _conversationInfo.value.restorePending)
    }
    fun configure(provider: (() -> LumoConfiguration)?) { configuration = provider; if (provider != null) { conversation.restoreLimit(LumoPreferences.limitedOn()); conversation.restoreCount(LumoPreferences.messageCount()); reconsiderDay(); scheduleCleanup(); if (foreground) queueAutomaticPreparation() } }
    /** [insidePreparation]: called by the running preparation job itself, which must not cancel itself. */
    private fun invalidateConversation(insidePreparation: Boolean = false) {
        conversation.invalidate()
        if (insidePreparation) preparation.resetFromInside() else preparation.invalidate()
        publishConversation(prepared = false); LumoPreferences.invalidateProposals()
    }
    private fun reconsiderDay() {
        if (conversation.retryOnLaterDay()) {
            LumoPreferences.rememberLimit(""); prepareAutomatically = true
            publishConversation(); diagnostic("provider_check_on_later_day")
        }
    }
    private fun scheduleCleanup() {
        if (!foreground || web == null || hostScope == null || maintenanceAttempted || maintenance?.isActive == true || !LumoPreferences.cleanupPending()) return
        maintenanceAttempted = true
        maintenance = hostScope?.launch {
            try { if (LumoPreferences.automaticGuestCleanup() && LumoPreferences.cleanupPending()) { preparation.cancelRunning(); operation { clearWebDataLocked(prepare = !conversation.limitBlocked) } } }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { _connection.value = _connection.value.copy(error = "cleanup") }
            finally { main.post { queueAutomaticPreparation() } }
        }
    }
    private fun queueAutomaticPreparation() {
        // As the research AI only, Lumo's chat needs no preparation: each research question starts a new chat.
        if (!assistant()) return
        if (!foreground || operations.running() || LumoPreferences.cleanupPending() || maintenance?.isActive == true || !prepareAutomatically || configuration == null || !_connection.value.pageReady || conversation.limitBlocked || _resetting.value || automaticPreparation?.isActive == true) return
        prepareAutomatically = false
        automaticPreparation = hostScope?.launch {
            try { prepareNow() }
            catch (e: CancellationException) { throw e }
            catch (e: LumoUnavailable) { _connection.value = _connection.value.copy(error = e.code) }
            catch (_: Exception) { _connection.value = _connection.value.copy(error = "bootstrap") }
        }
    }
    private suspend fun <T> operation(work: suspend () -> T): T {
        try { return operations.run(Dispatchers.Main.immediate, onIdle = { scheduleCleanup() }, work = work) }
        catch (_: TimeoutCancellationException) { throw LumoUnavailable("timeout") }
        catch (e: CancellationException) { if (currentCoroutineContext().isActive) throw LumoUnavailable("cancelled") else throw e }
    }
    /** Lumo answers conversation turns only as the assistant AI; as the research AI it gets knowledge questions alone. */
    private fun assistant() = org.stypox.dicio.iris.provider.IrisCloudPreferences.provider.value == org.stypox.dicio.iris.provider.CloudProviderId.LUMO
    private fun researcher() = org.stypox.dicio.iris.provider.IrisCloudPreferences.research.value == org.stypox.dicio.iris.provider.CloudProviderId.LUMO
    private fun authorized() = LumoPreferences.enabled.value && (assistant() || researcher()) &&
        (web?.context?.let { org.stypox.dicio.iris.provider.IrisCloudPreferences.openRouterConsent(it) } == true)
    private fun requireCloud() {
        if (!foreground || web == null) throw LumoUnavailable("connect")
        if (!authorized()) throw LumoUnavailable("disabled")
        reconsiderDay()
        if (conversation.limitBlocked) throw LumoUnavailable("limit")
        if (_resetting.value) throw LumoUnavailable("resetting")
    }
    private suspend fun readyState(): JSONObject {
        return withTimeout(20_000) {
            while (true) {
                if (!foreground) throw LumoUnavailable("connect")
                val view = web ?: throw LumoUnavailable("connect")
                if (isLumo(view.url)) {
                    evaluate(view, script)
                    val state = json(view, "window.__irisLumo.status()")
                    updateStatus(state)
                    if (state.optString("status") == "ready" && !state.optBoolean("busy")) return@withTimeout state
                } else if (allowedPage(view.url)) throw LumoUnavailable("login")
                delay(200)
            }
            @Suppress("UNREACHABLE_CODE") JSONObject()
        }
    }
    private suspend fun freshConversation() {
        requireCloud()
        val view = web ?: throw LumoUnavailable("connect")
        requests.stop(); rejectNative("new_conversation")
        evaluate(view, "window.__irisLumo && window.__irisLumo.cancel()")
        readyState()
        val requested = json(view, "window.__irisLumo.newChat()")
        if (requested.optString("status") != "requested") throw LumoUnavailable("new_chat")
        withTimeout(10_000) {
            while (true) {
                val progress = json(view, "window.__irisLumo.finishNewChat()")
                val state = readyState()
                if (progress.optString("status") == "ready" && state.optInt("messages", -1) == 0) break
                delay(200)
            }
        }
        conversation.freshChat(); LumoPreferences.rememberMessageCount(0); contextStamp = ""; clearReceipt(); invalidateConversation(insidePreparation = true)
        diagnostic("new_conversation_identity_preserved")
    }
    private suspend fun ensureBudget(reserve: Int) {
        requireCloud()
        if (conversation.needsFreshChat(reserve)) {
            if (_connection.value.controls.guest && LumoPreferences.automaticGuestCleanup()) { clearWebDataLocked(prepare = false); readyState() }
            else freshConversation()
        }
    }
    private suspend fun restoreSelection() {
        if (!restorePreferences) return
        val choice=LumoPreferences.selection()
        try {
            var pending=false
            for((kind,value) in listOf("model" to choice.first,"response" to choice.second)) {
                if(value.isNotEmpty()) {
                    val state=refresh()
                    if(!state.confirms(kind,value) && (!state.permits(kind,value) || !select(kind,value,remember=false))) pending=true
                }
            }
            restorePreferences=false
            _conversationInfo.value=_conversationInfo.value.copy(restorePending=pending)
        } catch(e:Exception) {
            restorePreferences=true
            _conversationInfo.value=_conversationInfo.value.copy(restorePending=true)
            throw e
        }
    }
    /**
     * One preparation per context key. Concurrent callers (automatic start, a user question, settings)
     * share the same job; only the job talks to the chat, so the rules are sent at most once per chat.
     */
    private suspend fun prepareLocked(config: LumoConfiguration) {
        requireCloud()
        val key = config.language + ":" + nativeTools + ":" + config.capabilities.joinToString("|") { it.id + ":" + it.example }
        preparation.ensure(key) { freshChatNeeded ->
            val started = android.os.SystemClock.elapsedRealtime()
            publishConversation(preparing = true)
            try {
                requireCloud()
                // An earlier rules message may still sit, unconfirmed, in this chat: never append a second copy.
                if (freshChatNeeded) { diagnostic("fresh_chat_after_unconfirmed_rules"); freshConversation() }
                ensureBudget(2); readyState(); restoreSelection()
                if (_conversationInfo.value.restorePending) throw LumoUnavailable("selection")
                if (conversation.ready(key, contextStamp)) return@ensure
                // No rules message any more: Lumo refuses a chat message that sets up another assistant's protocol or persona
                // ("Ich bin Lumo und bleibe Lumo"), and that refusal left Iris without an answer. Lumo's chat is a web page, not
                // an API: it gets plain questions (see plan) and this only marks the chat as Iris's.
                val request = java.util.UUID.randomUUID().toString()
                val view = web ?: throw LumoUnavailable("connect")
                val marked = json(view, "window.__irisLumo.markPrepared(" + JSONObject.quote(request) + ")")
                if (marked.optString("status") != "ready") throw LumoUnavailable("bootstrap")
                contextStamp = request; conversation.prepared(key, request)
                publishConversation(prepared = true)
                _timings.value = _timings.value.copy(prepareMs = android.os.SystemClock.elapsedRealtime() - started)
                diagnostic("conversation_prepared_ms_" + (android.os.SystemClock.elapsedRealtime() - started))
            } finally { publishConversation(preparing = false) }
        }
    }
    /** Apply the saved choice atomically against other session operations; unavailable choices remain pending. */
    suspend fun applySavedSelection(): Boolean = operation {
        preparation.cancelRunning()
        invalidateConversation()
        restorePreferences = true
        restoreSelection()
        val applied = !_conversationInfo.value.restorePending
        if (applied) { prepareAutomatically = true; main.post { queueAutomaticPreparation() } }
        applied
    }
    suspend fun prepareNow() = operation {
        val config = configuration?.invoke() ?: throw LumoUnavailable("connect")
        prepareLocked(config)
    }
    suspend fun plan(input: String, language: String, capabilities: List<LumoCapability>, receipt: String?, persona: String = "", currentInfo: Boolean = false, knowledge: Boolean = false): LumoReply {
        // The page may still be starting (first question right after the app opened): wait for it instead of failing at once.
        if (web == null || !foreground) kotlinx.coroutines.withTimeoutOrNull(15_000) { while (web == null || !foreground) kotlinx.coroutines.delay(100) }
        withContext(Dispatchers.Main.immediate) { setIdle(false); prepareAutomatically = false }
        if (LumoPreferences.cleanupPending()) { scheduleCleanup(); maintenance?.join(); if (LumoPreferences.cleanupPending()) throw LumoUnavailable("resetting") }
        return operation {
            requireCloud()
            // Current events need a real web search. Without one, say so instead of asking the model to guess.
            if (currentInfo && !_connection.value.controls.search) throw LumoUnavailable("no_search")
            val queued = android.os.SystemClock.elapsedRealtime()
            _timings.value = LumoTimings()
            // A user question waits for the shared preparation; it never cancels or repeats it.
            preparation.joinRunning(); ensureBudget(3)
            prepareLocked(LumoConfiguration(language, capabilities))
            _timings.value = _timings.value.copy(waitForPreparationMs = android.os.SystemClock.elapsedRealtime() - queued)
            // A plain question in the user's voice: no Iris protocol, no persona, no phone tools (those stay with the local
            // assistant). The memory goes along once, in a chat's first message.
            val memory = if (conversation.sent == 0) org.stypox.dicio.iris.memory.MemoryContext.current() else ""
            val prompt = if (knowledge) uniffi.iris_ffi.researchPrompt(language, input) else uniffi.iris_ffi.researchChat(language, input, memory)
            val id = "iris-" + java.util.UUID.randomUUID().toString().take(8)
            val raw = ask("$prompt\n\n($id)", id, search = currentInfo)
            LumoReply.Text(uniffi.iris_ffi.researchClean(raw) ?: throw LumoProtocolException("invalid_text"))
        }
    }
    /** One plain exchange outside the Iris protocol (tidying up entries): the answer text as Lumo gives it. */
    suspend fun askText(prompt: String): String {
        if (web == null || !foreground) kotlinx.coroutines.withTimeoutOrNull(15_000) { while (web == null || !foreground) kotlinx.coroutines.delay(100) }
        return operation {
            requireCloud()
            preparation.joinRunning(); ensureBudget(1)
            // The page finds its own message by this id (iris-lumo.js read()); without it the reply is never picked up.
            val id = "iris-text-" + java.util.UUID.randomUUID().toString().take(8)
            ask("Answer with one JSON code block only.\n\n$prompt\n\n($id)", id)
        }
    }

    /**
     * A research question as the research AI: a new chat (no rules, no earlier context), the chosen model and mode, the web
     * search where Lumo offers it, and the bare [prompt]. Afterwards the assistant's chat is prepared anew when it is needed.
     */
    suspend fun research(prompt: String, choice: LumoChoice?): String {
        if (web == null || !foreground) kotlinx.coroutines.withTimeoutOrNull(15_000) { while (web == null || !foreground) kotlinx.coroutines.delay(100) }
        withContext(Dispatchers.Main.immediate) { setIdle(false) }
        if (LumoPreferences.cleanupPending()) { scheduleCleanup(); maintenance?.join(); if (LumoPreferences.cleanupPending()) throw LumoUnavailable("resetting") }
        return operation {
            requireCloud()
            preparation.cancelRunning()
            readyState()
            if (_connection.value.controls.guest && LumoPreferences.automaticGuestCleanup() && conversation.needsFreshChat(1)) { clearWebDataLocked(prepare = false); readyState() }
            else if (conversation.sent > 0) freshConversation()
            if (choice != null) {
                for ((kind, value) in listOf("model" to choice.model, "response" to choice.response)) {
                    val state = refresh()
                    if (!state.confirms(kind, value) && !(state.permits(kind, value) && select(kind, value, remember = false))) diagnostic("research_selection_unavailable_$kind")
                }
                // the assistant's own model and mode come back before its next turn
                restorePreferences = true
            }
            // The page finds its own message by this id (iris-lumo.js read()).
            val id = "iris-research-" + java.util.UUID.randomUUID().toString().take(8)
            val search = _connection.value.controls.search
            diagnostic("research_sent_search_$search")
            ask("$prompt\n\n($id)", id, search = search)
        }
    }

    /** Optional: lets the app save a memory update from the finished conversation before a new one starts. */
    @Volatile var beforeReset: (suspend () -> Unit)? = null
    suspend fun newConversation() {
        beforeReset?.let { hook -> try { kotlinx.coroutines.withTimeoutOrNull(25_000) { hook() } } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { } }
        preparation.cancelRunning(); cancel()
        operation {
            readyState()
            if (_connection.value.controls.guest && LumoPreferences.automaticGuestCleanup()) { clearWebDataLocked(prepare = false); readyState() }
            else freshConversation()
            configuration?.invoke()?.let { prepareLocked(it) }
        }
    }
    fun allowUserRetry() { conversation.userRetry(); LumoPreferences.rememberLimit(""); publishConversation(); _connection.value = _connection.value.copy(error = null) }
    suspend fun clearLocalWebData() {
        abortAll(); automaticPreparation?.join()
        operation { clearWebDataLocked(prepare = true) }
    }
    private suspend fun clearWebDataLocked(prepare: Boolean) {
        if (!foreground) throw LumoUnavailable("connect")
        _resetting.value = true
        LumoPreferences.setCleanupPending(true) // if the process ends now, the next start finishes the cleanup
        try {
            val view = web
            invalidateConversation(insidePreparation = true); clearReceipt(); restorePreferences = true
            if (view != null) {
                view.stopLoading(); view.loadUrl("about:blank")
                withTimeout(5_000) { while (view.url != "about:blank" || view.progress < 100) { if (!foreground) throw LumoUnavailable("connect"); delay(50) } }
                view.clearCache(true)
            }
            clearBrowsingData() // returns only after cookies and web storage are really gone
            conversation.freshChat(); LumoPreferences.rememberMessageCount(0); publishConversation(prepared = false)
            LumoPreferences.setCleanupPending(false)
            prepareAutomatically = prepare && !conversation.limitBlocked && authorized()
            if (foreground && authorized()) view?.loadUrl("https://lumo.proton.me/")
        } finally { _resetting.value = false }
    }
    /**
     * Cookies, local storage and caches of the embedded web client. The new session must not load before
     * deletion finished: WebStorage.deleteAllData() has no callback, WebStorageCompat.deleteBrowsingData does.
     */
    private suspend fun clearBrowsingData() {
        val storage = android.webkit.WebStorage.getInstance()
        val cookies = android.webkit.CookieManager.getInstance()
        val modern = androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.DELETE_BROWSING_DATA)
        withTimeout(10_000) {
            if (modern) suspendCancellableCoroutine<Unit> { c -> androidx.webkit.WebStorageCompat.deleteBrowsingData(storage) { if (c.isActive) c.resume(Unit) } }
            suspendCancellableCoroutine<Unit> { c -> cookies.removeAllCookies { cookies.flush(); if (c.isActive) c.resume(Unit) } }
            if (!modern) { storage.deleteAllData(); delay(400) } // legacy API: no completion callback, give the deletion time
        }
        diagnostic(if (modern) "web_data_cleared_confirmed" else "web_data_cleared_legacy")
    }
    @Volatile private var nativePendingRequest: String? = null
    @Volatile private var lastReceipt: String? = null
    private var script = ""
    @Volatile var nativeTools = false; private set
    private val main by lazy { android.os.Handler(android.os.Looper.getMainLooper()) }
    private val _phase = MutableStateFlow(LumoPhase.IDLE)
    val phase: StateFlow<LumoPhase> = _phase
    private val _elapsedSeconds = MutableStateFlow(0)
    val elapsedSeconds: StateFlow<Int> = _elapsedSeconds
    var closePopup: (() -> Boolean)? = null
    private fun diagnostic(event: String) { app.iris.log.IrisLog.d("Lumo", event) }
    private fun updateStatus(value: JSONObject) {
        val controls = LumoWebState.from(value)
        if(interactiveSelection && controls.ready && selectionBeforeWeb==null) selectionBeforeWeb=controls.model to controls.responseMode
        if (controls.ready && LumoPreferences.selection() == ("" to "")) LumoPreferences.rememberSelection(controls.model, controls.responseMode)
        val freshStamp = value.optString("context")
        when (LumoContextVerdict.decide(contextStamp, freshStamp, value.optInt("messages", -1), conversation.sent)) {
            LumoContextVerdict.Verdict.KEEP -> contextStamp = freshStamp.ifEmpty { contextStamp }
            LumoContextVerdict.Verdict.REMARK -> {
                // Same chat, the single-page app only changed its path: re-adopt, do not send the rules again.
                web?.takeIf { isLumo(it.url) }?.evaluateJavascript("window.__irisLumo && window.__irisLumo.markPrepared(" + JSONObject.quote(contextStamp) + ")", null)
                diagnostic("context_readopted")
            }
            LumoContextVerdict.Verdict.INVALID -> { invalidateConversation(insidePreparation = preparation.running); contextStamp = freshStamp }
        }
        _connection.value = _connection.value.copy(pageReady = controls.ready, model = controls.model, controls = controls, error = null)
        if (controls.ready && !controls.guest) LumoPreferences.setCleanupPending(false)
        if (controls.ready) scheduleCleanup()
    }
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
    fun reload() { abortAll(); invalidateConversation(); restorePreferences = true; prepareAutomatically = true; _connection.value = LumoConnection(); web?.loadUrl("https://lumo.proton.me/"); diagnostic("reload") }
    fun openLogin() { LumoPreferences.setCleanupPending(false); abortAll(); invalidateConversation(); restorePreferences = true; prepareAutomatically = true; closePopup?.invoke(); _connection.value = LumoConnection(error = "login"); web?.loadUrl("https://account.proton.me/lumo"); diagnostic("login_opened") }
    fun goBack(): Boolean {
        if (closePopup?.invoke() == true) return true
        val view = web ?: return false
        return if (view.canGoBack()) { view.goBack(); true } else false
    }
    suspend fun refresh(): LumoWebState = withContext(Dispatchers.Main.immediate) {
        val view = web ?: throw LumoUnavailable("connect")
        if (!foreground) throw LumoUnavailable("connect")
        if (!isLumo(view.url)) throw LumoUnavailable("login")
        try { withTimeout(5_000) { evaluate(view, script); val value = json(view, "window.__irisLumo.status()"); updateStatus(value); _connection.value.controls } }
        catch (_: TimeoutCancellationException) { throw LumoUnavailable("timeout") }
    }
    suspend fun select(kind: String, value: String, remember: Boolean = true): Boolean = withContext(Dispatchers.Main.immediate) {
        val view = web ?: throw LumoUnavailable("connect")
        try { withTimeout(7_000) {
        val before = refresh()
        if (!before.permits(kind, value)) return@withTimeout false
        if (json(view, "window.__irisLumo.select(" + JSONObject.quote(kind) + "," + JSONObject.quote(value) + ")").optString("status") != "requested") return@withTimeout false
        repeat(30) {
            delay(100)
            val state = refresh()
            if (state.confirms(kind, value)) { if (remember) { LumoPreferences.rememberSelection(state.model, state.responseMode); invalidateConversation(); prepareAutomatically = true; queueAutomaticPreparation() }; diagnostic("selection_confirmed_$kind"); return@withTimeout true }
        }
        diagnostic("selection_not_confirmed_$kind"); false
        } } catch (_: TimeoutCancellationException) { throw LumoUnavailable("timeout") }
    }
    fun isLumo(url: String?): Boolean = runCatching { URI(url.orEmpty()) }.getOrNull()?.let {
        it.scheme == "https" && it.host == "lumo.proton.me" && it.port in setOf(-1, 443) && it.rawUserInfo == null
    } == true
    fun allowedPage(url: String?): Boolean = runCatching { URI(url.orEmpty()) }.getOrNull()?.let {
        it.scheme == "https" && it.host in setOf("lumo.proton.me", "account.proton.me", "accounts.proton.me") && it.port in setOf(-1,443) && it.rawUserInfo == null
    } == true
    fun attach(view: WebView, source: String, supportsNative: Boolean = false) { maintenanceAttempted = false; hostScope?.cancel(); hostScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate); invalidateConversation(); restorePreferences = true; prepareAutomatically = true; web = view; script = source; nativeTools = supportsNative; _connection.value = LumoConnection(); if (foreground && !idle) { view.onResume(); view.resumeTimers() } }
    fun detach(view: WebView) { if (web === view) { nativePendingRequest = null; cancel(); hostScope?.cancel(); hostScope = null; web = null; script = ""; nativeTools = false; _connection.value = LumoConnection() } }
    fun onForeground() {
        foreground = true; maintenanceAttempted = false; reconsiderDay()
        if (!idle) { web?.onResume(); web?.resumeTimers() }
        if (LumoPreferences.cleanupPending()) scheduleCleanup()
        else web?.let { if (it.url == "about:blank" && LumoPreferences.enabled.value) it.loadUrl("https://lumo.proton.me/") else pageLoaded(it) }
    }
    fun onBackground() {
        foreground = false; maintenance?.cancel(); readinessProbe?.cancel(); abortAll()
        web?.onPause(); web?.pauseTimers(); web?.stopLoading(); diagnostic("background_paused")
    }
    // A page load during a running preparation is usually its own reload (cleared web data); it must not cancel itself.
    fun pageLoading() { readinessProbe?.cancel(); invalidateConversation(insidePreparation = preparation.running); _connection.value = LumoConnection(error = "loading"); diagnostic("page_loading") }
    fun pageError(code: String) { _connection.value = LumoConnection(error = code); diagnostic("page_error_$code") }
    fun pageLoaded(view: WebView, captureSelection: Boolean = false) {
        if (web !== view) return
        if (!isLumo(view.url)) { if (allowedPage(view.url)) LumoPreferences.setCleanupPending(false); _connection.value = LumoConnection(error = "login"); diagnostic("account_page"); return }
        view.evaluateJavascript(script) {
            if (web === view && isLumo(view.url)) view.evaluateJavascript("JSON.stringify(window.__irisLumo.status())") { raw ->
                val value = runCatching { JSONObject(JSONTokener(raw).nextValue() as String) }.getOrNull()
                if (web === view && value != null) { updateStatus(value); if (captureSelection && _connection.value.controls.ready) {
                    val c=_connection.value.controls; val stored=LumoPreferences.selection()
                    if(LumoSelectionChange.rememberFromWeb(stored,selectionBeforeWeb,c.model to c.responseMode)) {
                        LumoPreferences.rememberSelection(c.model,c.responseMode);invalidateConversation();prepareAutomatically=true
                    }
                    interactiveSelection=false;selectionBeforeWeb=null
                }; diagnostic("page_loaded_ready_${_connection.value.pageReady}_api_${value.optBoolean("hasApi")}_composer_${value.optBoolean("hasComposer")}_guest_${value.optBoolean("guest")}_dialogs_${value.optInt("dialogs")}"); queueAutomaticPreparation()
                    if (!value.optString("status").equals("ready") && prepareAutomatically && readinessProbe?.isActive != true && !_resetting.value) {
                        readinessProbe = hostScope?.launch {
                            try { readyState(); diagnostic("page_ready_after_wait"); queueAutomaticPreparation() }
                            catch (e: CancellationException) { throw e }
                            catch (e: Exception) { diagnostic("page_not_ready_" + ((e as? LumoUnavailable)?.code ?: e.javaClass.simpleName)) /* Explicit interaction can retry; never poll in idle. */ }
                        }
                    }
                }
            }
        }
    }
    /** A new utterance replaces a pending cloud question at once (local commands never wait for Lumo); the shared preparation and a running cleanup continue. */
    fun cancelForNewInput() { if (maintenance?.isActive != true) cancel() }
    /** Navigation/new input: stops a user request but never the shared preparation (the active request may be its rules message). */
    fun cancel() { automaticPreparation?.cancel(); operations.stop(); if (!preparation.running && requests.stop()) diagnostic("request_cancelled") }
    /** The user pressed Stop: this also ends a running preparation. */
    fun stop() { preparation.cancelRunning(); cancel() }
    fun abortAll() {
        preparation.cancelRunning(); cancel(); nativePendingRequest = null
        web?.takeIf { isLumo(it.url) }?.evaluateJavascript("window.__irisLumo && window.__irisLumo.cancel()", null)
    }
    suspend fun ask(prompt: String, request: String, onSent: () -> Unit = {}, search: Boolean = false): String {
        requireCloud()
        diagnostic("request_entered")
        try { return requests.run(Dispatchers.Main.immediate, onIdle = {
            _phase.value = LumoPhase.IDLE; _elapsedSeconds.value = 0
        }) {
            val view = web ?: throw LumoUnavailable("connect")
            var handedOffNative = false
            val startedAt = android.os.SystemClock.elapsedRealtime()
            var lastDiagnosticSecond = -1
            diagnostic("request_preparing")
            try { withTimeout(80_000) {
                _phase.value = LumoPhase.PREPARING
                _elapsedSeconds.value = 0
                nativePendingRequest = null
                if (isLumo(view.url)) evaluate(view, "window.__irisLumo && window.__irisLumo.cancel()")
                withTimeout(20_000) {
                    while (true) {
                        ensureActive()
                        if (!foreground || web !== view) throw LumoUnavailable("connect")
                        _elapsedSeconds.value = ((android.os.SystemClock.elapsedRealtime() - startedAt) / 1000).toInt()
                        if (web === view && !isLumo(view.url) && allowedPage(view.url)) throw LumoUnavailable("login")
                        if (isLumo(view.url)) {
                            evaluate(view, script)
                            val state = json(view, "window.__irisLumo.status()")
                            if (state.optString("status") == "ready" && !state.optBoolean("busy")) {
                                updateStatus(state)
                                break
                            }
                        }
                        delay(400)
                    }
                }
                val start = json(view, "window.__irisLumo.start(" + JSONObject.quote(request) + "," + JSONObject.quote(prompt) + "," + search + ")")
                if (start.optString("status") != "sent") throw LumoUnavailable(start.optString("status", "failed"))
                _phase.value = LumoPhase.WAITING
                val sentAt = android.os.SystemClock.elapsedRealtime()
                _timings.value = _timings.value.copy(sendMs = sentAt - startedAt)
                onSent()
                conversation.sent(); LumoPreferences.rememberMessageCount(conversation.sent); publishConversation()
                diagnostic("request_sent"); diagnostic("request_prompt_chars_${prompt.length}")
                while (true) {
                    delay(400)
                    _elapsedSeconds.value = ((android.os.SystemClock.elapsedRealtime() - startedAt) / 1000).toInt()
                    if (_elapsedSeconds.value in setOf(10, 20, 40, 60) && _elapsedSeconds.value != lastDiagnosticSecond) { lastDiagnosticSecond = _elapsedSeconds.value; diagnostic("request_wait_${lastDiagnosticSecond}s") }
                    if (!foreground || web !== view || !isLumo(view.url)) throw LumoUnavailable("connect")
                    val result = json(view, "window.__irisLumo.read(" + JSONObject.quote(request) + ")")
                    when (result.optString("status")) {
                        "waiting" -> Unit
                        "native_tool" -> {
                            _timings.value = _timings.value.copy(answerMs = android.os.SystemClock.elapsedRealtime() - sentAt)
                            val text = result.opt("text") as? String ?: throw LumoUnavailable("failed")
                            diagnostic("native_tool_received")
                            handedOffNative = true
                            nativePendingRequest = request
                            _connection.value = _connection.value.copy(tested = true, nativeToolSeen = true)
                            return@withTimeout text
                        }
                        "done" -> {
                            _timings.value = _timings.value.copy(answerMs = android.os.SystemClock.elapsedRealtime() - sentAt)
                            diagnostic("model_reply_received_ms_" + (android.os.SystemClock.elapsedRealtime() - sentAt))
                            val text = result.opt("text") as? String ?: throw LumoUnavailable("failed")
                            _connection.value = _connection.value.copy(tested = true)
                            return@withTimeout text
                        }
                        else -> {
                            val code = result.optString("status").takeIf { it in setOf("not_sent", "provider_error", "limit", "oversized", "connect", "cancelled") } ?: "failed"
                            if (code == "limit") { conversation.hitLimit(); LumoPreferences.rememberLimit(conversation.limitedOn.toString());
                                if (_connection.value.controls.guest && LumoPreferences.automaticGuestCleanup()) LumoPreferences.setCleanupPending(true)
                                publishConversation(); _connection.value = _connection.value.copy(error = "limit") }; diagnostic("request_error_$code"); throw LumoUnavailable(code)
                        }
                    }
                }
                @Suppress("UNREACHABLE_CODE") ""
            } } finally {
                if (!handedOffNative && web === view && isLumo(view.url)) view.evaluateJavascript("window.__irisLumo && window.__irisLumo.cancel()", null)
            }
        }
        } catch (_: TimeoutCancellationException) { diagnostic("request_timeout"); throw LumoUnavailable("timeout") }
        catch (e: CancellationException) { if (currentCoroutineContext().isActive) throw LumoUnavailable("cancelled") else throw e }
    }
    private suspend fun json(view: WebView, expression: String): JSONObject {
        val raw = evaluate(view, "JSON.stringify(" + expression + ")")
        return runCatching { JSONObject(JSONTokener(raw).nextValue() as String) }.getOrElse { diagnostic("invalid_adapter_result"); throw LumoUnavailable("page_changed") }
    }
    private suspend fun evaluate(view: WebView, source: String): String = suspendCancellableCoroutine { c ->
        if (!foreground || web !== view || !isLumo(view.url)) { c.resume("null"); return@suspendCancellableCoroutine }
        view.evaluateJavascript(source) { result -> if (c.isActive) c.resume(result) }
    }
    /**
     * Verifies that the web client is ready and the rules were confirmed by a real model reply. It sends NO extra
     * message: a separate test prompt used to consume a request and pollute the conversation context.
     */
    suspend fun test(): Boolean = operation {
        requireCloud()
        val config = configuration?.invoke() ?: throw LumoUnavailable("connect")
        prepareLocked(config) // does nothing when already prepared; otherwise the single rules reply is the test
        _connection.value = _connection.value.copy(tested = true)
        true
    }
}
