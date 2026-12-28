package app.iris.tasks

import org.junit.Assert.assertEquals
import org.junit.Test

/** What a tick does to a list at once. The same as in the core, which [CoreTasksTest] compares. */
class TaskTicksTest {
    private val school = TaskSamples.school
    private fun TaskContents.done() = all.filter { it.done }.map { it.id }

    @Test fun `a tick takes along what is below, and nothing beside it`() {
        assertEquals(listOf("sources", "slides", "pictures", "map"), school.ticked(setOf("slides"), true, 9).done())
        assertEquals("what was done keeps its time", 6L, school.ticked(setOf("talk"), true, 9).all.single { it.id == "map" }.doneAt)
        assertEquals(listOf("vocabulary", "sources", "map"), school.ticked(setOf("vocabulary"), true, 9).done())
        assertEquals(false, school.ticked(setOf("vocabulary"), true, 9).all.first().overdue)
    }

    @Test fun `opening again opens what is above, and nothing below`() {
        val all = school.ticked(setOf("talk"), true, 9)
        assertEquals(listOf("sources", "map", "practice"), all.ticked(setOf("pictures"), false, 9).done())
        assertEquals(listOf("sources", "slides", "pictures", "map", "practice"), all.ticked(setOf("talk"), false, 9).done())
    }

    @Test fun `of a task and its subtasks only the task is moved`() {
        assertEquals(listOf("sources", "slides", "exercise"), school.tops(setOf("exercise", "map", "slides", "sources")).map { it.id })
        assertEquals(listOf("talk"), school.tops(setOf("practice", "talk", "map")).map { it.id })
        assertEquals(listOf("pictures", "map"), school.below("slides").map { it.id })
    }

    @Test fun `ticks count what was tapped, and what went along only when that is as it was`() {
        val ticks = TaskTicks()
        ticks.add(setOf("talk"), true, school.turned(setOf("talk"), true))
        assertEquals(1, ticks.done)
        ticks.add(setOf("talk"), false, school.ticked(setOf("talk"), true, 9).turned(setOf("talk"), false))
        assertEquals("the subtasks stay done", false, ticks.isNothing)
        assertEquals(school.turned(setOf("talk"), true).size - 1, ticks.done)
    }
}
