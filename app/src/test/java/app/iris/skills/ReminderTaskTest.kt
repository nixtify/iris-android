package app.iris.skills

import app.iris.skills.ReminderTask.Reminder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReminderTaskTest {
    @Test fun englishReminderIsATask() {
        assertEquals(Reminder("call the plumber", null), ReminderTask.parse("remind me to call the plumber"))
        assertEquals(Reminder("buy milk", null), ReminderTask.parse("Please remind me to buy milk."))
        assertEquals(Reminder("take the bins out", null), ReminderTask.parse("don't let me forget to take the bins out"))
    }
    @Test fun timeInTheSentenceIsKept() {
        assertEquals(Reminder("clean the kitchen", "in two days"), ReminderTask.parse("Can you remind me in two days to clean the kitchen?"))
        assertEquals(Reminder("clean the kitchen", "in two weeks"), ReminderTask.parse("Can you remind me uh in two weeks to clean the kitchen"))
        assertEquals(Reminder("call him to say hi", null), ReminderTask.parse("remind me to call him to say hi"))
    }
    @Test fun bareRemindAsksWhat() {
        assertEquals(Reminder("", null), ReminderTask.parse("Can you remind me?"))
    }
    @Test fun germanReminderIsATask() {
        assertEquals(Reminder("den Klempner anzurufen", null), ReminderTask.parse("erinner mich daran den Klempner anzurufen"))
        assertEquals(Reminder("Milch kaufen", null), ReminderTask.parse("vergiss nicht Milch kaufen"))
        assertEquals(Reminder("die Küche zu putzen", "in zwei Tagen"), ReminderTask.parse("erinner mich in zwei Tagen daran die Küche zu putzen"))
    }
    @Test fun otherSentencesAreNot() {
        assertNull(ReminderTask.parse("call the plumber"))
        assertNull(ReminderTask.parse("what is the weather"))
    }
}
