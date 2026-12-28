package app.iris.tasks

import app.iris.ui.list.Found
import app.iris.ui.list.Piece
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchOrderTest {
    private fun hit(id: String, title: String = id) = TaskHit(TaskItem(id, title), listOf(Piece(title)), emptyList(), "list", "Einkauf")
    private fun found(vararg ids: String, total: Int = ids.size) = Found("a", ids.map { hit(it) }, total)
    private fun Found<TaskHit>.ids() = first.map { it.item.id }

    @Test fun whatWasThereKeepsItsPlace() = assertEquals(listOf("a", "b", "c"), found("c", "a", "b").inPlacesOf(found("a", "b", "c"), emptySet()).ids())

    @Test fun whatIsGoneGoesAndWhatIsNewComesBelow() = assertEquals(listOf("a", "c", "d"), found("d", "c", "a").inPlacesOf(found("a", "b", "c"), emptySet()).ids())

    @Test fun whatIsDifferentIsShownAsItIsNow() =
        assertEquals("Mehl", Found("a", listOf(hit("a", "Mehl")), 1).inPlacesOf(found("a"), emptySet()).first.single().item.title)

    @Test fun whatWasTickedStaysWhenItOnlyFellOutOfTheFirst() {
        assertEquals(listOf("a", "b", "c"), found("a", "c", total = 60).inPlacesOf(found("a", "b"), setOf("b")).ids())
        // with everything shown, what is not found is not there any more
        assertEquals(listOf("a", "c"), found("a", "c").inPlacesOf(found("a", "b"), setOf("b")).ids())
    }
}
