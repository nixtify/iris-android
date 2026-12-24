@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.anisync.android.presentation.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.toShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Dp
import com.anisync.android.presentation.components.orion.orionTonal
import com.anisync.android.presentation.home.cards.entryIcon
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.TimePickerDialogDefaults
import androidx.compose.material3.TimePickerDisplayMode
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.iris.local.EntryKind
import app.iris.local.LocalEntry
import app.iris.skills.ClockFormat
import app.iris.ui.timer.SequenceChoice
import app.iris.ui.timer.SequenceDraft
import app.iris.ui.timer.SequenceEditor
import com.anisync.android.R
import com.anisync.android.presentation.components.orion.OrionCtaButton
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit

/** What the editor's fields hold. [entries] turns them into what is saved, or names what is still missing in [error]. */
private class EditorFields(page: Editing, lists: List<String>, defaultList: String, private val defaultSequence: String, private val zone: ZoneId) {
    val kind = page.kind
    val entry = page.entry
    // An existing reminder opens with its own time; a new one with the next full hour.
    private val start = entry?.dueAt?.let { Instant.ofEpochMilli(it).atZone(zone) } ?: ZonedDateTime.now(zone).plusHours(1).truncatedTo(ChronoUnit.HOURS)

    var title by mutableStateOf(entry?.title.orEmpty())
    var list by mutableStateOf(entry?.collection ?: page.list.ifBlank { lists.firstOrNull() ?: defaultList })
    var date by mutableStateOf(maxOf(start.toLocalDate(), LocalDate.now(zone)))
    var time by mutableStateOf(LocalTime.of(start.hour, start.minute))
    var repeat by mutableStateOf(entry?.repeat.orEmpty())
    var hours by mutableStateOf("0")
    var minutes by mutableStateOf("5")
    var seconds by mutableStateOf("0")
    /** The steps of a sequence. They stay while the user looks at the single timer again. */
    var sequence = SequenceDraft()
        private set
    var inSteps by mutableStateOf(false)
    var error by mutableStateOf<Int?>(null)

    /** What was written, as text. The word about a mistake is not in it: saving finds it again. */
    fun written(): List<Any> = listOf(title, list, date.toString(), time.toString(), repeat, hours, minutes, seconds, inSteps, ArrayList(sequence.written()))

    /** Takes back what [written] gave. */
    fun read(from: List<Any>) = apply {
        val texts = from.filterIsInstance<String>()
        title = texts[0]; list = texts[1]; date = LocalDate.parse(texts[2]); time = LocalTime.parse(texts[3]); repeat = texts[4]
        hours = texts[5]; minutes = texts[6]; seconds = texts[7]
        inSteps = from[8] as Boolean
        sequence = SequenceDraft.read((from[9] as List<*>).filterIsInstance<String>())
    }

    /** The weekdays (1 = Monday) the reminder comes back on. */
    val days: Set<Int> get() = when {
        repeat.startsWith("days:") -> repeat.removePrefix("days:").split(',').mapNotNull(String::toIntOrNull).toSet()
        repeat == "weekly" -> setOf(date.dayOfWeek.value)
        repeat == "daily" -> (1..7).toSet()
        repeat == "weekdays" -> (1..5).toSet()
        else -> emptySet()
    }

    fun toggleDay(day: Int) {
        val next = days.toMutableSet().apply { if (!add(day)) remove(day) }
        repeat = if (next.isEmpty()) "" else "days:" + next.sorted().joinToString(",")
    }

    /** The entries to save, or null with [error] set. A new list entry may be several lines, one entry each. */
    fun entries(now: Long = System.currentTimeMillis()): List<LocalEntry>? {
        fun fail(reason: Int): List<LocalEntry>? { error = reason; return null }
        val text = title.trim()
        if (kind == EntryKind.TIMER && inSteps) {
            val wrong = sequence.error
            return if (wrong != null) fail(wrong) else listOf(sequence.entry(text.ifBlank { defaultSequence }, now))
        }
        if (kind == EntryKind.TIMER) {
            val h = hours.toLongOrNull() ?: 0L
            val m = minutes.toLongOrNull() ?: 0L
            val s = seconds.toLongOrNull() ?: 0L
            val length = h * 3600 + m * 60 + s
            if (length <= 0 || m > 59 || s > 59) return fail(R.string.timer_invalid_duration)
            return listOf(LocalEntry(kind = kind, title = text.ifBlank { "Timer" }, dueAt = now + length * 1000, createdAt = now, durationMs = length * 1000))
        }
        val listName = app.iris.core.EntryCards.collectionName(list)
        if (text.isEmpty() || (kind == EntryKind.LIST_ITEM && listName.isEmpty())) return fail(R.string.local_required)
        if (kind == EntryKind.LIST_ITEM && entry == null) {
            return text.lines().map(String::trim).filter(String::isNotEmpty).map { LocalEntry(kind = kind, title = it, collection = listName) }
        }
        val base = entry ?: LocalEntry(kind = kind, title = text)
        if (kind != EntryKind.REMINDER) return listOf(base.copy(title = text, collection = if (kind == EntryKind.LIST_ITEM) listName else ""))

        val local = date.atTime(time)
        // A clock time inside a clock change is not guessed.
        if (zone.rules.getValidOffsets(local).size != 1) return fail(R.string.local_invalid_dst)
        val at = local.atZone(zone).toInstant().toEpochMilli()
        val planned = base.copy(title = text, dueAt = at, repeat = repeat, pending = true, zone = zone.id, atTime = time.toString())
        val offDay = (repeat == "weekdays" && local.dayOfWeek.value > 5) || (repeat.startsWith("days:") && local.dayOfWeek.value !in days)
        return when {
            // A repeating reminder simply starts with its next turn; a single one must lie ahead.
            at <= now -> planned.nextAfter(now)?.let(::listOf) ?: fail(R.string.local_invalid_time)
            offDay -> listOf(planned.nextAfter(at) ?: planned)
            else -> listOf(planned)
        }
    }
}

/**
 * The editor, a page of its own that slides in like a settings page: back and delete on top, the kind's shape and the
 * page's name below, then the fields. A reminder's day and time are picked in Material's own dialogs; a list entry names
 * its list, with the existing lists one tap away; a timer takes hours, minutes and seconds, or several steps. Save stays reachable at the bottom.
 */
@Composable
internal fun EntryEditor(page: Editing, title: String, lists: List<String>, topInset: Dp, onBack: () -> Unit, onDelete: (() -> Unit)?, onSave: (LocalEntry) -> Unit, onSaveAll: (List<LocalEntry>) -> Unit, onFooter: (heightPx: Int) -> Unit = {}) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val zone = remember { ZoneId.systemDefault() }
    val defaultList = stringResource(R.string.local_default_list)
    val defaultSequence = stringResource(R.string.sequence_title)
    fun empty() = EditorFields(page, lists, defaultList, defaultSequence, zone)
    // What was written outlives a turn of the phone, like the editor itself.
    val fields = rememberSaveable(page, saver = listSaver<EditorFields, Any>({ it.written() }, { empty().read(it) })) { empty() }
    val kind = fields.kind
    val multiline = kind == EntryKind.NOTE || kind == EntryKind.LIST_ITEM
    val (accent, shape) = heroLook(kind)
    val tone = orionTonal(accent)
    var pickDate by rememberSaveable { mutableStateOf(false) }
    var pickTime by rememberSaveable { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).navigationBarsPadding().imePadding().testTag("entry-editor")) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = topInset + 4.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                FilledTonalIconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.local_back)) }
                Spacer(Modifier.weight(1f))
                if (onDelete != null) FilledTonalIconButton(onClick = onDelete, shapes = IconButtonDefaults.shapes()) { Icon(Icons.Outlined.DeleteOutline, stringResource(R.string.local_delete)) }
            }
            Row(Modifier.padding(start = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.size(52.dp).background(tone.first, shape.toShape()), contentAlignment = Alignment.Center) { Icon(entryIcon(kind), null, tint = tone.second) }
                Text(title, style = MaterialTheme.typography.headlineMediumEmphasized, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (kind == EntryKind.LIST_ITEM) {
                // Once a name stands in the field its hint is gone, so the field is named above it.
                Label(stringResource(R.string.local_collection))
                SoftField(
                    value = fields.list, onChange = { fields.list = it.take(100); fields.error = null },
                    hint = stringResource(R.string.local_collection), singleLine = true, modifier = Modifier.testTag("entry-list-name"),
                )
                if (lists.any { !it.equals(fields.list, true) }) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    lists.take(8).forEach { name -> Choice(name.equals(fields.list, true), name) { fields.list = name; fields.error = null } }
                }
            }
            if (kind == EntryKind.TIMER) SequenceChoice(fields.inSteps) { fields.inSteps = it; fields.error = null }
            SoftField(
                value = fields.title, onChange = { if (it.length <= 500) { fields.title = it; fields.error = null } },
                hint = stringResource(when (kind) { EntryKind.NOTE -> R.string.local_title_note; EntryKind.LIST_ITEM -> R.string.local_title_item; EntryKind.TIMER -> if (fields.inSteps) R.string.sequence_name else R.string.timer_name; EntryKind.REMINDER -> R.string.local_title_reminder }),
                singleLine = false, minLines = if (multiline) 4 else 1, maxLines = if (multiline) 10 else 3,
                modifier = Modifier.testTag("entry-title"),
            )
            if (kind == EntryKind.LIST_ITEM && fields.entry == null) Text(
                stringResource(R.string.list_multiline_hint), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 12.dp),
            )
            if (kind == EntryKind.TIMER && fields.inSteps) SequenceEditor(fields.sequence) { fields.error = null }
            if (kind == EntryKind.TIMER && !fields.inSteps) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DurationField(fields.hours, { fields.hours = it.take(4); fields.error = null }, stringResource(R.string.timer_hours), Modifier.weight(1f).testTag("duration-hours"))
                DurationField(fields.minutes, { fields.minutes = it.take(2); fields.error = null }, stringResource(R.string.timer_minutes), Modifier.weight(1f).testTag("duration-minutes"))
                DurationField(fields.seconds, { fields.seconds = it.take(2); fields.error = null }, stringResource(R.string.timer_seconds), Modifier.weight(1f).testTag("duration-seconds"))
            }
            if (kind == EntryKind.REMINDER) {
                WhenCard(
                    date = fields.date, time = fields.time, today = LocalDate.now(zone), tone = tone,
                    onDate = { fields.date = it; fields.error = null }, onTime = { fields.time = it; fields.error = null },
                    onPickDate = { pickDate = true }, onPickTime = { pickTime = true },
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Label(stringResource(R.string.local_repeat))
                    RepeatButtons(fields.repeat) { fields.repeat = it; fields.error = null }
                    // Seven in a row where they fit; on a narrow screen four and three, centred.
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        FlowRow(
                            Modifier.fillMaxWidth(), maxItemsInEachRow = if (maxWidth < 320.dp) 4 else 7,
                            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            val days = fields.days
                            DayOfWeek.entries.forEach { day ->
                                FilledTonalIconToggleButton(
                                    checked = day.value in days, onCheckedChange = { fields.toggleDay(day.value); fields.error = null },
                                    shapes = IconButtonDefaults.toggleableShapes(),
                                    modifier = Modifier.semantics { contentDescription = day.getDisplayName(TextStyle.FULL, locale) },
                                ) { Text(day.getDisplayName(TextStyle.NARROW, locale), style = MaterialTheme.typography.labelLarge, maxLines = 1) }
                            }
                        }
                    }
                }
            }
        }
        Column(Modifier.onSizeChanged { onFooter(it.height) }.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            fields.error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("entry-error")) }
            OrionCtaButton(stringResource(R.string.local_save), onClick = {
                val result = fields.entries() ?: return@OrionCtaButton
                if (result.size == 1) onSave(result.single()) else if (result.isNotEmpty()) onSaveAll(result)
            }, icon = Icons.Outlined.Check, modifier = Modifier.testTag("entry-save"))
        }
    }

    if (pickDate) {
        val today = remember { LocalDate.now(zone).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }
        val picker = rememberDatePickerState(
            initialSelectedDateMillis = fields.date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = object : SelectableDates { override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= today },
        )
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton(onClick = {
                    picker.selectedDateMillis?.let { fields.date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate(); fields.error = null }
                    pickDate = false
                }) { Text(stringResource(R.string.local_ok)) }
            },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text(stringResource(R.string.local_cancel)) } },
        ) { DatePicker(picker) }
    }
    if (pickTime) {
        val picker = rememberTimePickerState(fields.time.hour, fields.time.minute, ClockFormat.is24(context, locale))
        var typed by rememberSaveable { mutableStateOf(false) }
        val mode = if (typed) TimePickerDisplayMode.Input else TimePickerDisplayMode.Picker
        TimePickerDialog(
            onDismissRequest = { pickTime = false },
            confirmButton = {
                TextButton(onClick = { fields.time = LocalTime.of(picker.hour, picker.minute); fields.error = null; pickTime = false }) { Text(stringResource(R.string.local_ok)) }
            },
            dismissButton = { TextButton(onClick = { pickTime = false }) { Text(stringResource(R.string.local_cancel)) } },
            title = { TimePickerDialogDefaults.Title(displayMode = mode) },
            modeToggleButton = {
                TimePickerDialogDefaults.DisplayModeToggle(
                    onDisplayModeChange = { typed = !typed },
                    displayMode = mode,
                )
            },
        ) { if (mode == TimePickerDisplayMode.Picker) TimePicker(picker) else TimeInput(picker) }
    }
}

@Composable
private fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmallEmphasized, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 12.dp))
}

/**
 * Where text is typed: a soft, fully rounded tonal block in large type, without the outline, underline and floating label
 * of the stock field. The hint sits inside until something is written.
 */
@Composable
internal fun SoftField(
    value: String, onChange: (String) -> Unit, hint: String, singleLine: Boolean, modifier: Modifier = Modifier,
    minLines: Int = 1, maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    textStyle: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.titleLarge,
    keyboard: KeyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), suffix: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    TextField(
        value = value, onValueChange = onChange,
        placeholder = { Text(hint, style = textStyle, color = colors.onSurfaceVariant.copy(alpha = .6f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth(), textAlign = textStyle.textAlign) },
        suffix = suffix?.let { { Text(it, style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant, maxLines = 1) } },
        textStyle = textStyle, singleLine = singleLine, minLines = minLines, maxLines = maxLines, keyboardOptions = keyboard,
        shape = MaterialTheme.shapes.extraLarge,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = colors.surfaceContainerHighest, unfocusedContainerColor = colors.surfaceContainerHigh,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent,
        ),
        modifier = modifier.fillMaxWidth(),
    )
}

/** One choice among a few (a list, a day, a time of day): a toggle button whose shape answers the touch, instead of a stock chip. */
@Composable
private fun Choice(selected: Boolean, label: String, onClick: () -> Unit) {
    ToggleButton(
        checked = selected, onCheckedChange = { onClick() },
        shapes = ToggleButtonDefaults.shapesFor(40.dp), modifier = Modifier.heightIn(min = 40.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
    ) { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 180.dp)) }
}

/** The usual times of day, one tap each. Any other time comes from the clock behind the large figures. */
private val QuickTimes = listOf(LocalTime.of(8, 0), LocalTime.of(12, 0), LocalTime.of(18, 0), LocalTime.of(21, 0))

/**
 * When the reminder is due, as the page's centrepiece in the page's accent: the time in large figures (a tap opens the
 * clock), the day below it (a tap opens the calendar), and today, tomorrow and the usual times one tap away.
 */
@Composable
private fun WhenCard(
    date: LocalDate, time: LocalTime, today: LocalDate, tone: Pair<Color, Color>,
    onDate: (LocalDate) -> Unit, onTime: (LocalTime) -> Unit, onPickDate: () -> Unit, onPickTime: () -> Unit,
) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val clock = ClockFormat.formatter(context, locale)
    Surface(shape = MaterialTheme.shapes.extraLarge, color = tone.first, contentColor = tone.second, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 12.dp)) {
            Column(Modifier.fillMaxWidth().clickable(onClickLabel = stringResource(R.string.local_when), onClick = onPickTime).padding(horizontal = 20.dp, vertical = 4.dp).testTag("entry-time")) {
                Text(clock.format(time), style = MaterialTheme.typography.displayLargeEmphasized.copy(fontFeatureSettings = "tnum"), maxLines = 1)
            }
            Row(
                Modifier.fillMaxWidth().clickable(onClickLabel = stringResource(R.string.local_pick_date), onClick = onPickDate).padding(horizontal = 20.dp, vertical = 8.dp).testTag("entry-date"),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Outlined.CalendarMonth, null, Modifier.size(20.dp))
                Text(date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale)), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Choice(date == today, stringResource(R.string.local_today)) { onDate(today) }
                Choice(date == today.plusDays(1), stringResource(R.string.local_tomorrow)) { onDate(today.plusDays(1)) }
                QuickTimes.forEach { quick -> Choice(time == quick, clock.format(quick)) { onTime(quick) } }
            }
        }
    }
}

/** Once, daily or on weekdays, as one connected group. Single weekdays are chosen in the row below it. */
@Composable
private fun RepeatButtons(repeat: String, onSelect: (String) -> Unit) {
    val options = listOf("" to R.string.local_repeat_once, "daily" to R.string.local_repeat_daily, "weekdays" to R.string.local_repeat_weekdays)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        options.forEachIndexed { index, (value, label) ->
            ToggleButton(
                checked = repeat == value, onCheckedChange = { onSelect(value) },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("repeat-${value.ifEmpty { "once" }}"),
                shapes = when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                contentPadding = PaddingValues(horizontal = 4.dp),
            ) {
                // The three share one row; large type shrinks a little before it is cut.
                Text(stringResource(label), maxLines = 1, overflow = TextOverflow.Ellipsis, autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = MaterialTheme.typography.labelLarge.fontSize))
            }
        }
    }
}

/** Hours, minutes or seconds: large centred figures in the same soft block, with what they count below. */
@Composable
private fun DurationField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp), modifier = modifier) {
        SoftField(
            value = value, onChange = { onChange(it.filter(Char::isDigit)) }, hint = "0", singleLine = true,
            textStyle = MaterialTheme.typography.displaySmallEmphasized.copy(fontFeatureSettings = "tnum", textAlign = TextAlign.Center),
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
