package app.iris

import app.iris.skills.LocalTask
import app.iris.skills.TaskCommands
import app.iris.skills.TasksOrgData
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class TasksOrgTest : StringSpec({
    val today = LocalDate.parse("2026-11-05")
    "German and English task-list questions retain the requested day" {
        listOf("Welche Aufgaben habe ich morgen?", "Zeige meine Aufgaben für morgen", "Show my tasks tomorrow", "What are my todos tomorrow?").forEach {
            TaskCommands.read(it, today)?.day shouldBe today.plusDays(1)
        }
    }
    "listing all tasks does not invent a due date" {
        listOf("Meine Aufgaben", "Lies meine Aufgaben", "List my tasks", "What are my to-dos?").forEach {
            TaskCommands.read(it, today)?.day shouldBe null
            (TaskCommands.read(it, today) != null) shouldBe true
        }
    }
    "German and English week questions retain a seven day range" {
        listOf("Welche Aufgaben habe ich nächste Woche?", "Show my tasks next week").forEach {
            TaskCommands.read(it, today)?.days shouldBe 7
        }
    }
    "task creation is not mistaken for reading" {
        listOf("Erstelle eine Aufgabe einkaufen", "Add tasks for tomorrow", "Create a task", "Wie ist das Wetter?").forEach { TaskCommands.read(it, today) shouldBe null }
    }
    val zone = ZoneId.of("Europe/Berlin")
    val now = Instant.parse("2026-11-05T10:00:00Z")
    fun stamp(day: LocalDate) = day.atStartOfDay(zone).toInstant().toEpochMilli()
    "a day query compares all-day and timed task dates in the local zone" {
        TasksOrgData.visible(LocalTask(1,"Example",null,stamp(today)), today, now, zone) shouldBe true
        TasksOrgData.visible(LocalTask(2,"Example",null,stamp(today)+40_000_001), today, now, zone) shouldBe true
        TasksOrgData.visible(LocalTask(3,"Example",null,stamp(today.plusDays(1))), today, now, zone) shouldBe false
    }
    "undated tasks belong to the open list but not to a fabricated day" {
        val task = LocalTask(1,"Example",null,null)
        TasksOrgData.visible(task,null,now,zone) shouldBe true
        TasksOrgData.visible(task,today,now,zone) shouldBe false
    }
    "completed and future-hidden tasks are excluded" {
        TasksOrgData.visible(LocalTask(1,"Example",null,null,completed=true),null,now,zone) shouldBe false
        TasksOrgData.visible(LocalTask(2,"Example",null,null,hiddenUntil=stamp(today.plusDays(2))),null,now,zone) shouldBe false
    }
    "the end of a requested range is exclusive for hidden and due tasks" {
        TasksOrgData.visible(LocalTask(1,"Example",null,stamp(today),hiddenUntil=stamp(today.plusDays(1))),today,now,zone) shouldBe false
        TasksOrgData.visible(LocalTask(2,"Example",null,stamp(today.plusDays(6))),today,now,zone,7) shouldBe true
        TasksOrgData.visible(LocalTask(3,"Example",null,stamp(today.plusDays(7))),today,now,zone,7) shouldBe false
    }
})
