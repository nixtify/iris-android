package app.iris.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.iris.agent.AgentResult
import app.iris.agent.AgentResult.DraftRef
import app.iris.draft.ChangeKind
import app.iris.draft.DraftConflicts
import app.iris.draft.DraftCounts
import app.iris.draft.DraftDiff
import app.iris.draft.DraftRow
import app.iris.draft.DraftSource
import app.iris.draft.DraftText
import app.iris.draft.TextLine
import app.iris.draft.TextPiece
import app.iris.draft.TextSide
import app.iris.ui.motion.LocalMotionLevel
import app.iris.ui.motion.MotionLevel
import app.iris.ui.preview.DiffLook
import app.iris.ui.preview.DiffMoves
import app.iris.ui.preview.DraftContent
import app.iris.ui.preview.DraftSummary
import app.iris.ui.preview.LocalDraftSource
import app.iris.ui.preview.ROW_GROUND
import com.anisync.android.ui.theme.AppTheme
import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The rows of a rebuild, drawn with a source that the test fills: every kind, 1 and 200 changes, a small screen with large type. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w393dp-h780dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DraftRenderTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private var dark by mutableStateOf(false)
    private var amoled by mutableStateOf(false)
    private var level by mutableStateOf(MotionLevel.FULL)
    /** What the kinds look like in the theme drawn last: ground of the whole row, sign's ground and its text. */
    private val looks = mutableMapOf<String, Color>()

    private class Fake(private val diff: DraftDiff, private val text: DraftText? = null) : DraftSource {
        override suspend fun diff(draft: String) = diff
        override suspend fun text(draft: String, obj: String, id: String) = text
    }

    private fun show(diff: DraftDiff, text: DraftText? = null, done: List<String> = emptyList(), conflicts: DraftConflicts? = null, compact: Boolean = false, fontScale: Float = 1f) {
        val counts = JSONObject(diff.counts.mapValues { (_, c) ->
            JSONObject().put("added", c.added).put("removed", c.removed).put("merged", c.merged).put("changed", c.changed).put("moved", c.moved).put("unchanged", c.unchanged)
        })
        val question = AgentResult.Question("q1", "entry.draft", JSONObject().put("counts", counts), draft = DraftRef("d1", 1, "s1"))
        val summary = DraftSummary.of(compose.activity, question, conflicts)!!.copy(done = done)
        compose.setContent {
            CompositionLocalProvider(LocalMotionLevel provides level, LocalDraftSource provides Fake(diff, text), LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                AppTheme(darkTheme = dark, amoled = amoled, dynamicColor = false) {
                    val scheme = MaterialTheme.colorScheme
                    val behind = scheme.surfaceContainerHigh
                    looks["on"] = scheme.onSurface
                    looks["quiet"] = scheme.onSurfaceVariant
                    DiffLook.entries.forEach { look ->
                        val (ground, content) = look.colors()
                        looks["row ${look.name}"] = ground.copy(alpha = ROW_GROUND).compositeOver(behind)
                        looks["sign ${look.name}"] = ground
                        looks["on sign ${look.name}"] = content
                    }
                    Surface { Box(Modifier.fillMaxSize()) { DraftContent(summary, compact) } }
                }
            }
        }
        if (compose.mainClock.autoAdvance) settle()
    }

    private fun settle() { compose.waitForIdle(); compose.mainClock.advanceTimeBy(1_000); compose.waitForIdle() }

    private fun capture(name: String) {
        val file = File(System.getProperty("iris.screenshotDir")!!, "draft-$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun contrast(a: Color, b: Color): Float {
        val (high, low) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (high + 0.05f) / (low + 0.05f)
    }

    private fun top(title: String) = compose.onNode(hasContentDescription(": $title", substring = true)).fetchSemanticsNode().boundsInRoot.top

    @Test fun theOrderTheRowsStartIn() {
        val rows = mixed.rows
        val start = DiffMoves.arrange(rows, DiffMoves.movers(rows))
        assertEquals(listOf("Apfelkuchen", "Brotteig"), DiffMoves.movers(rows).map { it.title })
        // from the top level: above everything; from a folder that has no row here: there too
        assertEquals(listOf("Apfelkuchen", "Brotteig"), start.take(2).map { it.title })
        assertEquals(rows.map { it.id }.toSet(), start.map { it.id }.toSet())
        assertEquals(rows, DiffMoves.arrange(rows, emptyList()))
    }

    /** Notes that all go into one folder below them would else run through each other. */
    @Test fun noRowHasToPassAnother() {
        val down = listOf("A", "B", "C").map { mixed.rows[2].copy(id = it, title = it) }
        assertEquals(listOf("C", "B", "A"), DiffMoves.departures(down, down).map { it.title })
        val up = down.map { it.copy(path = emptyList(), from = listOf("Alt")) } + mixed.rows[0].copy(id = "alt", title = "Alt")
        assertEquals(listOf("Alt", "A", "B", "C"), DiffMoves.arrange(up, up.take(3)).map { it.title })
        assertEquals(listOf("A", "B", "C"), DiffMoves.departures(up, up.take(3)).map { it.title })
    }

    @Test fun aFolderThatDidNotChangeIsNamed() {
        val row = mixed.rows[2].copy(path = listOf("Küche", "Backen"))
        show(DraftDiff(1, mapOf("note" to DraftCounts(moved = 2)), listOf(row, row.copy(id = "n9", title = "Hefezopf")), emptyList()))
        compose.onAllNodesWithText("Küche / Backen").assertCountEquals(1)
        capture("path")
    }

    @Test fun whatMovesGlidesToItsNewPlace() {
        compose.mainClock.autoAdvance = false
        show(mixed)
        compose.mainClock.advanceTimeBy(100); compose.waitForIdle()
        assertTrue("where it came from", top("Apfelkuchen") < top("Rezepte"))
        capture("move-start")
        compose.mainClock.advanceTimeBy(3_000); compose.waitForIdle()
        assertTrue("where it goes", top("Apfelkuchen") > top("Rezepte"))
        capture("move-end")
    }

    @Test fun withAnimationsRemovedItStandsThereAtOnce() {
        level = MotionLevel.REDUCED
        compose.mainClock.autoAdvance = false
        show(mixed)
        compose.mainClock.advanceTimeBy(100); compose.waitForIdle()
        assertTrue(top("Apfelkuchen") > top("Rezepte"))
        capture("move-reduced")
    }

    /** The move frame by frame, for a film of it: iris.only=film writes the frames. */
    @Test fun theMoveAsAFilm() {
        if (System.getProperty("iris.only") != "film") return
        compose.mainClock.autoAdvance = false
        level = MotionLevel.FULL
        show(mixed)
        repeat(24) { compose.mainClock.advanceTimeBy(50); compose.waitForIdle(); capture("film/move-%04d".format(it)) }
    }

    private val mixed = DraftDiff(
        1, mapOf("note" to DraftCounts(added = 1, removed = 1, merged = 1, changed = 2, moved = 2, unchanged = 12), "folder" to DraftCounts(added = 1)),
        listOf(
            DraftRow(listOf(ChangeKind.ADDED), "folder", "f1", "Rezepte"),
            DraftRow(listOf(ChangeKind.ADDED), "note", "n1", "Einkaufen für Sonntag", listOf("Rezepte")),
            DraftRow(listOf(ChangeKind.MOVED), "note", "n2", "Apfelkuchen", listOf("Rezepte"), from = emptyList()),
            DraftRow(listOf(ChangeKind.MOVED, ChangeKind.CHANGED), "note", "n3", "Brotteig", listOf("Rezepte"), from = listOf("Alt"), wasTitle = "Teig", textLines = 2, tagsGiven = listOf("backen")),
            DraftRow(listOf(ChangeKind.CHANGED), "note", "n4", "Packliste", textLines = 1, loses = true),
            DraftRow(listOf(ChangeKind.MERGED), "note", "n5", "Milch besorgen", into = "Einkaufen für Sonntag"),
            DraftRow(listOf(ChangeKind.REMOVED), "note", "n6", "Leere Notiz"),
        ),
        emptyList(),
    )

    private val compare = DraftText.Places(listOf(listOf(
        TextLine(TextSide.BOTH, listOf(TextPiece("Mehl, Wasser, Salz", false))),
        TextLine(TextSide.OLD, listOf(TextPiece("Ruhen lassen: ", false), TextPiece("1 Stunde", true))),
        TextLine(TextSide.NEW, listOf(TextPiece("Ruhen lassen: ", false), TextPiece("über Nacht", true))),
    )))

    @Test fun everyKindTogether() {
        show(mixed, compare, done = listOf("Timer gestellt"))
        compose.onNodeWithContentDescription("Verschoben: Apfelkuchen, aus „Oberste Ebene“").assertIsDisplayed()
        compose.onNodeWithContentDescription("Entfernt: Leere Notiz").assertExists()
        compose.onNodeWithContentDescription("Zusammengeführt: Milch besorgen, in „Einkaufen für Sonntag“").assertExists()
        compose.onNodeWithContentDescription("Neu: Rezepte").assertExists()
        compose.onNodeWithContentDescription("Geändert: Packliste, 1 Zeile anders · verliert Wörter").assertExists()
        compose.onNodeWithContentDescription("Verschoben, Geändert: Brotteig, aus „Alt“ · vorher „Teig“ · 2 Zeilen anders · neu getaggt: backen").assertExists()
        compose.onNodeWithContentDescription("Schon erledigt: Timer gestellt").assertExists()
        compose.onNodeWithText("12 unverändert").assertExists()
        // "Rezepte" is new and has its own row; a folder that did not change is named above what is in it
        compose.onAllNodesWithText("Rezepte").assertCountEquals(0)
        capture("mixed-light")
        compose.runOnUiThread { dark = true }; settle(); capture("mixed-dark")
        compose.runOnUiThread { amoled = true }; settle(); capture("mixed-amoled")
    }

    /** Text on its row and the sign on its circle read in every theme (docs/DESIGN.md, section 7). */
    @Test fun itReadsInEveryTheme() {
        show(mixed)
        for ((isDark, isAmoled) in listOf(false to false, true to false, true to true)) {
            compose.runOnUiThread { dark = isDark; amoled = isAmoled }; settle()
            for (look in DiffLook.entries) {
                val name = "${look.name} dark=$isDark amoled=$isAmoled"
                val row = looks.getValue("row ${look.name}")
                assertTrue("$name title ${contrast(looks.getValue("on"), row)}", contrast(looks.getValue("on"), row) >= 4.5f)
                assertTrue("$name subtitle ${contrast(looks.getValue("quiet"), row)}", contrast(looks.getValue("quiet"), row) >= 4.5f)
                val sign = contrast(looks.getValue("on sign ${look.name}"), looks.getValue("sign ${look.name}"))
                assertTrue("$name sign $sign", sign >= 4.5f)
            }
        }
    }

    @Test fun aTapComparesTheText() {
        show(mixed, compare)
        compose.onNodeWithTag("draft-text").assertDoesNotExist()
        val row = hasContentDescription("Verschoben, Geändert: Brotteig", substring = true)
        compose.onNode(row).assertHeightIsAtLeast(48.dp).performClick(); settle()
        compose.onNodeWithTag("draft-text").performScrollTo().assertIsDisplayed()
        capture("text")
    }

    /** What a yes changes besides titles and texts can be read before it. */
    @Test fun whatElseDiffersIsSaid() {
        val item = DraftRow(listOf(ChangeKind.CHANGED), "list_item", "i1", "Vokabeln", listOf("Schule"), fields = mapOf("priority" to (1 to 3), "remark" to (null to "Seite 12")))
        show(DraftDiff(1, mapOf("list_item" to DraftCounts(changed = 1)), listOf(item), emptyList()))
        compose.onNodeWithContentDescription("Geändert: Vokabeln, Priorität: Hoch statt Niedrig · Hinweis: Seite 12").assertIsDisplayed()
        capture("fields")
    }

    @Test fun oneChange() {
        show(DraftDiff(1, mapOf("note" to DraftCounts(moved = 1)), listOf(mixed.rows[2]), emptyList()))
        compose.onNodeWithContentDescription("Verschoben: Apfelkuchen, aus „Oberste Ebene“").assertIsDisplayed()
        compose.onNodeWithText("↕ 1 verschoben").assertIsDisplayed()
        capture("one")
    }

    /** Many changes stand in one closed group for each folder. */
    @Test fun twoHundredChanges() {
        val rows = (1..200).map { DraftRow(listOf(ChangeKind.MOVED), "note", "n$it", "Notiz $it", listOf("Ordner ${it % 4 + 1}"), from = emptyList()) }
        show(DraftDiff(1, mapOf("note" to DraftCounts(moved = 200)), rows, emptyList()))
        compose.onAllNodesWithContentDescription("Verschoben: Notiz", substring = true).assertCountEquals(0)
        compose.onNodeWithText("Ordner 1: 50 Änderungen").assertIsDisplayed()
        capture("many-closed")
        compose.onNodeWithText("Ordner 2: 50 Änderungen").performClick(); settle()
        compose.onAllNodesWithContentDescription("Verschoben: Notiz", substring = true).assertCountEquals(50)
        capture("many-open")
    }

    @Config(qualifiers = "de-rDE-w320dp-h640dp-xhdpi")
    @Test fun onASmallScreenWithLargeType() {
        show(mixed, compare, compact = true, fontScale = 1.6f)
        compose.onNodeWithContentDescription("2 neu, 2 geändert, 2 verschoben, 1 zusammengeführt, löscht 1 Notiz").assertIsDisplayed()
        capture("small")
        compose.onNodeWithContentDescription("Entfernt: Leere Notiz").performScrollTo().assertIsDisplayed()
        capture("small-end")
    }

    @Test fun whatStoodInTheWayStandsOnTop() {
        show(mixed, conflicts = DraftConflicts(listOf(DraftConflicts.Row("note", "Apfelkuchen", "changed"), DraftConflicts.Row("folder", "Rezepte", "name_taken")), more = 3))
        compose.onNodeWithTag("draft-blocked").assertIsDisplayed()
        compose.onNodeWithText("„Apfelkuchen“ hast du seitdem geändert").assertIsDisplayed()
        compose.onNodeWithText("und 3 weitere").assertIsDisplayed()
        capture("blocked")
    }
}
