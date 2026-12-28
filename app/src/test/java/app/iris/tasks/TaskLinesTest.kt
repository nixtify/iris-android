package app.iris.tasks

import org.junit.Assert.assertEquals
import org.junit.Test

/** Which lines of a list are on the screen, and in what order. */
class TaskLinesTest {
    private fun TaskContents.shown(folds: TaskFolds = TaskFolds()) = lines(folds).map {
        when (it) {
            is TaskLine.Item -> it.item.id
            is TaskLine.Section -> "[${it.name} ${it.open}]"
            is TaskLine.Done -> "[done ${it.count}]"
        }
    }

    @Test fun `items without a section come first and what is done last, the last one ticked on top`() {
        val list = TaskSamples.shopping
        assertEquals(listOf("paper", "[Bäcker 2]", "rolls", "bread", "[Supermarkt 4]", "flour", "milk", "cinnamon", "apples", "[Drogerie 0]", "[done 3]"), list.shown())
        assertEquals(listOf("[done 3]", "butter", "cream", "salt"), list.shown(TaskFolds(done = true)).takeLast(4))
    }

    @Test fun `a folded section keeps its head and its count`() =
        assertEquals(listOf("paper", "[Bäcker 2]", "[Supermarkt 4]"), TaskSamples.shopping.shown(TaskFolds().toggleSection("baker")).take(3))

    @Test fun `while the person ticks every line stays where it is, also what is opened again`() {
        val before = TaskSamples.shopping
        val folds = TaskFolds(done = true, held = before.doneAt())
        val after = before.ticked(setOf("milk", "paper"), true, 99).ticked(setOf("cream"), false, 99)
        fun order(list: TaskContents, folds: TaskFolds) = list.lines(folds).filterIsInstance<TaskLine.Item>().map { it.item.id }
        assertEquals(order(before, folds), order(after, folds))
        assertEquals(listOf("milk", "paper", "butter", "salt"), order(after, TaskFolds(done = true)).takeLast(4).sortedBy { listOf("milk", "paper", "butter", "salt").indexOf(it) })
    }

    @Test fun `subtasks unfold level by level and stay with their task when they are done`() {
        val top = TaskSamples.school.copy(sections = emptyList())
        assertEquals(listOf("vocabulary", "talk", "book"), top.shown())
        val folds = TaskFolds().toggleSubtasks("talk")
        assertEquals(listOf("vocabulary", "talk", "sources", "slides", "practice", "book"), top.shown(folds))
        assertEquals(listOf("slides", "pictures", "practice"), top.shown(folds.toggleSubtasks("slides")).subList(3, 6))
        assertEquals(top.shown(), top.shown(folds.toggleSubtasks("talk")))
    }

    @Test fun `the count of subtasks takes in every level`() {
        val talk = TaskSamples.school.lines(TaskFolds()).filterIsInstance<TaskLine.Item>().single { it.item.id == "talk" }
        assertEquals(5 to 2, talk.below to talk.ticked)
    }

    @Test fun `a task that is done takes its subtasks along`() {
        val list = TaskContents(listOf(TaskItem("a", "A", doneAt = 1), TaskItem("a1", "A1", depth = 1, doneAt = 1), TaskItem("b", "B")))
        assertEquals(listOf("b", "[done 1]", "a", "a1"), list.shown(TaskFolds(subtasks = setOf("a"), done = true)))
    }

    @Test fun `lines that stand together know their place`() {
        val lines = TaskSamples.shopping.lines(TaskFolds()).filterIsInstance<TaskLine.Item>()
        assertEquals(listOf(0 to 1, 0 to 2, 1 to 2, 0 to 4), lines.take(4).map { it.index to it.count })
    }

    @Test fun `no two lines have the same key, and an empty list has none`() {
        val keys = TaskSamples.shopping.lines(TaskFolds(done = true)).map { it.key }
        assertEquals(keys.distinct(), keys)
        assertEquals(emptyList<TaskLine>(), TaskContents(emptyList()).lines(TaskFolds()))
    }
}
