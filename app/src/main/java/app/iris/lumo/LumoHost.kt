package app.iris.lumo

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.http.SslError
import android.os.Message
import android.view.MotionEvent
import android.view.View
import android.webkit.*
import android.widget.FrameLayout
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.graphics.graphicsLayer
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.stypox.dicio.iris.lumo.LumoSession
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** Keep a normally rendered page underneath the opaque native chat, with no hidden input/focus.
 * Alpha=0 can suppress WebView rendering work; the native composer also needs live React handlers.
 * Both the Android container and Compose clip the website/popups to the Scaffold content rectangle.
 */
@Composable fun LumoHost(showPage: Boolean, modifier: Modifier = Modifier) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val state by lifecycle.currentStateFlow.collectAsStateWithLifecycle(minActiveState = Lifecycle.State.CREATED)
    // A translucent overlay leaves Main STARTED underneath: it must not keep a competing live web host.
    if (!state.isAtLeast(Lifecycle.State.RESUMED)) return
    val context = LocalContext.current
    val container = remember { LumoWebContainer(context) }
    DisposableEffect(container) { onDispose { container.dispose() } }
    var wasShown by remember { mutableStateOf(false) }
    LaunchedEffect(showPage) { if (showPage) { wasShown = true; LumoSession.beginInteractiveSelection() } else LumoSession.pageLoaded(container.main, captureSelection = wasShown) }
    AndroidView(factory = { container }, modifier = modifier.clipToBounds().graphicsLayer { alpha = if (showPage) 1f else 0f }, update = { it.setInteractive(showPage) })
}

private class LumoWebContainer(context: Context) : FrameLayout(context) {
    var main: WebView = createView(false); private set
    private var popup: WebView? = null
    private var interactive = false
    private var disposed = false
    private var mainLost = false
    private val closeWindow: () -> Boolean = { closePopup() }

    init {
        clipChildren = true; clipToPadding = true
        // Scaffold already positions this container inside the system bars and Iris toolbar.
        ViewCompat.setOnApplyWindowInsetsListener(this) { _, _ -> WindowInsetsCompat.CONSUMED }
        addView(main, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        attachMain()
        LumoSession.closePopup = closeWindow
    }

    private fun attachMain() {
        val native = WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
        if (native) WebViewCompat.addDocumentStartJavaScript(main, context.assets.open("iris-lumo-native.js").bufferedReader().use { it.readText() }, setOf("https://lumo.proton.me"))
        LumoSession.attach(main, context.assets.open("iris-lumo.js").bufferedReader().use { it.readText() }, native)
        main.loadUrl("https://lumo.proton.me/")
    }

    fun setInteractive(value: Boolean) {
        recoverMainIfVisible()
        if (interactive && !value) { closePopup(); clearFocus(); main.clearFocus() }
        interactive = value
        descendantFocusability = if (value) FOCUS_AFTER_DESCENDANTS else FOCUS_BLOCK_DESCENDANTS
        importantForAccessibility = if (value) View.IMPORTANT_FOR_ACCESSIBILITY_AUTO else View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        // Do not disable, hide or make the WebView transparent. The native chat covers it.
        main.isFocusable = value; main.isFocusableInTouchMode = value
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == View.VISIBLE) post { recoverMainIfVisible() }
    }

    private fun recoverMainIfVisible() {
        if (disposed || !mainLost || !isAttachedToWindow || windowVisibility != View.VISIBLE) return
        mainLost = false
        main = createView(false)
        addView(main, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        attachMain()
        setInteractive(interactive)
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean = !interactive || super.onInterceptTouchEvent(event)

    private fun closePopup(): Boolean {
        val child = popup ?: return false
        popup = null; removeView(child); child.stopLoading(); child.destroy()
        LumoSession.pageLoaded(main)
        return true
    }

    private fun createView(child: Boolean): WebView = WebView(context).apply {
        WebView.setWebContentsDebuggingEnabled(false)
        settings.javaScriptEnabled = true; settings.domStorageEnabled = true
        settings.allowFileAccess = false; settings.allowContentAccess = false
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        settings.javaScriptCanOpenWindowsAutomatically = false
        settings.setSupportMultipleWindows(!child)
        CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
        webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(message: ConsoleMessage?) = true // Never log webpage prompts/tokens.
            override fun onPermissionRequest(request: PermissionRequest) { request.deny() }
            override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message): Boolean {
                if (child || !interactive || !isUserGesture || disposed) return false
                closePopup()
                val transport = resultMsg.obj as? WebView.WebViewTransport ?: return false
                val target = createView(true)
                popup = target
                addView(target, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
                transport.webView = target; resultMsg.sendToTarget()
                return true
            }
            override fun onCloseWindow(window: WebView) { if (popup === window) closePopup() }
        }
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                if (!request.isForMainFrame) return false
                if (LumoSession.allowedPage(request.url.toString())) return false
                if (request.hasGesture() && interactive && request.url.scheme == "https") runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, request.url)) }
                return true
            }
            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) { if (!child) LumoSession.pageLoading() }
            override fun onPageFinished(view: WebView, url: String) { if (!child) LumoSession.pageLoaded(view) }
            override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) { handler.cancel(); LumoSession.pageError("tls") }
            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) { if (request.isForMainFrame) LumoSession.pageError("network") }
            override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) { if (request.isForMainFrame) LumoSession.pageError("http_${response.statusCode}") }
            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                if (child) closePopup() else {
                    mainLost = true
                    LumoSession.detach(view); removeView(view); view.destroy()
                    LumoSession.pageError("renderer")
                    // A fresh view retains the standard private cookie store without extracting it.
                    post { recoverMainIfVisible() }
                }
                return true
            }
        }
    }

    fun dispose() {
        disposed = true
        if (LumoSession.closePopup === closeWindow) LumoSession.closePopup = null
        closePopup(); LumoSession.detach(main); removeAllViews()
        if (!mainLost) { main.stopLoading(); main.destroy() }
    }
}
