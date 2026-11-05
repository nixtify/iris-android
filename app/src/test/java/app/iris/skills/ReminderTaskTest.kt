package app.iris.skills

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReminderTaskTest {
    @Test fun englishReminderIsATask() {
        assertEquals("call the plumber", ReminderTask.title("remind me to call the plumber"))
        assertEquals("buy milk", ReminderTask.title("Please remind me to buy milk."))
        assertEquals("take the bins out", ReminderTask.title("don't let me forget to take the bins out"))
    }
    @Test fun germanReminderIsATask() {
        assertEquals("den Klempner anzurufen", ReminderTask.title("erinner mich daran den Klempner anzurufen"))
        assertEquals("Milch kaufen", ReminderTask.title("vergiss nicht Milch kaufen"))
    }
    @Test fun otherSentencesAreNot() {
        assertNull(ReminderTask.title("call the plumber"))
        assertNull(ReminderTask.title("what is the weather"))
    }
}
