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

    val items: List<Item> = buildList {
        for (s in DE) repeat(2) { add(Item("de", "sentence", s)) }
        for (s in EN) repeat(2) { add(Item("en", "sentence", s)) }
        val pm = context.packageManager
        val apps = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.loadLabel(pm).toString() }.filter { it.isNotBlank() }.distinct().sortedBy { it.lowercase(Locale.ROOT) }
        for (a in apps) repeat(3) { add(Item("app", "app", a)) }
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
        val DE = listOf(
            "Wie wird das Wetter morgen", "Wie wird das Wetter am Wochenende", "Wann regnet es das nächste Mal", "Wann ist der nächste sonnige Tag", "Brauche ich heute einen Regenschirm",
            "Stell einen Timer auf zehn Minuten", "Weck mich morgen um halb sieben", "Wann klingelt mein nächster Wecker", "Wie spät ist es", "Welcher Tag ist heute",
            "Welcher Raum ist meine nächste Stunde", "Wo muss ich jetzt hin", "Was habe ich morgen in der Schule", "Habe ich Hausaufgaben in Mathe", "Welche Hausaufgaben habe ich für die nächste Stunde",
            "Wann schreibe ich die nächste Klausur", "Fällt morgen etwas aus", "Wann habe ich am Freitag Schluss", "An welchem Tag habe ich den längsten Schultag", "Gibt es neue Schulnachrichten",
            "Was steht morgen in meinem Kalender", "Wann ist mein nächster Termin", "Trag morgen um fünfzehn Uhr einen Termin beim Zahnarzt ein", "Erinnere mich daran den Müll rauszubringen", "Welche Aufgaben habe ich noch offen",
            "Welche Anime laufen heute", "Kommt heute noch ein Anime raus", "Wann kommt die nächste Folge von One Piece", "Ich habe Folge zwölf von Bleach gesehen", "Setze Frieren auf pausiert",
            "Ruf Mama an", "Navigiere mich zum Bahnhof", "Öffne die Kamera", "Spiel etwas Jazz", "Pausiere die Musik",
            "Welches Lied läuft gerade", "Zeig mir den Text von Bohemian Rhapsody", "Mach die Taschenlampe an", "Und wieder aus", "Wie viel Akku habe ich noch",
            "Wie lange hält mein Akku noch", "Schalte das WLAN aus", "Wie viel ist siebzehn mal dreiundzwanzig", "Übersetze guten Morgen ins Englische", "Suche im Internet nach günstigen Flügen",
            "Erzähl mir einen Witz", "Wie geht es dir", "Wer bist du", "Danke dir", "Tschüss bis später",
        )
        val EN = listOf(
            "What is the weather tomorrow", "Show me the weather for the next week", "When does it rain next", "When is the next sunny day", "Do I need an umbrella today",
            "Set a timer for ten minutes", "Wake me up tomorrow at half past six", "When is my next alarm", "What time is it", "What is the date today",
            "Which room is my next lesson in", "Where do I have to go now", "What do I have at school tomorrow", "Do I have homework in maths", "What homework do I have for the next lesson",
            "When is my next exam", "Is any lesson cancelled tomorrow", "When do I finish on Friday", "Which day is my longest school day", "Any new school messages",
            "What is on my calendar tomorrow", "When is my next appointment", "Add a dentist appointment tomorrow at three pm", "Remind me to take out the trash", "What tasks are still open",
            "Which anime air today", "Does any anime still air today", "When does the next episode of One Piece air", "I watched episode twelve of Bleach", "Set Frieren to on hold",
            "Call mum", "Navigate me to the station", "Open the camera", "Play some jazz", "Pause the music",
            "What song is this", "Show me the lyrics of Bohemian Rhapsody", "Turn on the flashlight", "And off again", "How much battery do I have left",
            "How long does my battery last", "Turn the wifi off", "What is seventeen times twenty three", "Translate good morning into French", "Search the web for cheap flights",
            "Tell me a joke", "How are you", "Who are you", "Thank you", "Bye see you later",
        )
    }
}

@Composable
fun SpeechTrainingDialog(onClose: () -> Unit, vm: SpeechTrainingViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val index by vm.index.collectAsStateWithLifecycle()
    val state by vm.state.collectAsStateWithLifecycle()
    val heard by vm.heard.collectAsStateWithLifecycle()
    val item = vm.items.getOrNull(index)
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("Speech training (debug)", style = MaterialTheme.typography.titleLarge)
                Text("Read each line aloud, one take per line. Every take is a fresh session. ${index.coerceAtMost(vm.items.size)} / ${vm.items.size}", style = MaterialTheme.typography.bodyMedium)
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
