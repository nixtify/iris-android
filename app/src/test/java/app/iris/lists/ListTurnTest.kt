package app.iris.lists

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.FakeModel
import app.iris.assistant.Assistant
import app.iris.assistant.ChatCard
import app.iris.ui.say
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.stypox.dicio.iris.provider.IrisCloudPreferences

/** The model's tools and the page work on the same lists, with sections, amounts and remarks. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ListTurnTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val lists = ListFixtures(context)
    private val model = FakeModel(context)
    private val before = Locale.getDefault()
    private lateinit var assistant: Assistant

    @Before fun setUp() { Locale.setDefault(Locale.GERMAN); lists.clear(); model.connect(); assistant = Assistant(context) }
    @After fun tearDown() { IrisCloudPreferences.setAiRules(context, ""); model.disconnect(); lists.clear(); Locale.setDefault(before) }

    private fun item(title: String, vararg more: Pair<String, Any>) = JSONObject().put("title", title).also { o -> more.forEach { (name, value) -> o.put(name, value) } }
    private fun atRewe() = JSONObject().put("list", "Einkauf").put("section", "Rewe").put("items", JSONArray(listOf(item("Milch", "quantity" to 2, "unit" to "l"), item("Käse", "remark" to "im Angebot"))))

    @Test fun whatTheModelAddsIsOnThePageAndOnTheCard() {
        model.calls("list_add" to atRewe()); model.says("Steht drauf.")
        val card = assistant.say("Zwei Liter Milch und Käse bei Rewe").card as ChatCard.LocalItems
        assertEquals("Einkauf", card.title)
        assertEquals(listOf("Milch" to "2 l · Rewe", "Käse" to "im Angebot · Rewe"), card.items.map { it.title to it.detail })
        assertEquals(listOf("Milch", "Käse"), lists.titles())
        assertEquals("2 l · Rewe", lists.item("Milch").detail)
    }

    @Test fun whatIsOnThePageIsFoundByTheModel() {
        lists.fill("Dübel", list = "Baumarkt")
        model.calls("list_show" to JSONObject().put("list", "Baumarkt")); model.says("Dübel.")
        assistant.say("Was brauche ich aus dem Baumarkt?")
        assertTrue(model.results().single().toString(), "Dübel" in model.results().single().toString())
    }

    /** The question comes from what stands on the list, a no leaves it, and what goes after the yes comes back. */
    @Test fun deletingAsksAndCanBeTakenBack() {
        lists.fill("Milch", "Brot", "Eier")
        fun asks() {
            model.calls("list_delete_items" to JSONObject().put("ids", JSONArray(listOf(lists.named("Milch"), lists.named("Brot"))))); model.says("Sollen sie weg?")
            val asked = assistant.say("Milch und Brot können weg").question.orEmpty()
            assertTrue(asked, "2 " in asked && "Milch" in asked && "Brot" in asked)
        }
        asks(); model.decides("no"); model.says("Gut, sie bleiben."); assistant.say("Nein")
        assertEquals(3, lists.titles().size)
        asks(); model.decides("yes", "entry.draft"); model.says("Weg."); assistant.say("Ja, löschen")
        assertEquals(listOf("Eier"), lists.titles())
        model.calls("entry_undo" to JSONObject()); model.says("Wieder da."); assistant.say("Nimm das zurück")
        assertEquals(setOf("Milch", "Brot", "Eier"), lists.titles().toSet())
    }

    @Test fun theUsersRulesForListsReachTheModel() {
        IrisCloudPreferences.setAiRules(context, "Obst kommt immer auf die Marktliste")
        model.says("Mach ich."); assistant.say("Ich brauche Äpfel")
        assertTrue(model.asked.last().toString().contains("Eigene Regeln für Listen: Obst kommt immer auf die Marktliste"))
        IrisCloudPreferences.setAiRules(context, " ")
        model.says("Mach ich."); assistant.say("Ich brauche Birnen")
        assertTrue("Eigene Regeln" !in model.asked.last().toString())
    }

    /** Earlier versions sent the rules only while tidying up was on. */
    @Test fun rulesWrittenBeforeStayOnThePhoneWhileTidyingUpIsOff() {
        IrisCloudPreferences.setAiOrganize(context, false)
        IrisCloudPreferences.setAiRules(context, "Obst kommt immer auf die Marktliste")
        IrisCloudPreferences.forget(context, "ai-rules-every-request")   // as an earlier version left them
        try {
            model.says("Mach ich."); assistant.say("Ich brauche Äpfel")
            assertTrue("Marktliste" !in model.asked.last().toString())
            IrisCloudPreferences.setAiRules(context, IrisCloudPreferences.aiRules(context))
            model.says("Mach ich."); assistant.say("Ich brauche Birnen")
            assertTrue("Marktliste" in model.asked.last().toString())
        } finally { IrisCloudPreferences.setAiOrganize(context, true) }
    }
}
