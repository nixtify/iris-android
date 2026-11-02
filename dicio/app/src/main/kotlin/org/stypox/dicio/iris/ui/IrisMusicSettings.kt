package org.stypox.dicio.iris.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import org.stypox.dicio.iris.music.MusicPrefs

@Composable fun IrisMusicSettings() {
    val context=LocalContext.current
    var allowed by remember { mutableStateOf(MusicPrefs.allowed(context)) }
    Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Text(label("Shazam-Erkennung im Chat","Shazam recognition in chat"),style=MaterialTheme.typography.titleMedium)
        Text(label("Nur auf Anfrage und bei sichtbarer App: acht Sekunden Mikrofonaufnahme, Fingerabdruck lokal berechnen und mit Anfrage-Metadaten online an Shazam senden. Kein GPS, kein Speichern der Aufnahme und keine Erkennung im Hintergrund. Inoffizielle Schnittstelle; Verfügbarkeit nicht garantiert.","Only on request while visible: record eight seconds, compute a fingerprint locally and send it with request metadata to Shazam online. No GPS, saved recording or background recognition. Unofficial interface; availability is not guaranteed."))
        Row { Text(label("Online-Erkennung erlauben","Allow online recognition"),Modifier.weight(1f));Switch(allowed,{MusicPrefs.allow(context,it);allowed=it}) }
    }
}
