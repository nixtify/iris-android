package org.stypox.dicio.iris.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.dicio.skill.context.SkillContext
import org.dicio.skill.skill.SkillOutput

/** The assistant's answer; grows sentence by sentence while the model is still generating. */
class StreamingTextOutput(private val footer: String?) : SkillOutput {
    var text by mutableStateOf("")
        private set

    fun append(sentence: String) { text = if (text.isEmpty()) sentence else "$text $sentence" }

    override fun getSpeechOutput(ctx: SkillContext): String = text

    @Composable
    override fun GraphicalOutput(ctx: SkillContext) {
        Column(Modifier.fillMaxWidth()) {
            Text(text, style = MaterialTheme.typography.bodyLarge)
            if (footer != null) Text(footer, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

/** A small, honest log line for a tool the model used ("✓ get_weather(city=Köln)"). */
class NoteOutput(private val note: String) : SkillOutput {
    override fun getSpeechOutput(ctx: SkillContext): String = ""

    @Composable
    override fun GraphicalOutput(ctx: SkillContext) {
        Text(note, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
