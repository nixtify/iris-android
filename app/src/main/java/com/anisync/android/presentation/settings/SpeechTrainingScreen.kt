package com.anisync.android.presentation.settings

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.marmalade.stt.speech.ListenSurface
import app.marmalade.stt.speech.SpeechEngineManager
import app.marmalade.stt.speech.SttEvent
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * DEBUG ONLY (perf and debug builds, never in a release build): you read sentences and app names aloud, the speech recogniser writes down what it heard, and the pairs
 * (what was meant, what was heard) can be shared as a text table. They show how speech-to-text garbles real speech, which is what the network is trained on next.
 * Every take is a fresh listening session, so the recogniser never treats a repeat as the continuation of the line before.
 */
@HiltViewModel
class SpeechTrainingViewModel @Inject constructor(
    private val speech: SpeechEngineManager,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    data class Item(val lang: String, val kind: String, val text: String)
    data class Take(val item: Item, val heard: String)

    private val sentenceItems: List<Item> = buildList {
        for (s in DE2) repeat(2) { add(Item("de", "sentence", s)) }
        for (s in EN2) repeat(2) { add(Item("en", "sentence", s)) }
    }
    private val appItems: List<Item> by lazy {
        val pm = context.packageManager
        val apps = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.loadLabel(pm).toString() }.filter { it.isNotBlank() }.distinct().sortedBy { it.lowercase(Locale.ROOT) }
        buildList { for (a in apps) repeat(3) { add(Item("app", "app", a)) } }
    }

    /** "sentences" or "apps": two separate runs, each with its own position. */
    private val _mode = MutableStateFlow("sentences")
    val mode: StateFlow<String> = _mode
    private val positions = mutableMapOf("sentences" to 0, "apps" to 0)
    val items: List<Item> get() = if (_mode.value == "apps") appItems else sentenceItems

    fun setMode(m: String) {
        if (m == _mode.value) return
        job?.cancel(); speech.stop(); positions[_mode.value] = _index.value
        _mode.value = m; _index.value = positions[m] ?: 0; _state.value = ""; _heard.value = ""
    }

    private val _index = MutableStateFlow(0)
    val index: StateFlow<Int> = _index
    private val _state = MutableStateFlow("")
    val state: StateFlow<String> = _state
    private val _heard = MutableStateFlow("")
    val heard: StateFlow<String> = _heard
    private val takes = ArrayList<Take>()
    private var job: Job? = null

    fun record() {
        if (job?.isActive == true) return
        val item = items.getOrNull(_index.value) ?: return
        job = viewModelScope.launch {
            _heard.value = ""; _state.value = "listening"
            var final: String? = null
            try {
                speech.listen(ListenSurface.APPS, language = null, shortCommand = true).collect { e ->
                    when (e) {
                        is SttEvent.Partial -> _heard.value = e.text
                        is SttEvent.Final -> { if (e.text.isNotBlank()) final = e.text; speech.stop() }
                        else -> Unit
                    }
                }
            } catch (e: CancellationException) { throw e } catch (e: Exception) { _state.value = "error" }
            takes += Take(item, final.orEmpty())
            if (item.kind == "app" && !final.isNullOrBlank()) app.iris.skills.AppMatch.learn(context, final!!, item.text)
            _heard.value = final.orEmpty(); _state.value = "done"
            delay(900)
            if (_index.value < items.size) _index.value += 1
            _state.value = ""
        }
    }

    fun skip() { job?.cancel(); speech.stop(); _state.value = ""; if (_index.value < items.size) _index.value += 1 }

    /** The table to share: language, kind, what was meant, what was heard. */
    fun table(): String = takes.joinToString("\n") { "${it.item.lang}\t${it.item.kind}\t${it.item.text}\t${it.heard}" }
    fun count(): Int = takes.size

    override fun onCleared() { job?.cancel(); speech.stop() }

    companion object {
        val DE2 = listOf(
            "Wird es morgen regnen", "Wie warm wird es heute Nachmittag", "Zeig mir das Wetter für die ganze Woche", "An welchen Tagen scheint die Sonne", "Soll ich eine Jacke mitnehmen",
            "Stoppe den Timer", "Timer für eine halbe Stunde", "Wecker auf sieben Uhr fünfzehn", "Wie viel Uhr ist es gerade", "Der wievielte ist heute",
            "In welchem Zimmer habe ich als nächstes Unterricht", "Was habe ich gleich für eine Stunde", "Zeig mir den Stundenplan für Donnerstag", "Was haben wir in Englisch auf", "Wann ist die nächste Mathearbeit",
            "Gibt es Vertretung morgen", "Wann habe ich am Dienstag frei", "Habe ich eine Freistunde am Mittwoch", "Was ist die letzte Stunde am Freitag", "Hat die Schule mir geschrieben",
            "Habe ich morgen Termine", "Wann ist der nächste Termin im Kalender", "Neuer Termin am Montag um zehn Uhr Besprechung", "Setz Milch auf meine Einkaufsliste", "Was steht auf meiner Aufgabenliste",
            "Läuft heute Abend noch ein Anime", "Welche Folgen sind gestern erschienen", "Wann erscheint die neue Staffel von Frieren", "Setze Bleach auf abgeschlossen", "Welche Anime sind verschoben worden",
            "Ruf bitte Papa an", "Wie komme ich zum Supermarkt", "Starte Spotify", "Mach die Musik leiser aus", "Spiel das nächste Lied",
            "Erkennst du dieses Lied", "Wie lautet der Text von diesem Lied", "Ich brauche Licht", "Das Licht kannst du wieder ausmachen", "Wie voll ist mein Akku",
            "Wann ist mein Akku leer", "Mach Bluetooth an", "Was ist die Hälfte von vierhundert", "Wie sagt man Danke auf Französisch", "Such nach einem guten Pizzarezept",
            "Bring mich zum Lachen", "Wie war dein Tag", "Was kannst du alles", "Das war super", "Bis morgen",
        )
        val EN2 = listOf(
            "Will it rain tomorrow", "How warm will it be this afternoon", "Show me the forecast for the whole week", "On which days is it sunny", "Should I take a jacket",
            "Cancel the timer", "Timer for half an hour", "Alarm for quarter past seven", "What time is it right now", "What day is it today",
            "Which room is my next class in", "What lesson do I have next", "Show me the timetable for Thursday", "What homework do we have in English", "When is the next maths test",
            "Is there a substitute lesson tomorrow", "When am I free on Tuesday", "Do I have a free period on Wednesday", "What is the last lesson on Friday", "Did the school write to me",
            "Do I have appointments tomorrow", "When is the next appointment in the calendar", "New appointment Monday at ten o'clock meeting", "Put milk on my shopping list", "What is on my task list",
            "Is an anime airing tonight", "Which episodes came out yesterday", "When does the new season of Frieren come out", "Set Bleach to completed", "Which anime got postponed",
            "Please call dad", "How do I get to the supermarket", "Start Spotify", "Turn the music off", "Play the next song",
            "Can you recognise this song", "What are the lyrics of this song", "I need some light", "You can switch the light off again", "How full is my battery",
            "When will my battery be empty", "Turn bluetooth on", "What is half of four hundred", "How do you say thank you in French", "Look up a good pizza recipe",
            "Make me laugh", "How was your day", "What can you do", "That was great", "See you tomorrow",
        )
    }
}

@Composable
fun SpeechTrainingDialog(onClose: () -> Unit, vm: SpeechTrainingViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val mode by vm.mode.collectAsStateWithLifecycle()
    val index by vm.index.collectAsStateWithLifecycle()
    val state by vm.state.collectAsStateWithLifecycle()
    val heard by vm.heard.collectAsStateWithLifecycle()
    val item = vm.items.getOrNull(index)
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("Speech training (debug)", style = MaterialTheme.typography.titleLarge)
                Text("Read each line aloud, one take per line. Every take is a fresh session. ${index.coerceAtMost(vm.items.size)} / ${vm.items.size}", style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (mode == "sentences") Button(onClick = {}) { Text("Sentences") } else OutlinedButton(onClick = { vm.setMode("sentences") }) { Text("Sentences") }
                    if (mode == "apps") Button(onClick = {}) { Text("Apps") } else OutlinedButton(onClick = { vm.setMode("apps") }) { Text("Apps") }
                }
                Spacer(Modifier.height(8.dp))
                if (item == null) {
                    Text("Done. Share the table, then paste it to me.", style = MaterialTheme.typography.headlineSmall)
                } else {
                    Text(if (item.kind == "app") "App name" else if (item.lang == "de") "German" else "English", style = MaterialTheme.typography.labelLarge)
                    Text(item.text, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    Text(when (state) { "listening" -> "Listening… " + heard; "done" -> "Heard: $heard"; "error" -> "Error, tap Speak again"; else -> " " }, style = MaterialTheme.typography.bodyLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(onClick = { vm.record() }, enabled = state == "" || state == "error") { Text("Speak") }
                        OutlinedButton(onClick = { vm.skip() }) { Text("Skip") }
                    }
                }
                Spacer(Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = {
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "lang\tkind\tmeant\theard\n" + vm.table())
                        context.startActivity(Intent.createChooser(send, "Share").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }, enabled = vm.count() > 0) { Text("Share table (${vm.count()})") }
                    OutlinedButton(onClick = onClose) { Text("Close") }
                }
            }
        }
    }
}
