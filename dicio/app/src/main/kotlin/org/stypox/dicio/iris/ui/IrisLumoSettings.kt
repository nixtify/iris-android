package org.stypox.dicio.iris.ui

import android.content.Intent
import android.webkit.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.stypox.dicio.iris.lumo.*

@Composable fun IrisLumoSettings(onConnect: () -> Unit, onLogin: () -> Unit) {
    val context = LocalContext.current
    val enabled by LumoPreferences.enabled.collectAsStateWithLifecycle()
    val connection by LumoSession.connection.collectAsStateWithLifecycle()
    val phase by LumoSession.phase.collectAsStateWithLifecycle()
    val elapsed by LumoSession.elapsedSeconds.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val english = context.resources.configuration.locales[0].language == "en"
    fun messageText(de: String, en: String) = if (english) en else de
    var consent by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var choosing by remember { mutableStateOf(false) }
    val controls = connection.controls
    suspend fun choose(kind: String, value: String) {
        choosing = true
        try { message = if (LumoSession.select(kind, value)) messageText("Auswahl von Lumo bestätigt.", "Selection confirmed by Lumo.") else messageText("Lumo hat diese Auswahl nicht freigegeben oder nicht bestätigt.", "Lumo did not allow or confirm this selection.") }
        catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (_: Exception) { message = messageText("Verbindung prüfen und Status aktualisieren.", "Check the connection and refresh its status.") }
        finally { choosing = false }
    }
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
            if (phase != LumoPhase.IDLE) {
                Text(label("Lumo-Anfrage läuft · ${elapsed}s", "Lumo request in progress · ${elapsed}s"))
                TextButton(onClick = { LumoSession.cancel() }) { Text(label("Anfrage stoppen", "Stop request")) }
            }
            OutlinedButton(enabled = phase == LumoPhase.IDLE && !choosing, onClick = { scope.launch { message = try { if (LumoSession.test()) messageText("Modellantwort bestätigt.", "Model response verified.") else messageText("Antwortformat nicht nutzbar.", "Unusable response format.") } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { messageText("Verbindung fehlgeschlagen. Lumo öffnen und normalen Textchat prüfen.", "Connection failed. Open Lumo and check normal text chat.") } } }) { Text(label("Verbindung testen · sendet Testtext", "Test connection · sends test text")) }
            TextButton(onClick = { LumoSession.reload(); onConnect() }) { Text(label("Lumo-Seite neu laden", "Reload Lumo page")) }
            TextButton(onClick = { LumoPreferences.setEnabled(context, false); message = "" }) { Text(label("Cloud-Modus deaktivieren", "Disable cloud mode")) }
        }
        if (message.isNotBlank()) Text(message)
        if (enabled) {
            OutlinedButton(onClick = onLogin) { Text(label("Bei Proton anmelden", "Sign in to Proton")) }
            Text(label("Die sichere Anmeldung öffnet sich innerhalb von Iris direkt bei Proton. Iris liest keine Passwörter oder Sitzungsschlüssel.", "Secure sign-in opens directly at Proton inside Iris. Iris does not read passwords or session keys."))
            Text(label("Modell und Antwortmodus", "Model and response mode"), style = MaterialTheme.typography.titleMedium)
            if (!controls.ready) Text(label("Webclient verbinden und Status aktualisieren, um die verfügbaren Optionen zu sehen.", "Connect the web client and refresh its status to see available options."))
            if (controls.ready && !controls.modelSelection) Text(label("Proton bietet für diesen Zugang aktuell keine Modell- oder Moduswahl an. Das aktive Modell wird oben angezeigt; Iris kann keine gesperrten Modelle freischalten.", "Proton currently does not offer model or mode selection for this access. The active model is shown above; Iris cannot unlock restricted models."))
            for ((id, title) in listOf("lumo-lite" to "Lumo Lite", "lumo-max" to "Lumo Max", "apertus-15" to "Apertus")) {
                if (id != "apertus-15" || controls.aperture || controls.model == id) {
                    OutlinedButton(enabled = !choosing && phase == LumoPhase.IDLE && controls.permits("model", id), onClick = { scope.launch { choose("model", id) } }) { Text((if (controls.model == id) "✓ " else "") + title) }
                }
            }
            if (controls.maxAvailability == "unavailable_high_load") Text(label("Lumo Max ist derzeit wegen Auslastung nicht verfügbar.", "Lumo Max is currently unavailable due to high load."))
            if (controls.maxAvailability == "unavailable_limit_reached") Text(label("Das Lumo-Max-Kontingent ist ausgeschöpft.", "The Lumo Max quota is exhausted."))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((id, title) in listOf("fast" to label("Schnell", "Fast"), "thinking" to label("Nachdenken", "Thinking"))) OutlinedButton(enabled = !choosing && phase == LumoPhase.IDLE && controls.permits("response", id), onClick = { scope.launch { choose("response", id) } }) { Text((if (controls.responseMode == id) "✓ " else "") + title) }
            }
            TextButton(enabled = !choosing && phase == LumoPhase.IDLE, onClick = { scope.launch {
                try { LumoSession.refresh(); message = messageText("Status vom Webclient aktualisiert.", "Web client status refreshed.") }
                catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (_: Exception) { message = messageText("Lumo öffnen und Anmeldung oder Verbindung prüfen.", "Open Lumo and check sign-in or connectivity.") }
            } }) { Text(label("Status aktualisieren", "Refresh status")) }
            connection.error?.let { Text(label("Verbindungsstatus: ", "Connection status: ") + when {
                it == "login" -> label("Anmeldung geöffnet", "Sign-in open")
                it == "loading" -> label("Seite lädt", "Page loading")
                it == "tls" -> label("Zertifikat wurde abgewiesen", "Certificate rejected")
                it == "renderer" -> label("Webansicht beendet; Seite neu laden", "Web renderer stopped; reload page")
                else -> label("Verbindung prüfen oder Seite neu laden", "Check connection or reload page")
            }) }
        }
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
