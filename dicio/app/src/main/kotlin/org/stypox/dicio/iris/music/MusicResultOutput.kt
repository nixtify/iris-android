package org.stypox.dicio.iris.music

import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.google.accompanist.drawablepainter.rememberDrawablePainter
import coil.compose.AsyncImage
import org.dicio.skill.context.SkillContext
import org.stypox.dicio.iris.actions.StructuredOutput
import org.stypox.dicio.iris.agent.Situation

/** Cover is actual provider metadata. Platform buttons perform labelled searches, not playback claims. */
class MusicResultOutput(private val track: RecognizedTrack) : StructuredOutput(Situation.MUSIC_FOUND,mapOf("title" to track.title,"artist" to track.artist.orEmpty(),"source" to "Shazam")) {
    @Composable override fun GraphicalOutput(ctx: SkillContext) {
        val context=LocalContext.current
        val en=ctx.locale.language=="en"
        var error by remember { mutableStateOf(false) }
        Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                if(track.cover!=null) AsyncImage(track.cover,contentDescription=if(en)"Reported album cover" else "Gemeldetes Albumcover",modifier=Modifier.size(96.dp))
                else Icon(Icons.Default.MusicNote,null,Modifier.size(72.dp))
                Column { Text(track.title,style=MaterialTheme.typography.titleLarge);track.artist?.let { Text(it) };Text("Shazam",style=MaterialTheme.typography.labelMedium) }
            }
            Text(if(en)"Search with a music app" else "In einer Musik-App suchen",style=MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                items(MusicDestination.entries.size) { i ->
                    val service=MusicDestination.entries[i]
                    val icon=remember(service) { runCatching { context.packageManager.getApplicationIcon(service.packageName) }.getOrNull() }
                    OutlinedButton(onClick={
                        val link=service.searchUrl(track).toUri()
                        try {
                            try { context.startActivity(Intent(Intent.ACTION_VIEW,link).setPackage(service.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                            catch(_:android.content.ActivityNotFoundException) { context.startActivity(Intent(Intent.ACTION_VIEW,link).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        } catch(_:Exception) { error=true }
                    }) {
                        if(icon!=null) { Image(rememberDrawablePainter(icon),service.label,Modifier.size(24.dp));Spacer(Modifier.width(8.dp)) }
                        else { Icon(Icons.Default.MusicNote,null,Modifier.size(20.dp));Spacer(Modifier.width(6.dp)) }
                        Text(service.label)
                    }
                }
            }
            if(error)Text(if(en)"No app accepted the link." else "Keine App hat den Link angenommen.",color=MaterialTheme.colorScheme.error)
        }
    }
}
