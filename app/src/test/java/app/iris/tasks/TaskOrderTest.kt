package app.iris.tasks

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Where a line can be dragged to. */
class TaskOrderTest {
    private val shopping = TaskSamples.shopping.lines(TaskFolds(done = true))
    private val school = TaskSamples.school.lines(TaskFolds(subtasks = setOf("talk", "slides", "pictures")))
    private fun List<TaskLine>.ids() = map { it.key.substringAfter(":") }
    private fun List<TaskLine>.drag(from: String, to: String) = moved("item:$from", if (any { it.key == "section:$to" }) "section:$to" else "item:$to")

    @Test fun `over the head of a section an item goes into the next or the one before`() {
        val into = shopping.drag("paper", "baker")!!
        assertEquals(listOf("baker", "paper", "rolls", "bread", "market"), into.ids().take(5))
        assertEquals(TaskPlace("baker", null, "rolls"), into.placeOf("item:paper"))
        assertEquals(listOf(0 to 3, 1 to 3, 2 to 3), into.filterIsInstance<TaskLine.Item>().take(3).map { it.index to it.count })
        val back = into.drag("rolls", "paper")!!.drag("rolls", "baker")!!
        assertEquals(TaskPlace(null, null, null), back.placeOf("item:rolls"))
        assertEquals(TaskPlace("market", "apples", null), shopping.drag("bread", "market")!!.drag("bread", "apples")!!.placeOf("item:bread"))
    }

    @Test fun `an empty section takes one, what is done takes none`() {
        val empty = shopping.drag("apples", "drugstore")!!
        assertEquals(TaskPlace("drugstore", null, null), empty.placeOf("item:apples"))
        assertNull(shopping.moved("item:apples", "done"))
        assertNull(shopping.drag("apples", "butter"))
        assertNull(shopping.drag("butter", "salt"))
    }

    @Test fun `a task never lands between another one and its subtasks`() {
        val down = school.drag("vocabulary", "talk")!!
        assertEquals(listOf("talk", "sources", "slides", "pictures", "map", "practice", "vocabulary", "book"), down.ids().take(8))
        assertEquals(TaskPlace(null, "talk", "book"), down.placeOf("item:vocabulary"))
        assertEquals(school.ids(), down.drag("vocabulary", "map")!!.ids())
        // and takes its own along
        assertEquals(listOf("vocabulary", "book", "talk", "sources"), school.drag("talk", "book")!!.ids().take(4))
    }

    @Test fun `a subtask stays with its task`() {
        val up = school.drag("practice", "map")!!
        assertEquals(listOf("sources", "practice", "slides", "pictures", "map"), up.ids().subList(2, 7))
        assertEquals(TaskPlace(null, "sources", "slides"), up.placeOf("item:practice"))
        assertNull(school.drag("practice", "talk"))
        assertNull(school.drag("sources", "book"))
        assertNull("the only one there", school.drag("map", "pictures"))
    }

    @Test fun `one step up or down stays among those beside it`() {
        assertEquals(listOf("talk", "sources", "slides"), school.stepped("item:vocabulary", down = true)!!.ids().take(3))
        assertEquals("talk", school.stepped("item:book", down = false)!!.let { it.ids()[it.ids().indexOf("book") + 1] })
        assertNull(school.stepped("item:book", down = true))
        assertNull(school.stepped("item:sources", down = false))
        assertNull(shopping.stepped("item:rolls", down = false))
    }
}
