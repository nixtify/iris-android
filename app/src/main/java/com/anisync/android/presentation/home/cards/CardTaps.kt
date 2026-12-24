package com.anisync.android.presentation.home.cards

import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role

/** False on the cards of an earlier talk: they show how things were then, so nothing on them can be tapped. */
val LocalCardsLive = staticCompositionLocalOf { true }

/** A tap on a card or on a row of it. On the card of an earlier talk there is none, neither for the finger nor for a screen reader. */
@Composable
internal fun Modifier.cardTap(label: String? = null, role: Role? = null, onClick: () -> Unit): Modifier =
    if (LocalCardsLive.current) clickable(onClickLabel = label, role = role, onClick = onClick) else this
