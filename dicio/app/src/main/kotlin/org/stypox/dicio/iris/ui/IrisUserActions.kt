package org.stypox.dicio.iris.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.accompanist.drawablepainter.rememberDrawablePainter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.stypox.dicio.iris.shortcuts.*
import java.util.UUID

/** A native data-defined action editor. Saving never executes the configured target. */
@Composable fun IrisUserActions() {
    val context=LocalContext.current;val scope=rememberCoroutineScope()
    var saved by remember { mutableStateOf(UserActionStore.all(context)) }
    var apps by remember { mutableStateOf(emptyList<ShortcutAccess.App>()) }
    var editId by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") };var aliases by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(UserActionType.OPEN_APP) }
    var app by remember { mutableStateOf<ShortcutAccess.App?>(null) }
    var target by remember { mutableStateOf("") };var shortcutLabel by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(true) }
    var chooseApp by remember { mutableStateOf(false) }
    var chooseShortcut by remember { mutableStateOf(false) }
    var shortcuts by remember { mutableStateOf(emptyList<ShortcutAccess.Shortcut>()) }
    var filter by remember { mutableStateOf("") };var message by remember { mutableStateOf("") }
    val en=context.resources.configuration.locales[0].language=="en"
    LaunchedEffect(context) { apps=withContext(Dispatchers.IO) { ShortcutAccess.apps(context) } }
    val creator=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data=result.data
        @Suppress("DEPRECATION") val intent=data?.getParcelableExtra<Intent>(Intent.EXTRA_SHORTCUT_INTENT)
        val owner=app?.packageName
        val clean=if(intent!=null && owner!=null)ShortcutAccess.sanitize(context,intent,owner) else null
        if(clean!=null) {
            target=clean.toUri(Intent.URI_INTENT_SCHEME)
            shortcutLabel=data?.getStringExtra(Intent.EXTRA_SHORTCUT_NAME).orEmpty().ifBlank { app?.name.orEmpty() }
            if(name.isBlank())name=shortcutLabel
        } else message=if(en)"No usable public shortcut was returned." else "Es wurde kein nutzbarer öffentlicher Kurzbefehl zurückgegeben."
    }
    LazyColumn(contentPadding=PaddingValues(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        item { Text(label("Eigene Sprachaktionen","My voice actions"),style=MaterialTheme.typography.headlineSmall) }
        item { Text(label("Verbinde eigene Formulierungen mit einer App, Webseite oder einem von der App angebotenen Kurzbefehl. Kein Code, kein Launcher-Wechsel. Weiterlesen geht nur, wenn die Lese-App eine passende Verknüpfung bereitstellt.","Map your own phrases to an app, website or a shortcut offered by that app. No code or launcher role. Continue reading requires a suitable shortcut from the reader app.")) }
        item { OutlinedTextField(name,{if(it.length<=80)name=it},label={Text(label("Name","Name"))},modifier=Modifier.fillMaxWidth()) }
        item { OutlinedTextField(aliases,{aliases=it.take(1200)},label={Text(label("Sprachvarianten · eine pro Zeile","Voice phrases · one per line"))},minLines=2,modifier=Modifier.fillMaxWidth()) }
        item { Column {
            UserActionType.entries.forEach { option -> Row(verticalAlignment=Alignment.CenterVertically) {
                RadioButton(type==option,onClick={type=option;target="";shortcutLabel=""})
                Text(when(option) { UserActionType.OPEN_APP->if(en)"Open app" else "App öffnen";UserActionType.OPEN_URL->if(en)"Open website" else "Webseite öffnen";UserActionType.APP_SHORTCUT->if(en)"App shortcut" else "App-Kurzbefehl" })
            } }
        } }
        if(type==UserActionType.OPEN_URL) item { OutlinedTextField(target,{target=it.take(2048)},label={Text("https://…")},modifier=Modifier.fillMaxWidth()) }
        else {
            item { OutlinedButton(onClick={chooseApp=true;filter=""}) { Text(app?.name ?: label("App auswählen","Choose app")) } }
            if(type==UserActionType.APP_SHORTCUT) {
                item { Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(enabled=app!=null,onClick={ scope.launch { shortcuts=withContext(Dispatchers.IO) { ShortcutAccess.staticShortcuts(context,app!!.packageName) };chooseShortcut=true } }) { Text(label("Kurzbefehle anzeigen","Show shortcuts")) }
                } }
                item { TextButton(enabled=app!=null,onClick={
                    try { creator.launch(Intent(Intent.ACTION_CREATE_SHORTCUT).setPackage(app!!.packageName)) }
                    catch(_:Exception) { message=if(en)"This app has no public shortcut creator." else "Diese App bietet keinen öffentlichen Kurzbefehl-Ersteller an." }
                }) { Text(label("In der App erstellen","Create in app")) } }
                if(shortcutLabel.isNotBlank())item { Text(shortcutLabel,style=MaterialTheme.typography.titleMedium) }
                item { Text(label("Dynamische oder private Launcher-Kurzbefehle sind normalen Apps nicht allgemein zugänglich. Falls die App keine passende Schnittstelle bietet, nutze App öffnen oder einen veröffentlichten Weblink.","Dynamic/private launcher shortcuts are not generally accessible to ordinary apps. If the app offers no suitable interface, use Open app or a published web link."),style=MaterialTheme.typography.bodySmall) }
            }
        }
        item { Row(verticalAlignment=Alignment.CenterVertically) { Text(label("Vor Ausführung bestätigen","Confirm before running"),Modifier.weight(1f));Switch(confirm,{confirm=it}) } }
        item { Text(label("Bei ungenauer Spracherkennung wird immer nachgefragt. Mehrstufige Automationen und GitHub-Paketupdates sind noch nicht Teil dieses Editors.","Approximate phrase matches always ask first. Multi-step automations and GitHub package updates are not part of this editor yet."),style=MaterialTheme.typography.bodySmall) }
        if(message.isNotBlank())item { Text(message,color=MaterialTheme.colorScheme.error) }
        item { Button(onClick={
            val id=editId ?: UUID.randomUUID().toString()
            val action=UserAction(id,name.trim(),aliases.lines().map { it.trim() }.filter { it.isNotBlank() }.distinct(),type,
                if(type==UserActionType.OPEN_APP)app?.packageName.orEmpty() else target.trim(),app?.packageName.orEmpty(),confirm)
            if(UserActionStore.save(context,action)) { saved=UserActionStore.all(context);editId=null;name="";aliases="";target="";shortcutLabel="";app=null;message="" }
            else message=if(en)"Check name, phrases and target. Duplicate phrases and invalid links are not saved." else "Bitte Name, Varianten und Ziel prüfen. Doppelte Varianten und ungültige Links werden nicht gespeichert."
        }) { Text(label("Aktion speichern","Save action")) } }
        item { HorizontalDivider();Text(label("Gespeicherte Aktionen: ${saved.size}","Saved actions: ${saved.size}"),style=MaterialTheme.typography.titleMedium) }
        items(saved,key={it.id}) { action -> OutlinedCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                val pkg=if(action.type==UserActionType.OPEN_APP)action.target else action.packageName
                val icon=remember(pkg) { runCatching { context.packageManager.getApplicationIcon(pkg) }.getOrNull() }
                if(icon!=null)Image(rememberDrawablePainter(icon),action.name,Modifier.size(36.dp))
                Text(action.name,style=MaterialTheme.typography.titleMedium)
            }
            Text(action.aliases.joinToString(" · "))
            Row {
                TextButton(onClick={editId=action.id;name=action.name;aliases=action.aliases.joinToString("\n");type=action.type;target=action.target;confirm=action.confirm;app=apps.firstOrNull { it.packageName==(if(action.type==UserActionType.OPEN_APP)action.target else action.packageName) };shortcutLabel=if(action.type==UserActionType.APP_SHORTCUT)action.name else ""}) { Text(label("Bearbeiten","Edit")) }
                TextButton(onClick={UserActionStore.remove(context,action.id);saved=UserActionStore.all(context)}) { Text(label("Löschen","Delete")) }
            }
        } } }
    }
    if(chooseApp)AlertDialog(onDismissRequest={chooseApp=false},title={Text(label("App auswählen","Choose app"))},text={ Column {
        OutlinedTextField(filter,{filter=it},label={Text(label("Suchen","Search"))})
        LazyColumn(Modifier.heightIn(max=400.dp)) { items(apps.filter { it.name.contains(filter,true) },key={it.packageName}) { item -> TextButton(onClick={app=item;chooseApp=false;target="";shortcutLabel=""}) {
            val icon=remember(item.packageName) { runCatching { context.packageManager.getApplicationIcon(item.packageName) }.getOrNull() }
            if(icon!=null) { Image(rememberDrawablePainter(icon),null,Modifier.size(30.dp));Spacer(Modifier.width(10.dp)) };Text(item.name)
        } } }
    } },confirmButton={TextButton(onClick={chooseApp=false}) {Text(label("Schließen","Close"))}})
    if(chooseShortcut)AlertDialog(onDismissRequest={chooseShortcut=false},title={Text(label("Öffentliche Kurzbefehle","Public shortcuts"))},text={
        if(shortcuts.isEmpty())Text(label("Die App stellt hier keine zugänglichen festen Kurzbefehle bereit. Versuche den Ersteller in der App oder normales Öffnen.","The app offers no accessible static shortcuts here. Try its shortcut creator or normal app opening."))
        else LazyColumn(Modifier.heightIn(max=400.dp)) { items(shortcuts) { item -> TextButton(onClick={target=item.intentUri;shortcutLabel=item.label;if(name.isBlank())name=item.label;chooseShortcut=false}) { Text(item.label) } } }
    },confirmButton={TextButton(onClick={chooseShortcut=false}) {Text(label("Schließen","Close"))}})
}
