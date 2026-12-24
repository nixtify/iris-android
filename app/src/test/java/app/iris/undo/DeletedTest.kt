package app.iris.undo

import androidx.test.core.app.ApplicationProvider
import android.app.Application
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import java.io.IOException
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.stypox.dicio.iris.memory.MemoryDoc
import org.stypox.dicio.iris.shortcuts.UserAction
import org.stypox.dicio.iris.shortcuts.UserActionStore
import org.stypox.dicio.iris.shortcuts.UserActionType

class DeletedTest : StringSpec({
    val doc = "name: Ada\nhund: Bello\nfact_1: Spielt Geige\nfact_2: Mag Tee\n"
    val all = MemoryDoc.bullets(doc)
    fun without(vararg lines: String) = MemoryDoc.render(all - lines.toSet())
    fun deleted(vararg lines: String) = Deleted(lines.toList(), all)

    "it stands where it stood, whatever came or went since" {
        listOf("a", "c").withBack("b", listOf("a", "b", "c")) shouldBe listOf("a", "b", "c")
        listOf("b", "c").withBack("a", listOf("a", "b", "c")) shouldBe listOf("a", "b", "c")
        listOf("a", "b", "new").withBack("c", listOf("a", "b", "c")) shouldBe listOf("a", "b", "c", "new")
        listOf("a", "d").withBack("c", listOf("a", "b", "c", "d")) shouldBe listOf("a", "c", "d")
        emptyList<String>().withBack("b", listOf("a", "b")) shouldBe listOf("b")
    }
    "each entry of the memory comes back with its name, its words and its place" {
        all.forEach { MemoryDoc.putBack(without(it), deleted(it)) shouldBe (doc to 0) }
    }
    "after everything was forgotten all of it comes back, and what is new stays behind it" {
        MemoryDoc.putBack("", Deleted(all, all)) shouldBe (doc to 0)
        MemoryDoc.putBack("katze: Mia\n", Deleted(all, all)) shouldBe ("${doc}katze: Mia\n" to 0)
        // The new fact got the number of an old one: the old one takes the next, and keeps its place.
        MemoryDoc.putBack("fact_1: Mag Kaffee\n", Deleted(all, all)) shouldBe ("name: Ada\nhund: Bello\nfact_2: Spielt Geige\nfact_3: Mag Tee\nfact_1: Mag Kaffee\n" to 0)
    }
    "a name that means something else by now is not overwritten" {
        MemoryDoc.putBack(without("hund: Bello") + "hund: Rex\n", deleted("hund: Bello")) shouldBe (without("hund: Bello") + "hund: Rex\n" to 1)
    }
    "a memory that filled up takes as much as fits and says how much did not" {
        val full = List(MemoryDoc.MAX_BULLETS - 1) { "note_$it: Fakt $it" }
        MemoryDoc.putBack(MemoryDoc.render(full), Deleted(all.take(2), all)) shouldBe (MemoryDoc.render(listOf("name: Ada") + full) to 1)
    }
    "a fact that was remembered again meanwhile does not stand there twice" {
        MemoryDoc.putBack("fact_1: mag Tee\n", Deleted(all, all)) shouldBe ("name: Ada\nhund: Bello\nfact_2: Spielt Geige\nfact_1: mag Tee\n" to 0)
        // under a name of its own it is an entry of its own
        MemoryDoc.putBack("fact_1: Bello\n", deleted("hund: Bello")) shouldBe ("hund: Bello\nfact_1: Bello\n" to 0)
    }
    "the offer is used up by taking it, unless nothing could be stored" {
        val offer = deleted("hund: Bello").offer()
        offer.taken { 0 } shouldBe null
        val lost = offer.taken { 2 }
        (lost as Undo.NoPlace).count shouldBe 2
        lost.taken { error("there is nothing left to bring back") } shouldBe lost
        val failed = offer.taken { throw IOException() } as Undo.Offer
        failed.failed shouldBe true
        failed.taken { it.gone.size - 1 } shouldBe null
        Deleted(emptyList<String>(), all).offer() shouldBe null
    }
    "twice brings it back once" {
        MemoryDoc.putBack(doc, deleted("hund: Bello")) shouldBe (doc to 0)
    }
})

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class DeletedFavoriteTest {
    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private fun page(id: String, phrase: String = "seite $id") = UserAction(id, "Seite $id", listOf(phrase), UserActionType.OPEN_URL, "https://example.org/$id", confirm = false)
    private val kept get() = UserActionStore.all(context).map { it.id }
    @After fun clear() = kept.forEach { UserActionStore.remove(context, it) }

    @Test fun aFavoriteComesBackAsItWas() {
        val all = listOf("1", "2", "3").map(::page).onEach { UserActionStore.save(context, it) }
        for (id in listOf("1", "2", "3")) {
            val deleted = UserActionStore.remove(context, id)
            assertEquals(0, UserActionStore.putBack(context, deleted))
            assertEquals(all, UserActionStore.all(context))
            assertEquals("twice", 0, UserActionStore.putBack(context, deleted))
            assertEquals(all, UserActionStore.all(context))
        }
    }
    @Test fun itsPhraseMayBelongToAnotherByNow() {
        listOf("1", "2").map(::page).forEach { UserActionStore.save(context, it) }
        val deleted = UserActionStore.remove(context, "1")
        UserActionStore.save(context, page("9", phrase = "Seite 1"))
        assertEquals(1, UserActionStore.putBack(context, deleted))
        assertEquals(listOf("2", "9"), kept)
    }
}
