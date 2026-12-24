@file:OptIn(ExperimentalMaterial3Api::class)

package app.iris.ui.topics

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.iris.history.PastTalk
import app.iris.history.Topics
import app.iris.ui.list.SheetTitle
import com.anisync.android.R
import com.anisync.android.presentation.components.AppAlertDialog
import com.anisync.android.presentation.components.AppModalBottomSheet
import com.anisync.android.presentation.settings.components.IrisDialog
import com.anisync.android.presentation.settings.components.IrisTextField
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** What the [model] has to ask before it does something. */
@Composable
internal fun TopicAsks(model: TopicsModel) {
    when (val ask = model.ask) {
        null -> Unit
        is TopicsModel.Ask.Title -> TitleDialog(ask, model)
        is TopicsModel.Ask.Place -> AppModalBottomSheet(model::dismiss) { Places(ask, model) }
        is TopicsModel.Ask.DeleteTopic -> {
            val name = ask.topic.name
            val span = datesOf(ask.talks)
            DeleteDialog(
                stringResource(R.string.topic_delete_ask),
                if (span == null) stringResource(R.string.topic_delete_none, name) else pluralStringResource(R.plurals.topic_delete_what, ask.talks.size, ask.talks.size, name, span),
                summed = span != null, model,
            )
        }
        is TopicsModel.Ask.DeleteTalk -> DeleteDialog(stringResource(R.string.talk_delete_ask), stringResource(R.string.talk_delete_what, dateOf(ask.talk.lastAt)), summed = true, model)
    }
}

@Composable
private fun TitleDialog(ask: TopicsModel.Ask.Title, model: TopicsModel) {
    var title by rememberSaveable(ask) { mutableStateOf(ask.topic?.title.orEmpty()) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(ask) { focus.requestFocus() }
    IrisDialog(
        title = stringResource(if (ask.topic == null) R.string.topic_new else R.string.topic_rename), confirmLabel = stringResource(R.string.topic_save), cancelLabel = stringResource(R.string.cancel),
        confirmEnabled = TopicsModel.cleaned(title) != null, onConfirm = { model.name(title) }, onDismiss = model::dismiss,
    ) {
        IrisTextField(
            title, { title = it.take(Topics.LONGEST_TITLE) }, stringResource(R.string.topic_title_hint), Modifier.focusRequester(focus).testTag("topic-title"),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        )
    }
}

/** Names everything that goes, and what stays. */
@Composable
private fun DeleteDialog(title: String, what: String, summed: Boolean, model: TopicsModel) = AppAlertDialog(
    onDismissRequest = model::dismiss,
    title = { Text(title) },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
            Text(what)
            if (summed) Text(stringResource(R.string.topic_delete_kept))
        }
    },
    confirmButton = { TextButton(model::delete) { Text(stringResource(R.string.topic_delete), color = MaterialTheme.colorScheme.error) } },
    dismissButton = { TextButton(model::dismiss) { Text(stringResource(R.string.cancel)) } },
)

@Composable
internal fun Places(ask: TopicsModel.Ask.Place, model: TopicsModel) {
    LazyColumn(Modifier.fillMaxWidth().testTag("places"), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
        item { SheetTitle(stringResource(R.string.topic_move)) }
        item { PlaceRow(Icons.Outlined.Add, stringResource(R.string.topic_new)) { model.askNewTopic(ask.talk) } }
        items(model.all, key = { it.id }) { topic -> PlaceRow(Icons.Outlined.Forum, topic.name) { model.file(ask.talk, topic) } }
    }
}

@Composable
private fun PlaceRow(icon: ImageVector, name: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 8.dp, vertical = 8.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** From the first to the last talk, or the one day; null without a talk. */
@Composable
private fun datesOf(talks: List<PastTalk>): String? {
    val (first, last) = talks.span() ?: return null
    val from = dateOf(first)
    val to = dateOf(last)
    return if (from == to) from else stringResource(R.string.topic_dates, from, to)
}

@Composable
private fun dateOf(at: Instant): String =
    at.atZone(ZoneId.systemDefault()).toLocalDate().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(LocalConfiguration.current.locales[0]))
