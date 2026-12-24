package com.anisync.android.presentation.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.anisync.android.presentation.components.orion.OrionCtaButton
import com.anisync.android.presentation.onboarding.components.OnboardingBody
import com.anisync.android.presentation.onboarding.components.OnboardingHeadline
import com.anisync.android.presentation.onboarding.components.OnboardingStepHeader
import com.anisync.android.presentation.onboarding.components.onboardingColumn
import com.anisync.android.presentation.onboarding.components.onboardingMargin

/** The pages between welcome and the end. */
private const val TOTAL_STEPS = 3

/** A second way on that counts as much as the main one. */
internal class OtherWay(val text: String, val onClick: () -> Unit)

/** Shared layout of the middle pages: progress, headline, a sentence, what can be set, and the way on, which stays in sight. */
@Composable
internal fun StepScaffold(
    index: Int,
    title: String,
    body: String,
    onBack: () -> Unit,
    primaryText: String,
    onPrimary: () -> Unit,
    other: OtherWay? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val margin = onboardingMargin()
    // the title of the pane is read out when the page changes, so nobody has to see that it did
    Column(Modifier.fillMaxSize().safeDrawingPadding().semantics { paneTitle = title }) {
        OnboardingStepHeader(index, TOTAL_STEPS, onBack, Modifier.onboardingColumn().padding(horizontal = margin).padding(top = 8.dp))
        Column(
            Modifier.weight(1f).onboardingColumn().padding(horizontal = margin).verticalScroll(rememberScrollState()).padding(top = 24.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            OnboardingHeadline(title)
            OnboardingBody(body)
            content()
        }
        val actions = Modifier.onboardingColumn().padding(horizontal = margin).padding(top = 8.dp, bottom = 16.dp)
        if (other == null) OrionCtaButton(primaryText, onPrimary, actions)
        else SideBySide(actions) {
            OrionCtaButton(other.text, other.onClick, tonal = true)
            OrionCtaButton(primaryText, onPrimary)
        }
    }
}

/** Two buttons of the same size: beside each other while both texts fit, else the second above the first. */
@Composable
private fun SideBySide(modifier: Modifier, buttons: @Composable () -> Unit) = Layout(buttons, modifier) { (first, second), constraints ->
    val gap = 8.dp.roundToPx()
    val width = constraints.maxWidth
    val half = (width - gap) / 2
    val beside = first.maxIntrinsicWidth(Constraints.Infinity) <= half && second.maxIntrinsicWidth(Constraints.Infinity) <= half
    val each = Constraints.fixedWidth(if (beside) half else width)
    val a = first.measure(each)
    val b = second.measure(each)
    if (beside) layout(width, maxOf(a.height, b.height)) { a.placeRelative(0, 0); b.placeRelative(half + gap, 0) }
    else layout(width, a.height + gap + b.height) { b.placeRelative(0, 0); a.placeRelative(0, b.height + gap) }
}
