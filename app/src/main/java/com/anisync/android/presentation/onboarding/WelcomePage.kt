@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.anisync.android.presentation.onboarding

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.iris.ui.motion.IrisMotion
import com.anisync.android.R
import com.anisync.android.presentation.components.orion.OrionCtaButton
import com.anisync.android.presentation.components.orion.OrionMorphBlob
import com.anisync.android.presentation.components.orion.OrionTonalIcon
import com.anisync.android.presentation.components.orion.orionReveal
import com.anisync.android.presentation.onboarding.components.onboardingColumn
import com.anisync.android.presentation.onboarding.components.onboardingMargin
import kotlinx.coroutines.delay

/** The first page: what Iris can do. Layout after Orion ui/Sheets.kt WelcomeSheet: a morphing hero, a centred headline, the points as one tight group, one action. */
@Composable
internal fun WelcomeStep(onStart: () -> Unit) {
    val margin = onboardingMargin()
    // the shape is decoration: it stands still in the calm level and with animations removed
    val decorates = IrisMotion.level.decorates
    var shape by remember { mutableIntStateOf(0) }
    LaunchedEffect(decorates) { while (decorates) { delay(2200); shape++ } }
    val points = listOf(
        Triple(Icons.Outlined.Mic, R.string.welcome_voice_title, R.string.welcome_voice_body),
        Triple(Icons.Outlined.AutoAwesome, R.string.welcome_ai_title, R.string.welcome_ai_body),
        Triple(Icons.Outlined.VerifiedUser, R.string.welcome_choice_title, R.string.welcome_choice_body),
    )
    val title = stringResource(R.string.onb_welcome_title)
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = margin).semantics { paneTitle = title }) {
        Column(
            Modifier.weight(1f).onboardingColumn().verticalScroll(rememberScrollState()).padding(top = 24.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            OrionMorphBlob(
                listOf(MaterialShapes.Cookie9Sided, MaterialShapes.Cookie12Sided, MaterialShapes.SoftBurst, MaterialShapes.Flower),
                shape, 152.dp, MaterialTheme.colorScheme.surfaceContainerHigh,
            ) { Image(painterResource(R.drawable.ic_launcher_foreground), stringResource(R.string.a11y_app_icon), Modifier.size(132.dp)) }
            Text(title, Modifier.padding(top = 20.dp).orionReveal(0).semantics { heading() }, style = MaterialTheme.typography.displaySmallEmphasized, textAlign = TextAlign.Center)
            Text(stringResource(R.string.onb_welcome_body), Modifier.padding(top = 8.dp).orionReveal(1), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            Column(Modifier.padding(top = 20.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                points.forEachIndexed { index, (icon, point, body) ->
                    SegmentedListItem(
                        shapes = ListItemDefaults.segmentedShapes(index, points.size),
                        modifier = Modifier.orionReveal(2 + index),
                        colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        verticalAlignment = Alignment.CenterVertically,
                        leadingContent = { OrionTonalIcon(icon, container = MaterialTheme.colorScheme.primaryContainer, content = MaterialTheme.colorScheme.onPrimaryContainer) },
                        supportingContent = { Text(stringResource(body)) },
                    ) { Text(stringResource(point), style = MaterialTheme.typography.titleMedium) }
                }
            }
        }
        OrionCtaButton(text = stringResource(R.string.onb_welcome_cta), onClick = onStart, icon = Icons.AutoMirrored.Outlined.ArrowForward, modifier = Modifier.onboardingColumn().padding(bottom = 16.dp))
    }
}
