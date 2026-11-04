package com.anisync.android.presentation.home

import androidx.compose.runtime.Composable
import app.iris.assistant.ChatCard

/** Draws whichever card an answer carries. Each kind has its own file and look. */
@Composable
fun ChatCardView(card: ChatCard, viewModel: HomeViewModel) {
    when (card) {
        is ChatCard.Song -> SongCard(track = card.track, source = card.source, onOpen = { viewModel.openTrack(card.track, it) })
        is ChatCard.MediaList -> com.anisync.android.presentation.home.cards.MediaListCard(card)
        is ChatCard.Weather -> com.anisync.android.presentation.home.cards.WeatherCard(card)
        is ChatCard.Contacts -> com.anisync.android.presentation.home.cards.ContactsCard(card, onCall = { viewModel.dial(it.number) })
        is ChatCard.Agenda -> com.anisync.android.presentation.home.cards.AgendaCard(card)
        is ChatCard.Apps -> com.anisync.android.presentation.home.cards.AppsCard(card, onOpen = { viewModel.launch(it.packageName, it.url) })
        is ChatCard.OpenedApp -> com.anisync.android.presentation.home.cards.OpenedAppCard(card)
    }
}
