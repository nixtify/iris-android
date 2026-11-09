package com.anisync.android.presentation.settings.ai

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.anisync.android.R
import org.stypox.dicio.iris.lumo.LumoSession

/**
 * Proton sign-in for Lumo. This screen draws only a title bar; the page itself is the hidden Lumo web view, brought to the
 * front by the app shell while this screen is open. Sign in there, then go back.
 */
@Composable
fun LumoSignInScreen(onBackClick: () -> Unit) {
    // Back first steps back inside the web page (and closes a sign-in pop-up), then leaves.
    BackHandler { if (!LumoSession.goBack()) onBackClick() }
    val reportHeight=app.iris.lumo.LocalLumoToolbarHeight.current
    Column(Modifier.fillMaxSize()) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth().onSizeChanged { reportHeight(it.height) }) {
            Row(Modifier.statusBarsPadding().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { if (!LumoSession.goBack()) onBackClick() }) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.navigate_back))
                }
                Text(stringResource(R.string.lumo_sign_in_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                androidx.compose.material3.TextButton(onClick = onBackClick) { Text(stringResource(R.string.lumo_sign_in_done)) }
            }
        }
        // Transparent: the Lumo web page shows through from behind.
        Spacer(Modifier.weight(1f))
    }
}
