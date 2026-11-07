package com.anisync.android.presentation.settings

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.anisync.android.R
import com.anisync.android.util.launchUrl

/**
 * Acknowledgments screen.
 * Credits non-library contributors: data providers and the community.
 * Library credits live in Open Source Licenses.
 */
private data class Quad(val name: String, val role: String, val license: String, val url: String)

@Composable
fun AcknowledgmentsScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    // name, what Iris uses it for, licence, link. Kept in sync with NOTICE.md in the repository (the binding text is the licences themselves).
    val sections = listOf(
        "Based on" to listOf(
            Quad("AniSync", "App shell: interface, theme, navigation, settings structure (modified; media features removed)", "GPL-3.0", "https://github.com/Marco-9456/AniSync"),
            Quad("Dicio", "Assistant logic ported into Iris (chat, language helpers, alarm and clock plans)", "GPL-3.0", "https://github.com/DicioTeam/dicio-android"),
            Quad("Marmalade STT", "Speech recognition engine", "MIT", "https://github.com/maxwhipw/marmalade-stt-android"),
            Quad("Marmalade TTS", "Voice output engine", "MIT (the built engine is GPL because of espeak-ng)", "https://github.com/maxwhipw/marmalade-tts-android"),
            Quad("Audile and SongRec", "Song recognition: fingerprint core, recording and result card ideas (no Audile app code)", "GPL-3.0-or-later", "https://github.com/AudileTeam/Audile"),
            Quad("Kvaesitso", "Reference for the Tasks.org interface (Iris has its own adapter)", "GPL-3.0", "https://github.com/MM2-0/Kvaesitso"),
        ),
        "Speech, models and the network" to listOf(
            Quad("paraphrase-multilingual-MiniLM-L12-v2", "Starting point of the Iris Brain, the network that understands your sentences (pruned to 6 layers, then trained further)", "Apache-2.0", "https://huggingface.co/sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2"),
            Quad("ONNX Runtime", "Runs the Brain and the speech models on the phone", "MIT", "https://onnxruntime.ai"),
            Quad("sherpa-onnx", "Speech recognition runtime", "Apache-2.0", "https://github.com/k2-fsa/sherpa-onnx"),
            Quad("espeak-ng", "Pronunciation for voice output", "GPL-3.0-or-later", "https://github.com/espeak-ng/espeak-ng"),
            Quad("Silero VAD", "Detects when you speak", "MIT", "https://github.com/snakers4/silero-vad"),
            Quad("Pipecat Smart Turn", "Detects when you have finished a sentence", "BSD-2-Clause", "https://github.com/pipecat-ai/smart-turn"),
            Quad("NVIDIA Parakeet", "Speech models you download yourself (the license requires attribution)", "CC-BY-4.0", "https://huggingface.co/nvidia/parakeet-tdt-0.6b-v3"),
        ),
        "Works with" to listOf(
            Quad("Kiyori", "Anime tracker: your list, airing times, changes (own project)", "see its repository", "https://github.com/animine-ai/Anihyou"),
            Quad("Breezy Weather", "Source of the weather forecast", "LGPL-3.0", "https://github.com/breezy-weather/breezy-weather"),
            Quad("Tasks.org", "Task app that receives reminders and tasks", "GPL-3.0", "https://github.com/tasks/tasks"),
            Quad("WebUntis", "School timetable, homework and exams from your own school account", "service", "https://www.webuntis.com"),
            Quad("Shazam", "Song recognition (only the fingerprint is sent, after you chose it)", "service", "https://www.shazam.com"),
            Quad("Odesli (song.link), Genius, Lingva", "Music links, lyrics and translation, only after you agreed to online lookups", "services", "https://odesli.co"),
        ),
    )

    SettingsScreenScaffold(
        title = stringResource(R.string.settings_acknowledgments),
        onBackClick = onBackClick,
        modifier = modifier
    ) {
        sections.forEach { (label, items) ->
            SettingsSectionLabel(label)
            SettingsGroup {
                items.forEachIndexed { i, q ->
                    if (i > 0) SettingsDivider()
                    SettingsItem(title = q.name, subtitle = q.role + " · " + q.license, onClick = { context.launchUrl(q.url) })
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}
