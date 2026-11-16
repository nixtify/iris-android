@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package app.iris.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.test.core.app.ApplicationProvider
import app.iris.assistant.Clarifier
import app.iris.local.EntryKind
import com.anisync.android.R
import com.anisync.android.data.AppSettings
import com.anisync.android.presentation.home.ClarifyCloud
import com.anisync.android.presentation.home.FloatingComposer
import com.anisync.android.presentation.home.LocalLibraryScreen
import com.anisync.android.presentation.settings.ExpressiveCategoryItem
import com.anisync.android.presentation.settings.SettingsIdentityCard
import com.anisync.android.presentation.settings.SettingsGroup
import com.anisync.android.presentation.util.LocalAppSettings
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Real Compose interaction/rendering on Android's host runtime. Not a physical-device test. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h850dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2UiRenderTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private fun offers() = Clarifier.offers(listOf(
        org.stypox.dicio.iris.nlu.Prediction("alarm_set", .44f),
        org.stypox.dicio.iris.nlu.Prediction("timer_set", .33f),
        org.stypox.dicio.iris.nlu.Prediction("time", .21f)), "stelle einen wackwb", true)

    @Composable private fun Theme(dark: Boolean = false, motion: Boolean = false, content: @Composable () -> Unit) {
        val settings = remember(motion) { AppSettings(context).apply { setBouncyAnimations(motion) } }
        CompositionLocalProvider(LocalAppSettings provides settings) {
            com.anisync.android.ui.theme.AppTheme(darkTheme = dark, dynamicColor = false) { content() }
        }
    }
    private fun capture(name: String, node: SemanticsNodeInteraction = compose.onRoot()) {
        compose.waitForIdle()
        if (compose.onAllNodesWithTag("library-content-loading").fetchSemanticsNodes().isNotEmpty()) {
            compose.waitUntil(20000) { compose.onAllNodesWithTag("library-content-ready").fetchSemanticsNodes().isNotEmpty() }
        }
        val dir = File(System.getProperty("iris.screenshotDir")); dir.mkdirs()
        File(dir, "$name.png").outputStream().use { node.captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun listBatchRollsBackWhenAnItemIsInvalid() {
        val store = app.iris.local.LocalStore(context)
        val first = app.iris.local.LocalEntry(kind = EntryKind.LIST_ITEM, title = "Milk", collection = "Shopping")
        val invalid = app.iris.local.LocalEntry(kind = EntryKind.LIST_ITEM, title = "", collection = "Shopping")
        try { store.putAll(listOf(first, invalid)); fail("Invalid item must fail the batch") }
        catch (_: IllegalArgumentException) { assertNull(store.get(first.id)) }
        finally { store.delete(first.id); store.delete(invalid.id) }
    }
    @Test fun draggingAfterALongPressSelectsTheTimerShortcut() {
        var choice: com.anisync.android.presentation.home.MicShortcut? = null
        compose.setContent { Theme { Box(Modifier.fillMaxSize()) {
            com.anisync.android.presentation.home.ShortcutMic(false, {}, { choice = it }, modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp))
        } } }
        compose.onNodeWithContentDescription(context.getString(R.string.home_mic)).performTouchInput {
            down(center); advanceEventTime(800); moveBy(Offset(-224f, 0f)); up()
        }
        compose.runOnIdle { assertEquals(com.anisync.android.presentation.home.MicShortcut.TIMER, choice) }
    }
    @Test fun renderFullLibrariesAndEditors() {
        var kind by mutableStateOf(EntryKind.REMINDER)
        compose.setContent { Theme { key(kind) { LocalLibraryScreen(kind, {}) } } }
        capture("library-reminders", compose.onNodeWithTag("library-window"))
        compose.onNodeWithTag("library-add").performClick()
        capture("editor-reminder", compose.onNodeWithTag("library-window"))
        compose.runOnIdle { kind = EntryKind.TIMER }
        capture("library-timers", compose.onNodeWithTag("library-window"))
        compose.onNodeWithTag("library-add").performClick()
        capture("editor-timer", compose.onNodeWithTag("library-window"))
        compose.runOnIdle { kind = EntryKind.LIST_ITEM }
        capture("library-lists", compose.onNodeWithTag("library-window"))
        compose.onNodeWithTag("library-add").performClick()
        compose.onNodeWithTag("entry-list-name").performTextClearance()
        compose.onNodeWithTag("entry-list-name").performTextInput("Einkauf")
        compose.onNodeWithTag("entry-title").performTextInput("Milch\nBrot\nÄpfel")
        capture("editor-list", compose.onNodeWithTag("library-window"))
        compose.runOnIdle { kind = EntryKind.NOTE }
        compose.onNodeWithTag("library-add").performClick()
        capture("editor-note", compose.onNodeWithTag("library-window"))
    }
    @Test fun renderTheRealSettingsHubWithoutABanner() {
        compose.setContent { Theme { com.anisync.android.presentation.settings.SettingsHub({}, {}, "0 B") } }
        compose.onNodeWithText(context.getString(R.string.settings_personal_title)).assertDoesNotExist()
        capture("settings-hub")
        val field = compose.onNode(hasSetTextAction())
        val before = field.fetchSemanticsNode().boundsInRoot.top
        field.performTextInput("Speicher")
        compose.runOnIdle { assertEquals(before, field.fetchSemanticsNode().boundsInRoot.top) }
        capture("settings-search")
    }
    @Test fun renderTheShortcutArc() {
        compose.setContent { Theme {
            val choices by LocalAppSettings.current.micShortcuts.collectAsState()
            Box(Modifier.background(MaterialTheme.colorScheme.background).padding(16.dp).testTag("arc-preview")) {
                com.anisync.android.presentation.home.ShortcutMenu(choices, -1, expanded = true, motion = false, onPick = {})
                com.anisync.android.presentation.home.FloatingMicButton(false, {}, Modifier.align(Alignment.BottomEnd))
            }
        } }
        capture("mic-shortcuts", compose.onNodeWithTag("arc-preview"))
    }
    /** The pictures of the README: dark theme, invented data only. */
    @Test fun renderTheReadmeShowcaseInDarkTheme() {
        var page by mutableIntStateOf(0)
        compose.setContent { Theme(dark = true) { androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            when (page) {
                0 -> com.anisync.android.presentation.settings.SettingsHub({}, {}, "0 B")
                1 -> com.anisync.android.presentation.onboarding.WelcomeStep({})
                2 -> Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    com.anisync.android.presentation.home.ChatBubble(com.anisync.android.presentation.home.Speaker.USER, "Wo muss ich als nächstes hin?")
                    com.anisync.android.presentation.home.cards.RoomCard(app.iris.assistant.ChatCard.Room("Nächste Stunde", "Biologie", "B12", "Frau Muster", "10:45–11:30", app.iris.assistant.LessonMark.REGULAR, null))
                    com.anisync.android.presentation.home.ChatBubble(com.anisync.android.presentation.home.Speaker.USER, "Was steht heute an?")
                    com.anisync.android.presentation.home.cards.AgendaCard(app.iris.assistant.ChatCard.Agenda("Donnerstag, 12. November", listOf(
                        app.iris.assistant.ChatCard.Agenda.Entry("Besprechung mit dem Projektteam", "09:00–09:30", false),
                        app.iris.assistant.ChatCard.Agenda.Entry("Unterlagen abholen", "16:00", false))))
                }
                else -> Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    com.anisync.android.presentation.home.cards.TimetableCard(app.iris.assistant.ChatCard.Timetable(listOf(app.iris.assistant.ChatCard.Timetable.Day("Morgen", listOf(
                        app.iris.assistant.ChatCard.Timetable.Row.Lesson("07:50", "08:35", "Mathematik", "A1.2", app.iris.assistant.LessonMark.REGULAR, null, durationMinutes = 45),
                        app.iris.assistant.ChatCard.Timetable.Row.Lesson("08:40", "09:25", "Chemie", "B14", app.iris.assistant.LessonMark.CHANGED, "Vertretung", durationMinutes = 45),
                        app.iris.assistant.ChatCard.Timetable.Row.Lesson("09:30", "10:15", "Sport", null, app.iris.assistant.LessonMark.CANCELLED, "Entfall", durationMinutes = 45))))))
                    com.anisync.android.presentation.home.cards.HomeworkCard(app.iris.assistant.ChatCard.Homework(listOf(
                        app.iris.assistant.ChatCard.Homework.Item("Mathematik", "Aufgaben 3 bis 5 auf Seite 42", "Fr.", false),
                        app.iris.assistant.ChatCard.Homework.Item("Englisch", "Vokabeln lernen", "Mo.", true))))
                    com.anisync.android.presentation.home.cards.ExamsCard(app.iris.assistant.ChatCard.Exams(listOf(
                        app.iris.assistant.ChatCard.Exams.Item("Mo. 16.11.", "08:00–09:30", "Geschichte", "Klausur", "A1.1"))))
                }
            }
        } } }
        capture("readme-settings-hub")
        compose.runOnIdle { page = 1 }; capture("readme-welcome")
        compose.runOnIdle { page = 2 }; capture("readme-chat-cards")
        compose.runOnIdle { page = 3 }; capture("readme-school-cards")
    }
    @Test fun renderTheWelcomePage() {
        compose.setContent { Theme { com.anisync.android.presentation.onboarding.WelcomeStep({}) } }
        capture("welcome")
    }
    @Test fun untisActionsDoNotOverlapAndLoginExposesUsernameAutofill() {
        val vm = com.anisync.android.presentation.settings.services.ServicesViewModel(context)
        var configured by mutableStateOf(true)
        compose.setContent { Theme { Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(16.dp)) {
            com.anisync.android.presentation.settings.services.UntisSection(com.anisync.android.presentation.settings.services.ServicesUiState(untisConfigured = configured), vm)
        } } }
        val a = compose.onNodeWithContentDescription(context.getString(R.string.untis_test)).fetchSemanticsNode().boundsInRoot
        val b = compose.onNodeWithContentDescription(context.getString(R.string.untis_remove)).fetchSemanticsNode().boundsInRoot
        assertTrue(a.right <= b.left || b.right <= a.left)
        capture("untis-actions")
        compose.runOnIdle { configured = false }
        compose.onNode(hasClickAction() and hasText(context.getString(R.string.services_section_school))).performClick()
        compose.onNode(SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.ContentType, androidx.compose.ui.autofill.ContentType.Username)).assertExists()
        capture("untis-login", compose.onNodeWithTag("iris-dialog"))
    }
    @Test fun renderLumoSettingsAndTheModelPickerWithoutANetworkSession() {
        val vm = com.anisync.android.presentation.settings.ai.AiProviderViewModel(context)
        val lumo = org.stypox.dicio.iris.provider.CloudProviderId.LUMO
        val ui = com.anisync.android.presentation.settings.ai.AiProviderUiState()
        compose.setContent { Theme {
            var sheet by remember { mutableStateOf<com.anisync.android.presentation.settings.ai.AiSheet?>(null) }
            Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(16.dp)) {
                SettingsGroup {
                    com.anisync.android.presentation.settings.ai.ProviderAccess(lumo, ui, vm, {}) { sheet = it }
                    com.anisync.android.presentation.settings.ai.ProviderModel(lumo, ui, vm) { sheet = it }
                }
            }
            com.anisync.android.presentation.settings.ai.ProviderSheets(sheet, ui, vm) { sheet = null }
        } }
        capture("lumo-settings")
        compose.onNodeWithText(context.getString(R.string.ai_model)).performClick()
        capture("lumo-model-picker", compose.onNodeWithTag("choice-sheet"))
    }
    @Config(qualifiers = "en-rUS-w393dp-h850dp-xhdpi")
    @Test fun englishReminderEditorRespectsTheExplicit24HourSetting() {
        app.iris.skills.ClockFormat.setMode(context, app.iris.skills.ClockFormat.H24)
        compose.setContent { Theme { LocalLibraryScreen(EntryKind.REMINDER, {}) } }
        compose.onNodeWithTag("library-add").performClick()
        compose.onNodeWithText("AM").assertDoesNotExist()
        compose.onNodeWithText("PM").assertDoesNotExist()
        capture("editor-reminder-english-24h", compose.onNodeWithTag("library-window"))
    }
    @Test fun onlyAShortCompletedTapStartsAudio() {
        var audioStarts = 0
        var menus = 0
        var selected: com.anisync.android.presentation.home.MicShortcut? = null
        compose.setContent { Theme { Box(Modifier.fillMaxSize()) {
            com.anisync.android.presentation.home.ShortcutMic(false, { audioStarts++ }, { selected = it }, Modifier.align(Alignment.BottomEnd).padding(16.dp), onMenuOpen = { menus++ })
        } } }
        val mic = compose.onNodeWithContentDescription(context.getString(R.string.home_mic))
        mic.performTouchInput { down(center) }
        compose.runOnIdle { assertEquals(0, audioStarts) }
        mic.performTouchInput { advanceEventTime(80); up() }
        compose.runOnIdle { assertEquals(1, audioStarts) }
        mic.performTouchInput { down(center); advanceEventTime(800); up() }
        compose.runOnIdle { assertEquals(1, audioStarts); assertNull(selected); assertEquals(1, menus) }
        mic.performTouchInput { down(center); advanceEventTime(800); moveBy(Offset(-224f, 0f)); up() }
        compose.runOnIdle { assertEquals(1, audioStarts); assertEquals(com.anisync.android.presentation.home.MicShortcut.TIMER, selected) }
    }
    @Test fun theShortcutArcShowsIconsWithoutVisibleLabels() {
        var focus by mutableIntStateOf(-1)
        compose.setContent { Theme {
            val choices by LocalAppSettings.current.micShortcuts.collectAsState()
            com.anisync.android.presentation.home.ShortcutMenu(choices, focus, expanded = true, motion = false, onPick = {})
        } }
        compose.onNodeWithContentDescription(context.getString(R.string.local_reminders)).assertExists()
        compose.onNodeWithText(context.getString(R.string.local_reminders)).assertDoesNotExist()
        compose.runOnIdle { focus = 1 }
        compose.onNodeWithText(context.getString(R.string.local_reminders)).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.local_timers)).assertDoesNotExist()
    }
    @Test fun theAssistantWindowOpensTheAppOnTheChosenLibraryTab() {
        val intent = com.anisync.android.MainActivity.open(context, EntryKind.TIMER)
        assertEquals(com.anisync.android.MainActivity::class.java.name, intent.component?.className)
        assertTrue(intent.extras?.keySet().orEmpty().any { intent.getStringExtra(it) == EntryKind.TIMER.name })
        assertTrue(com.anisync.android.MainActivity.open(context, null).extras?.isEmpty != false)
    }
    @Test fun renderTheSequentialShortcutOpening() {
        compose.mainClock.autoAdvance = false
        var focus by mutableIntStateOf(-1)
        var expanded by mutableStateOf(true)
        compose.setContent { Theme(dark = true, motion = true) {
            val choices by LocalAppSettings.current.micShortcuts.collectAsState()
            Box(Modifier.size(320.dp).background(MaterialTheme.colorScheme.background).testTag("arc-animation")) {
                Box(Modifier.align(Alignment.BottomEnd).padding(32.dp)) {
                    Box {
                        com.anisync.android.presentation.home.ShortcutMenu(choices, focus, expanded = expanded, motion = true, onPick = {})
                        com.anisync.android.presentation.home.FloatingMicButton(false, {}, Modifier.align(Alignment.BottomEnd), menuActive = expanded)
                    }
                }
            }
        } }
        repeat(66) { frame ->
            if (frame == 28) compose.runOnUiThread { focus = 1 }
            if (frame == 45) compose.runOnUiThread { focus = -1 }
            if (frame == 51) compose.runOnUiThread { expanded = false }
            compose.mainClock.advanceTimeBy(40)
            capture("mic-opening-%02d".format(frame), compose.onNodeWithTag("arc-animation"))
        }
    }
    @Test fun multipleEntriesSaveTogetherAndTheNextEntryKeepsItsList() {
        val store = app.iris.local.LocalStore(context)
        val name = "Reisetest"
        try {
            compose.setContent { Theme { LocalLibraryScreen(EntryKind.LIST_ITEM, {}) } }
            compose.onNodeWithTag("library-add").performClick()
            compose.onNodeWithTag("entry-list-name").performTextClearance()
            compose.onNodeWithTag("entry-list-name").performTextInput(name)
            compose.onNodeWithTag("entry-title").performTextInput("Wasser\nBrot")
            compose.onNodeWithTag("entry-save").performClick()
            compose.waitUntil(5000) { store.all(EntryKind.LIST_ITEM).count { it.collection.equals(name, true) } == 2 }
            compose.onNodeWithTag("library-add").performClick()
            compose.onNodeWithTag("entry-list-name").assertTextContains(name, substring = true, ignoreCase = true)
        } finally { store.all(EntryKind.LIST_ITEM).filter { it.collection.equals(name, true) }.forEach { store.delete(it.id) } }
    }
    @Test fun cloudSelectsTheOriginalCandidateWithoutAHintHeading() {
        var picked: Clarifier.Offer? = null
        compose.setContent { Theme { Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            ClarifyCloud(offers(), false, { picked = it }, {}, Modifier.align(Alignment.BottomStart))
        } } }
        compose.onNodeWithTag("clarify-alarm_set").performClick()
        compose.runOnIdle { assertEquals("alarm_set", picked?.label); assertEquals("stelle einen wackwb", picked?.text) }
        compose.onNodeWithText("Meintest du").assertDoesNotExist()
        compose.onNodeWithText("Nicht verstanden").assertDoesNotExist()
    }
    @Test fun swipingDownDismissesTheWholeGroup() {
        var dismissed = false
        compose.setContent { Theme { ClarifyCloud(offers(), false, {}, { dismissed = true }) } }
        compose.onNodeWithTag("clarification-cloud").performTouchInput { swipe(center, center + Offset(0f, 180f), 500) }
        compose.runOnIdle { assertTrue(dismissed) }
    }
    @Test fun cloudRendersAboveTheComposerInLightTheme() {
        compose.setContent { CloudPreview(false) }; capture("cloud-light")
    }
    @Test fun cloudRendersAboveTheComposerInDarkTheme() {
        compose.setContent { CloudPreview(true) }; capture("cloud-dark")
    }
    @Composable private fun CloudPreview(dark: Boolean) {
        Theme(dark) { Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            Column(Modifier.align(Alignment.BottomStart).padding(bottom = 24.dp)) {
                ClarifyCloud(offers(), false, {}, {})
                Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FloatingComposer("stelle einen wackwb", {}, {}, com.anisync.android.data.NavBarStyle.FLOATING, 28f, Modifier.weight(1f))
                    FilledTonalIconButton(onClick = {}, modifier = Modifier.size(56.dp)) { Icon(Icons.Outlined.GraphicEq, null) }
                }
            }
        } }
    }
    @Test fun theOuterContourActuallyMovesWhenMotionIsEnabled() {
        compose.mainClock.autoAdvance = false
        compose.setContent { Theme { Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            ClarifyCloud(offers(), true, {}, {}, Modifier.align(Alignment.BottomStart))
        } } }
        compose.mainClock.advanceTimeBy(500)
        val first = compose.onNodeWithTag("clarification-cloud").captureToImage().asAndroidBitmap()
        compose.mainClock.advanceTimeBy(2100)
        val later = compose.onNodeWithTag("clarification-cloud").captureToImage().asAndroidBitmap()
        assertFalse("The animated outline must invalidate drawing between frames", first.sameAs(later))
    }
    @Test fun theTwoLibrariesEachExposeOnlyTheirOwnTwoTabs() {
        var kind by mutableStateOf(EntryKind.REMINDER)
        compose.setContent { Theme { key(kind) { LocalLibraryScreen(kind, {}) } } }
        compose.onNodeWithTag("library-tab-REMINDER").assertExists()
        compose.onNodeWithTag("library-tab-TIMER").assertExists()
        compose.onNodeWithTag("library-tab-NOTE").assertDoesNotExist()
        compose.runOnIdle { kind = EntryKind.NOTE }
        compose.onNodeWithTag("library-tab-NOTE").performClick().performClick()
        compose.waitForIdle()
        compose.onNodeWithText(context.getString(R.string.local_empty_notes)).assertExists()
        compose.onNodeWithTag("library-tab-LIST_ITEM").assertExists()
        compose.onNodeWithTag("library-tab-TIMER").assertDoesNotExist()
    }
    @Test fun longOptionsCanUseTheFullWidthWithLargeText() {
        compose.setContent { Theme {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.6f)) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    ClarifyCloud(listOf(Clarifier.Offer("Nächste Unterrichtsstunde und ihren Raum anzeigen", "school_next_lesson", "stunde")), false, {}, {}, Modifier.align(Alignment.BottomStart))
                }
            }
        } }
        compose.onNodeWithTag("clarify-school_next_lesson").assertWidthIsAtLeast(350.dp)
        compose.onNodeWithText("Nächste Unterrichtsstunde und ihren Raum anzeigen").assertIsDisplayed()
        capture("cloud-large-text")
    }
    @Test fun theSpeechSettingPersistsAndUpdatesItsSharedFlow() {
        val settings = AppSettings(context)
        compose.setContent { CompositionLocalProvider(LocalAppSettings provides settings) { MaterialTheme {
            com.anisync.android.presentation.settings.speech.SpeechRecognitionScreen({}, {}, {})
        } } }
        compose.onNodeWithText(context.getString(R.string.clarify_settings_title)).performScrollTo().performClick()
        compose.runOnIdle {
            assertFalse(settings.clarificationClouds.value)
            assertFalse(AppSettings(context).clarificationClouds.value)
        }
    }

    @Test fun shortcutTargetsComeToRestOnceTheyHaveArrived() {
        compose.mainClock.autoAdvance = false
        compose.setContent { Theme(motion = true) {
            com.anisync.android.presentation.home.ShortcutMenu(com.anisync.android.presentation.home.MicShortcut.entries.take(4), -1, expanded = true, motion = true, onPick = {})
        } }
        compose.mainClock.advanceTimeBy(1600)
        val first = compose.onNodeWithTag("shortcut-target-1").fetchSemanticsNode().boundsInRoot
        compose.mainClock.advanceTimeBy(800)
        assertEquals("An arrived target must hold still so it can be aimed at", first, compose.onNodeWithTag("shortcut-target-1").fetchSemanticsNode().boundsInRoot)
    }
    @Test fun focusedShortcutGrowsWhileOtherTargetsShrinkWithoutColliding() {
        var focus by mutableIntStateOf(-1)
        compose.setContent { Theme {
            val choices by LocalAppSettings.current.micShortcuts.collectAsState()
            Box(Modifier.background(MaterialTheme.colorScheme.background).padding(16.dp).testTag("arc-preview")) {
                com.anisync.android.presentation.home.ShortcutMenu(choices, focus, expanded = true, motion = false, onPick = {})
                com.anisync.android.presentation.home.FloatingMicButton(false, {}, Modifier.align(Alignment.BottomEnd))
            }
        } }
        val before = compose.onNodeWithTag("shortcut-target-1").fetchSemanticsNode().boundsInRoot
        compose.runOnIdle { focus = 1 }
        val nodes = (0..3).map { compose.onNodeWithTag("shortcut-target-$it").fetchSemanticsNode().boundsInRoot }
        assertTrue(nodes[1].width > before.width)
        assertTrue(nodes[0].width < before.width)
        // The grown target (1.3 x 56 dp) and a stepped-back neighbour (0.82 x 56 dp) must not touch; the bounds of the turned
        // target are wider than its shape, so the shapes' own sizes are compared.
        val density = context.resources.displayMetrics.density
        nodes.forEachIndexed { i, a -> nodes.drop(i + 1).forEach { b -> assertTrue("Visible shortcut shapes must stay separate", (a.center - b.center).getDistance() >= 60f * density) } }
        capture("mic-shortcuts-focus", compose.onNodeWithTag("arc-preview"))
    }
    @Test fun allFourDragDirectionsSelectOnReleaseAndDraggingAwayCancels() {
        val picked = mutableListOf<com.anisync.android.presentation.home.MicShortcut>()
        var starts = 0
        compose.setContent { Theme { Box(Modifier.fillMaxSize()) {
            com.anisync.android.presentation.home.ShortcutMic(false, { starts++ }, { picked += it }, modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp))
        } } }
        val mic = compose.onNodeWithContentDescription(context.getString(R.string.home_mic))
        listOf(Offset(-228f, 12f), Offset(-196f, -108f), Offset(-108f, -196f), Offset(12f, -228f)).forEach { destination ->
            mic.performTouchInput { down(center); advanceEventTime(800); moveBy(destination) }
            compose.runOnIdle { assertEquals(0, starts) }
            mic.performTouchInput { up() }
            compose.waitForIdle()
        }
        assertEquals(listOf(com.anisync.android.presentation.home.MicShortcut.TIMER, com.anisync.android.presentation.home.MicShortcut.REMINDER,
            com.anisync.android.presentation.home.MicShortcut.LIST, com.anisync.android.presentation.home.MicShortcut.NOTE), picked)
        mic.performTouchInput { down(center); advanceEventTime(800); moveBy(Offset(-500f, -500f)); up() }
        compose.runOnIdle { assertEquals(4, picked.size); assertEquals(0, starts) }
    }
    @Test fun durationChangesRequireAnExplicitStart() {
        var minutes: Int? = null
        compose.setContent { Theme { Box(Modifier.fillMaxWidth().padding(20.dp)) {
            com.anisync.android.presentation.home.TimerLaunchPad { minutes = it }
        } } }
        compose.onNodeWithTag("timer-duration-slider").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) { it(5f) }
        compose.runOnIdle { assertNull(minutes) }
        compose.onNodeWithTag("timer-quick-start").performClick()
        compose.runOnIdle { assertEquals(30, minutes) }
    }
    @Config(qualifiers = "de-rDE-w320dp-h740dp-xhdpi")
    @Test fun narrowGermanLibrariesWithLargeTextKeepSingleLineTabsAndReachableEditorActions() {
        var kind by mutableStateOf(EntryKind.REMINDER)
        compose.setContent { Theme {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.6f)) {
                key(kind) { LocalLibraryScreen(kind, {}) }
            }
        } }
        listOf(EntryKind.REMINDER, EntryKind.TIMER, EntryKind.LIST_ITEM, EntryKind.NOTE).forEach { target ->
            compose.runOnIdle { kind = target }
            val tabs = if (target == EntryKind.REMINDER || target == EntryKind.TIMER) listOf(EntryKind.REMINDER, EntryKind.TIMER) else listOf(EntryKind.LIST_ITEM, EntryKind.NOTE)
            tabs.forEach { tab ->
                val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
                compose.onNodeWithTag("library-tab-${tab.name}").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult) { it(layouts) }
                assertEquals(1, layouts.single().lineCount)
                assertFalse("Tab label must fit: ${tab.name}", layouts.single().hasVisualOverflow)
            }
            val notice = compose.onAllNodesWithText(context.getString(R.string.library_notifications))
            if (notice.fetchSemanticsNodes().isNotEmpty()) {
                val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
                notice[0].performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult) { it(layouts) }
                assertFalse("Notification action must fit in large German text", layouts.single().hasVisualOverflow)
            }
            capture("narrow-large-${target.name.lowercase()}", compose.onNodeWithTag("library-window"))
            compose.onNodeWithTag("library-add").performClick()
            val save = compose.onNodeWithTag("entry-save")
            val cancel = compose.onNodeWithContentDescription(context.getString(R.string.local_back))
            save.assertIsDisplayed(); cancel.assertIsDisplayed()
            capture("narrow-editor-${target.name.lowercase()}", compose.onNodeWithTag("library-window"))
            assertFalse(save.fetchSemanticsNode().boundsInRoot.overlaps(cancel.fetchSemanticsNode().boundsInRoot))
            if (target != EntryKind.TIMER) {
                save.performClick()
                compose.onNodeWithText(context.getString(R.string.local_required)).assertIsDisplayed()
            }
            cancel.performClick()
        }
    }
    @Config(qualifiers = "en-rUS-w360dp-h800dp-xhdpi")
    @Test fun englishLargeTextKeepsTimerControlsSeparate() {
        compose.setContent { Theme {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.5f)) {
                LocalLibraryScreen(EntryKind.TIMER, {})
            }
        } }
        capture("english-large-timers", compose.onNodeWithTag("library-window"))
        compose.onNodeWithTag("library-add").performClick()
        capture("english-large-editor-timer", compose.onNodeWithTag("library-window"))
        val fields = listOf("duration-hours", "duration-minutes", "duration-seconds").map { compose.onNodeWithTag(it).fetchSemanticsNode().boundsInRoot }
        assertTrue(fields[0].right <= fields[1].left && fields[1].right <= fields[2].left)
    }
    @Test fun filledLibrariesRenderLongContentWithoutOverlappingActions() {
        val store = app.iris.local.LocalStore(context)
        val entries = listOf(
            app.iris.local.LocalEntry(kind = EntryKind.REMINDER, title = "Unterlagen für das Gespräch mit der Schule zusammenstellen", dueAt = System.currentTimeMillis() + 86400000, repeat = "days:1,3,5"),
            app.iris.local.LocalEntry(kind = EntryKind.LIST_ITEM, title = "Hafermilch und Vollkornbrot vom Wochenmarkt", collection = "Einkauf für das Wochenende"),
            app.iris.local.LocalEntry(kind = EntryKind.NOTE, title = "Ideen für den nächsten Ausflug\nAm See entlang, danach gemeinsam essen. Tickets rechtzeitig buchen und die Wettervorhersage prüfen."),
            app.iris.local.LocalEntry(kind = EntryKind.TIMER, title = "Pause zwischen zwei Unterrichtsstunden", dueAt = System.currentTimeMillis() + 345000, durationMs = 600000),
        )
        var kind by mutableStateOf(EntryKind.REMINDER)
        var dark by mutableStateOf(false)
        try {
            store.putAll(entries)
            compose.setContent { Theme(dark = dark) { key(kind) { LocalLibraryScreen(kind, {}) } } }
            entries.forEach { entry ->
                compose.runOnIdle { kind = entry.kind }
                compose.waitForIdle()
                capture("filled-${entry.kind.name.lowercase()}", compose.onNodeWithTag("library-window"))
                compose.runOnIdle { dark = true }
                capture("dark-${entry.kind.name.lowercase()}", compose.onNodeWithTag("library-window"))
                compose.runOnIdle { dark = false }
            }
        } finally { entries.forEach { store.delete(it.id) } }
    }

    @Test fun welcomeRecognizerChoicesPersistAndModelAndTestActionsStayExplicit() {
        val choice = app.iris.voice.SpeechChoice
        val service = app.iris.voice.SpeechService("example.recognizer/.Service", "Externer Sprachdienst", "example.recognizer")
        val descriptor = app.marmalade.stt.install.SttEngineCatalog.default
        var state by mutableStateOf(com.anisync.android.presentation.onboarding.OnboardingUiState(recognizers = listOf(service)))
        var models by mutableStateOf(com.anisync.android.presentation.settings.speech.SpeechRecognitionUiState(languageChoices = listOf("de", "en"), engines = listOf(
            com.anisync.android.presentation.settings.speech.SttEngineRow(descriptor, app.marmalade.stt.install.InstallState.NotInstalled, false, true, true, null, null))))
        var download: String? = null
        var permissionCalls = 0
        var tests = 0
        compose.setContent { Theme {
            com.anisync.android.presentation.onboarding.StepScaffold(1, context.getString(R.string.onb_listen_title), context.getString(R.string.onb_listen_body), {}, {}, context.getString(R.string.onboarding_continue), {}) {
                com.anisync.android.presentation.onboarding.RecognizerSetup(state, models,
                    { id -> choice.setRecognizer(context, id); state = state.copy(builtIn = choice.useInternal(context), recognizerId = choice.recognizer(context)) },
                    { models = models.copy(language = it) }, { download = it }, {}, {}, { tests++ }, { permissionCalls++ })
            }
        } }
        compose.onNodeWithText(service.label).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(service.id, choice.recognizer(context)); assertFalse(choice.useInternal(context)) }
        compose.onNodeWithText(context.getString(R.string.speech_builtin)).performScrollTo().performClick()
        compose.runOnIdle { assertTrue(choice.useInternal(context)) }
        compose.onNodeWithText(context.getString(R.string.setup_model_needed)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.speech_download)).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(descriptor.id, download); assertEquals(0, tests) }
        compose.onNodeWithText(context.getString(R.string.setup_test)).performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText(context.getString(R.string.onb_perm_mic)).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, permissionCalls); state = state.copy(micGranted = true, listenAvailable = true) }
        compose.onNodeWithText(context.getString(R.string.setup_test)).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, tests) }
        compose.onNodeWithText(context.getString(R.string.speech_language)).performScrollTo().performClick()
        compose.onNodeWithText(java.util.Locale.forLanguageTag("de").getDisplayName(java.util.Locale.getDefault())).performClick()
        compose.runOnIdle { assertEquals("de", models.language) }
        compose.onNodeWithText(context.getString(R.string.speech_services_default)).performScrollTo().performClick()
        compose.runOnIdle { assertFalse(choice.useInternal(context)); assertNull(choice.recognizer(context)) }
    }
    @Test fun welcomeSpeakerUsesTheChosenEngineAndDoesNotTestUntilTapped() {
        val choice = app.iris.voice.SpeechChoice
        val service = app.iris.voice.SpeechService("example.tts", "Beispielstimme", "example.tts")
        var state by mutableStateOf(com.anisync.android.presentation.onboarding.OnboardingUiState(engines = listOf(service), speakAvailable = true))
        var tests = 0
        var settings = 0
        compose.setContent { Theme {
            com.anisync.android.presentation.onboarding.StepScaffold(2, context.getString(R.string.onb_speak_title), context.getString(R.string.onb_speak_body), {}, {}, context.getString(R.string.onboarding_continue), {}) {
                com.anisync.android.presentation.onboarding.SpeakerSetup(state, { id -> choice.setEngine(context, id); state = state.copy(engineId = choice.engine(context)) }, { settings++ }, { tests++ })
            }
        } }
        compose.onNodeWithText(service.label).performClick()
        compose.runOnIdle { assertEquals(service.id, choice.engine(context)); assertEquals(0, tests) }
        compose.onNodeWithText(context.getString(R.string.setup_test)).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, tests) }
        compose.onNodeWithText(context.getString(R.string.voice_open_system)).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, settings) }
        compose.onNodeWithText(context.getString(R.string.speech_services_default)).performScrollTo().performClick()
        compose.runOnIdle { assertNull(choice.engine(context)); state = state.copy(speakCheck = com.anisync.android.presentation.onboarding.SetupCheck.RUNNING) }
        compose.onNodeWithText(context.getString(R.string.setup_test)).performScrollTo().assertIsNotEnabled()
        capture("orion-setup-speaker")
        compose.runOnIdle { state = state.copy(engines = emptyList(), speakAvailable = false, speakCheck = com.anisync.android.presentation.onboarding.SetupCheck.IDLE) }
        compose.onNodeWithText(context.getString(R.string.speech_services_none)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.setup_test)).performScrollTo().assertIsNotEnabled()
    }
    @Config(qualifiers = "de-rDE-w320dp-h740dp-xhdpi")
    @Test fun setupPermissionRowsKeepTheActionSeparateWithLongGermanText() {
        var calls = 0
        var granted by mutableStateOf(false)
        compose.setContent { Theme {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.6f)) {
                Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(16.dp).testTag("permission-preview")) {
                    com.anisync.android.presentation.onboarding.PermissionCard(Icons.Outlined.Mic,
                        context.getString(R.string.onb_perm_mic), context.getString(R.string.onb_perm_mic_desc), granted) { calls++; granted = true }
                }
            }
        } }
        capture("orion-permission-large", compose.onNodeWithTag("permission-preview"))
        compose.onNodeWithText(context.getString(R.string.onb_perm_mic)).performClick()
        compose.runOnIdle { assertEquals(1, calls) }
        compose.onNodeWithContentDescription(context.getString(R.string.onb_perm_granted)).assertExists()
    }
    @Test fun librarySwipeDeletesPersistedDataAndExposesAnAccessibleAction() {
        val store = app.iris.local.LocalStore(context)
        val entry = app.iris.local.LocalEntry(kind = EntryKind.NOTE, title = "Wischtest\nEine Notiz zum Entfernen.")
        try {
            store.put(entry)
            compose.setContent { Theme { LocalLibraryScreen(EntryKind.NOTE, {}) } }
            compose.waitUntil(5000) { compose.onAllNodesWithText("Wischtest").fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(androidx.compose.ui.test.SemanticsMatcher("Delete accessibility action") { node ->
                node.config.getOrElse(androidx.compose.ui.semantics.SemanticsActions.CustomActions) { emptyList() }.any { it.label == context.getString(R.string.local_delete) }
            }).assertExists()
            val row = compose.onNodeWithText("Wischtest")
            row.performTouchInput { down(center); moveBy(Offset(-220f, 0f), 300) }
            capture("orion-swipe-active", compose.onNodeWithTag("library-window"))
            row.performTouchInput { up() }
            compose.waitUntil(5000) { store.get(entry.id) == null }
            compose.onNodeWithText(context.getString(R.string.local_undo)).assertExists()
        } finally { store.delete(entry.id) }
    }
    @Test fun renderOrionSetupAndCompactChatCards() {
        var page by mutableIntStateOf(0)
        val descriptor = app.marmalade.stt.install.SttEngineCatalog.default
        compose.setContent { Theme {
            when (page) {
                0 -> com.anisync.android.presentation.onboarding.StepScaffold(1, context.getString(R.string.onb_listen_title), context.getString(R.string.onb_listen_body), {}, {}, context.getString(R.string.onboarding_continue), {}) {
                    com.anisync.android.presentation.onboarding.RecognizerSetup(
                        com.anisync.android.presentation.onboarding.OnboardingUiState(builtIn = true),
                        com.anisync.android.presentation.settings.speech.SpeechRecognitionUiState(language = "de", languageChoices = listOf("de", "en"), engines = listOf(com.anisync.android.presentation.settings.speech.SttEngineRow(descriptor, app.marmalade.stt.install.InstallState.NotInstalled, false, true, true, null, null))),
                        {}, {}, {}, {}, {}, {}, {})
                }
                else -> Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    com.anisync.android.presentation.home.ChatBubble(com.anisync.android.presentation.home.Speaker.USER, "Was steht heute an?")
                    com.anisync.android.presentation.home.ChatBubble(com.anisync.android.presentation.home.Speaker.IRIS, "Hier sind deine Termine und die nächsten Unterrichtsstunden.")
                    com.anisync.android.presentation.home.cards.AgendaCard(app.iris.assistant.ChatCard.Agenda("Heute", listOf(
                        app.iris.assistant.ChatCard.Agenda.Entry("Besprechung mit dem Projektteam", "09:00–09:30", false),
                        app.iris.assistant.ChatCard.Agenda.Entry("Unterlagen für den Elternabend abholen", "16:00", false))))
                    com.anisync.android.presentation.home.cards.TimetableCard(app.iris.assistant.ChatCard.Timetable(listOf(app.iris.assistant.ChatCard.Timetable.Day("Nächste Stunden", listOf(
                        app.iris.assistant.ChatCard.Timetable.Row.Lesson("10:00", "10:45", "Naturwissenschaftlicher Unterricht", "B.203", app.iris.assistant.LessonMark.CHANGED, "Vertretung", durationMinutes = 45),
                        app.iris.assistant.ChatCard.Timetable.Row.Lesson("10:50", "11:35", "Mathematik", "A.102", app.iris.assistant.LessonMark.REGULAR, null, durationMinutes = 45))))))
                }
            }
        } }
        capture("orion-setup-recognizer")
        compose.runOnIdle { page = 1 }
        capture("orion-chat-school")
    }
    @Config(qualifiers = "de-rDE-w320dp-h740dp-xhdpi")
    @Test fun setupHeaderDoesNotWrapOrCollideAtLargeGermanFontScale() {
        compose.setContent { Theme {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.6f)) {
                com.anisync.android.presentation.onboarding.StepScaffold(1, context.getString(R.string.onb_listen_title), context.getString(R.string.onb_listen_body), {}, {}, context.getString(R.string.onboarding_continue), {}) { Text("Marmalade STT") }
            }
        } }
        capture("orion-setup-header-large")
        val count = compose.onNodeWithTag("onboarding-step-count")
        val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        count.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertEquals(1, layouts.single().lineCount)
        assertFalse("Counter bounds=${layouts.single().size}, paragraph=${layouts.single().multiParagraph.width}x${layouts.single().multiParagraph.height}", layouts.single().hasVisualOverflow)
        val skip = compose.onNodeWithContentDescription(context.getString(R.string.onboarding_skip))
        assertFalse(count.fetchSemanticsNode().boundsInRoot.overlaps(skip.fetchSemanticsNode().boundsInRoot))
        capture("orion-setup-header-large")
    }
    @Test fun setupSummaryDoesNotMarkAnUntestedProviderAsTested() {
        compose.setContent { Theme {
            com.anisync.android.presentation.onboarding.DoneStep(true, true, true, onFinish = {})
        } }
        compose.onAllNodesWithText(context.getString(R.string.setup_selected_unchecked)).assertCountEquals(2)
        compose.onNodeWithText(context.getString(R.string.setup_test_ok)).assertDoesNotExist()
        capture("orion-setup-summary")
    }

    @Test fun recordOrionMorphAndMessageEntrance() {
        var selected by mutableIntStateOf(0)
        compose.mainClock.autoAdvance = false
        compose.setContent { Theme(motion = true) {
            Column(Modifier.size(360.dp, 220.dp).background(MaterialTheme.colorScheme.background).padding(16.dp).testTag("orion-motion"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                com.anisync.android.presentation.components.orion.OrionMorphBlob(listOf(MaterialShapes.Circle, MaterialShapes.Cookie9Sided), selected, 48.dp, MaterialTheme.colorScheme.primaryContainer) {
                    Icon(Icons.Outlined.Mic, null)
                }
                com.anisync.android.presentation.components.orion.OrionMessageEntrance(false, true) {
                    com.anisync.android.presentation.home.ChatBubble(com.anisync.android.presentation.home.Speaker.IRIS, "Erinnerung gespeichert.")
                }
            }
        } }
        repeat(32) { frame ->
            if (frame == 6) compose.runOnUiThread { selected = 1 }
            compose.mainClock.advanceTimeBy(40)
            capture("orion-motion-%02d".format(frame), compose.onNodeWithTag("orion-motion"))
        }
    }

    @Test fun aboutShowsTheActualOrionAttributionAndLicense() {
        compose.setContent { Theme {
            com.anisync.android.presentation.settings.AboutScreen({}, {}, {}, {})
        } }
        compose.onNodeWithText(context.getString(R.string.orion_credit)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.orion_credit_detail)).assertIsDisplayed()
        capture("orion-about-attribution")
    }

    @Test fun settingsKeepMaterialBlocks() {
        compose.setContent { Theme { Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(16.dp)) {
            SettingsGroup {
                ExpressiveCategoryItem("Spracherkennung", "Stimme, Sprache und schwebende Auswahl", Icons.Outlined.Mic,
                    MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer, {}, MaterialTheme.shapes.extraLarge)
            }
        } } }
        compose.onNodeWithText("Spracherkennung").assertExists()
        capture("settings-material")
    }
}
