package com.anisync.android.presentation.home

import androidx.compose.runtime.Composable
import app.iris.assistant.ChatCard

/** Draws whichever card an answer carries. Each kind has its own file and look. [viewModel]: null where nothing on a card can be tapped anyway. */
@Composable
fun ChatCardView(card: ChatCard, viewModel: HomeViewModel?) {
    when (card) {
        is ChatCard.LocalItems -> com.anisync.android.presentation.home.cards.LocalItemsCard(card) { viewModel?.openLibrary(runCatching { app.iris.local.EntryKind.valueOf(card.kind) }.getOrDefault(app.iris.local.EntryKind.REMINDER)) }
        is ChatCard.Tasks -> com.anisync.android.presentation.home.cards.TasksCard(card)
        is ChatCard.MediaList -> com.anisync.android.presentation.home.cards.MediaListCard(card)
        is ChatCard.Weather -> com.anisync.android.presentation.home.cards.WeatherCard(card)
        is ChatCard.WeatherWeek -> com.anisync.android.presentation.home.cards.WeatherWeekCard(card)
        is ChatCard.WeatherHourly -> com.anisync.android.presentation.home.cards.WeatherHourlyCard(card)
        is ChatCard.Overview -> {
            val weekAsk = androidx.compose.ui.res.stringResource(com.anisync.android.R.string.glance_week_query)
            com.anisync.android.presentation.home.cards.GlanceCard(card.glance, onWeek = if (card.glance.weather != null) ({ viewModel?.send(weekAsk) }) else null)
        }
        is ChatCard.Contacts -> com.anisync.android.presentation.home.cards.ContactsCard(card, onCall = { viewModel?.dial(it.number) })
        is ChatCard.Agenda -> com.anisync.android.presentation.home.cards.AgendaCard(card)
        is ChatCard.Apps -> com.anisync.android.presentation.home.cards.AppsCard(card, onOpen = { viewModel?.launch(it.packageName, it.url) })
        is ChatCard.Lyrics -> com.anisync.android.presentation.home.cards.LyricsCard(card)
        is ChatCard.Status -> com.anisync.android.presentation.home.cards.StatusCard(card)
        is ChatCard.Room -> com.anisync.android.presentation.home.cards.RoomCard(card)
        is ChatCard.Lesson -> com.anisync.android.presentation.home.cards.SingleLessonCard(card)
        is ChatCard.Timetable -> com.anisync.android.presentation.home.cards.TimetableCard(card)
        is ChatCard.Homework -> com.anisync.android.presentation.home.cards.HomeworkCard(card)
        is ChatCard.Exams -> com.anisync.android.presentation.home.cards.ExamsCard(card)
        is ChatCard.Messages -> com.anisync.android.presentation.home.cards.MessagesCard(card)
        is ChatCard.Ring -> com.anisync.android.presentation.home.cards.RingCard(card)
        is ChatCard.Stopped -> app.iris.ui.chat.StoppedCard(card)
        ChatCard.NotificationAccess -> com.anisync.android.presentation.home.cards.NotificationAccessCard()
        is ChatCard.OpenedApp -> com.anisync.android.presentation.home.cards.OpenedAppCard(card)
    }
}
