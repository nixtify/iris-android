package app.iris.tasks

import java.time.LocalDate
import java.time.LocalTime

/** Invented lists for the tests and their pictures. Today is a Wednesday. */
object TaskSamples {
    val today: LocalDate = LocalDate.of(2026, 12, 23)

    val lists = listOf(
        TaskList("shop", "Einkauf", "green", open = 7), TaskList("school", "Schule", "blue", open = 7, overdue = 1),
        TaskList("move", "Umzug", "orange", open = 6), TaskList("party", "Geburtstag Mira", "pink", total = 4), TaskList("garden", "Garten", "teal"), TaskList("new", "Aus einer neueren Version", "magenta", open = 1),
    )

    val shopping = TaskContents(
        listOf(TaskItem("paper", "Geschenkpapier")),
        listOf(
            TaskSection("baker", "Bäcker", listOf(TaskItem("rolls", "Brötchen", quantity = 15.0, remark = "die mit Körnern"), TaskItem("bread", "Vollkornbrot", quantity = 1.0))),
            TaskSection("market", "Supermarkt", listOf(
                TaskItem("flour", "Mehl", quantity = 2.0, unit = "kg"), TaskItem("milk", "Hafermilch", quantity = 3.0, unit = "Packungen", remark = "im Angebot"),
                TaskItem("butter", "Butter", doneAt = 30, quantity = 500.0, unit = "g"), TaskItem("cinnamon", "Zimt"), TaskItem("apples", "Äpfel", priority = TaskPriority.HIGH),
                TaskItem("salt", "Salz", doneAt = 10), TaskItem("cream", "Sahne", doneAt = 20, quantity = 0.5, unit = "l"),
            )),
            TaskSection("drugstore", "Drogerie", emptyList()),
        ),
    )

    val school = TaskContents(
        listOf(
            TaskItem("vocabulary", "Vokabeln Unit 4", due = TaskDue(LocalDate.of(2026, 12, 18)), overdue = true, priority = TaskPriority.HIGH),
            TaskItem("talk", "Referat über Gezeiten", due = TaskDue(LocalDate.of(2026, 12, 24), LocalTime.of(8, 0)), rings = true, priority = TaskPriority.MEDIUM),
            TaskItem("sources", "Quellen suchen", depth = 1, doneAt = 5), TaskItem("slides", "Folien bauen", depth = 1),
            TaskItem("pictures", "Bilder", depth = 2), TaskItem("map", "Karte der Nordsee", depth = 3, doneAt = 6), TaskItem("practice", "Einmal laut üben", depth = 1),
            TaskItem("book", "Buch zurückgeben", due = TaskDue(LocalDate.of(2026, 12, 25)), tags = listOf("Bibliothek")),
        ),
        listOf(TaskSection("maths", "Mathe", listOf(
            TaskItem("exercise", "Aufgabe 4b und 5", due = TaskDue(LocalDate.of(2026, 12, 28))), TaskItem("formulas", "Formelsammlung kaufen", priority = TaskPriority.LOW),
        ))),
    )

    /** Everything at once, and a title that does not fit into any line. */
    val full = TaskContents(
        listOf(
            TaskItem("all", "Farbe", due = TaskDue(LocalDate.of(2027, 1, 9), LocalTime.of(14, 30)), priority = TaskPriority.HIGH, quantity = 2.5, unit = "l",
                remark = "matt, für das kleine Zimmer", tags = listOf("Baumarkt", "Renovieren")),
            TaskItem("all-sub", "Farbkarte mitnehmen", depth = 1),
            TaskItem("long", "Die Donaudampfschifffahrtsgesellschaft fragen, ob die alten Unterlagen vom Dachboden noch gebraucht werden oder weg können"),
        ),
    )
}
