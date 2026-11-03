package org.stypox.dicio.iris.ui

import android.content.Intent
import android.net.http.SslError
import android.view.View
import android.webkit.*
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.stypox.dicio.iris.lumo.*

@Composable fun IrisLumoSettings(onConnect: () -> Unit) {
    val context = LocalContext.current
    val enabled by LumoPreferences.enabled.collectAsStateWithLifecycle()
    val connection by LumoSession.connection.collectAsStateWithLifecycle()
    val phase by LumoSession.phase.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val english = context.resources.configuration.locales[0].language == "en"
    fun messageText(de: String, en: String) = if (english) en else de
    var consent by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(label("Lumo von Proton", "Lumo by Proton"), style = MaterialTheme.typography.headlineSmall)
        Text(label("Optionaler Cloud-Modus: Lumo versteht deine Fragen und fordert vorhandene Iris-Funktionen an. STT und TTS bleiben lokal. Ohne Aktivierung arbeitet Iris wie bisher.", "Optional cloud mode: Lumo understands questions and requests existing Iris functions. STT and TTS stay local. Iris works as before when disabled."))
        Text(label("Deine Texteingaben gehen an Lumo, auch darin genannte Namen. Kontakte, Termininhalte und Benachrichtigungstexte werden nicht als Ergebnisse übertragen. Andere lokale Antworttexte können als Funktionsresultat und Gesprächskontext an Lumo übertragen werden. Protons Sitzung bleibt im privaten Browserbereich dieser App.", "Your typed or transcribed input goes to Lumo, including names in questions. Contact, calendar and notification contents are not sent as results. Other local answers may be sent to Lumo as function results and conversation context. Proton's session stays in this app's private browser storage."))
        Text(label("Inoffizielle Iris-Anbindung an den echten Lumo-Webclient, kein öffentlicher API-Vertrag. Anmeldung, verfügbare Modelle, Quoten und Bedingungen werden von Proton bestimmt. Keine Umgehung von Limits. Iris-Aktionen werden lokal geprüft; zusätzliche Bestätigungen bleiben sichtbar.", "Unofficial Iris integration with the real Lumo web client, no public API contract. Proton controls login, available models, quotas and terms. No limit bypass. Iris checks actions locally and retains visible confirmations."))
        if (!enabled) {
            Row { Checkbox(consent, { consent = it }); Text(label("Ich möchte meine Texteingaben an Lumo senden.", "I want to send my text input to Lumo."), Modifier.padding(top = 12.dp)) }
            Button(enabled = consent, onClick = { LumoPreferences.setEnabled(context, true); onConnect() }) { Text(label("Lumo aktivieren und verbinden", "Enable and connect Lumo")) }
        } else {
            OutlinedButton(onClick = onConnect) { Text(label("Lumo öffnen / anmelden / Modell wählen", "Open Lumo / sign in / choose model")) }
            Text(if (connection.tested) label("Eine Modellantwort wurde empfangen.", "A model response was received.") else if (connection.pageReady) label("Webclient geladen; Modellantwort noch nicht getestet.", "Web client loaded; model response not yet tested.") else label("Verbindung noch nicht bereit. Lumo öffnen.", "Connection not ready. Open Lumo."))
            if (connection.nativeToolSeen) Text(label("Natives Lumo-Tool-Calling wurde empfangen.", "Native Lumo tool calling was received."))
            if (connection.model.isNotBlank()) Text(label("Webclient-Modell: ", "Web client model: ") + connection.model)
            OutlinedButton(enabled = phase == LumoPhase.IDLE, onClick = { scope.launch { message = try { if (LumoSession.test()) messageText("Modellantwort bestätigt.", "Model response verified.") else messageText("Antwortformat nicht nutzbar.", "Unusable response format.") } catch (_: Exception) { messageText("Verbindung fehlgeschlagen. Lumo öffnen und normalen Textchat prüfen.", "Connection failed. Open Lumo and check normal text chat.") } } }) { Text(label("Verbindung testen · sendet Testtext", "Test connection · sends test text")) }
            TextButton(onClick = { LumoSession.reload(); onConnect() }) { Text(label("Lumo-Seite neu laden", "Reload Lumo page")) }
            TextButton(onClick = { LumoPreferences.setEnabled(context, false); message = "" }) { Text(label("Cloud-Modus deaktivieren", "Disable cloud mode")) }
        }
        if (message.isNotBlank()) Text(message)
        Text(label("Normalen Lumo-Textchat ohne Dateianhänge oder Bildmodus verwenden. Wetter wird immer aus Breezy gelesen, nicht per Lumo-Websuche. Ein Funktionsaufruf bedeutet noch keinen bestätigten Erfolg.", "Use normal Lumo text chat without file attachments or image mode. Weather always comes from Breezy, not Lumo web search. A requested action is not a verified completion."))
        TextButton(onClick = {
            LumoSession.clearWebCache()
            LumoPreferences.setEnabled(context, false)
            CookieManager.getInstance().removeAllCookies { CookieManager.getInstance().flush() }
            WebStorage.getInstance().deleteAllData()
            message = if (context.resources.configuration.locales[0].language == "en") "Local web session cleared." else "Lokale Web-Sitzung gelöscht."
        }) { Text(label("Abmelden und lokale Lumo-Webdaten löschen", "Sign out and clear local Lumo web data")) }
        TextButton(onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, "https://lumo.proton.me/".toUri())) }) { Text(label("Lumo im externen Browser ansehen", "View Lumo in external browser")) }
    }
}

/** One measured foreground host, behind the native chat with input/accessibility disabled when hidden. */
@Composable fun IrisLumoHost(showPage: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val view = remember {
        WebView(context).apply {
            WebView.setWebContentsDebuggingEnabled(false)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.javaScriptCanOpenWindowsAutomatically = false
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(message: ConsoleMessage?) = true // Proton can log prompt text; keep it out of Logcat.
                override fun onPermissionRequest(request: PermissionRequest) { request.deny() }
            }
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    if (!request.isForMainFrame) return false
                    if (LumoSession.allowedPage(request.url.toString())) return false
                    if (request.hasGesture() && request.url.scheme == "https") runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, request.url)) }
                    return true
                }
                override fun onPageFinished(view: WebView, url: String) { LumoSession.pageLoaded(view) }
                override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) { handler.cancel(); LumoSession.pageError("tls") }
                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) { if (request.isForMainFrame) LumoSession.pageError("network") }
                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean { LumoSession.detach(view); LumoSession.pageError("renderer"); return true }
            }
            val native = WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
            if (native) WebViewCompat.addDocumentStartJavaScript(this, context.assets.open("iris-lumo-native.js").bufferedReader().use { it.readText() }, setOf("https://lumo.proton.me"))
            LumoSession.attach(this, context.assets.open("iris-lumo.js").bufferedReader().use { it.readText() }, native)
            loadUrl("https://lumo.proton.me/")
        }
    }
    DisposableEffect(view) { onDispose { LumoSession.detach(view); view.stopLoading(); view.removeAllViews(); view.destroy() } }
    LaunchedEffect(showPage) { if (!showPage) LumoSession.pageLoaded(view) }
    AndroidView(factory = { view }, modifier = modifier, update = {
        it.visibility = View.VISIBLE
        it.alpha = if (showPage) 1f else 0f
        it.isEnabled = showPage
        it.isFocusable = showPage
        it.isFocusableInTouchMode = showPage
        it.importantForAccessibility = if (showPage) View.IMPORTANT_FOR_ACCESSIBILITY_AUTO else View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    })
}
