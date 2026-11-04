package com.anisync.android.presentation.home.cards

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.iris.assistant.ChatCard
import coil3.compose.AsyncImage

/** Lyrics over the song's cover, blurred and darkened so the text reads; long texts scroll inside the card. */
@Composable
fun LyricsCard(card: ChatCard.Lyrics, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(MaterialTheme.colorScheme.primaryContainer)) {
        if (card.cover != null) {
            AsyncImage(card.cover, null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize().blur(36.dp))
        }
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.45f), Color.Black.copy(alpha = 0.72f)))))
        Column(Modifier.padding(22.dp)) {
            Text(card.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp)
            Text(card.artist, color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp, modifier = Modifier.padding(bottom = 14.dp))
            Box(Modifier.heightIn(max = 360.dp)) {
                Text(
                    card.text, color = Color.White, fontSize = 17.sp, lineHeight = 26.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.verticalScroll(rememberScrollState()).fillMaxWidth(),
                )
            }
        }
    }
}
