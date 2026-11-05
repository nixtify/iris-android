package org.stypox.dicio.iris.nlu

import org.junit.Assert.assertEquals
import org.junit.Test

class NetCommandsTest {
    @Test fun noiseIsRemoved() {
        assertEquals("open YouTube music", NetCommands.canonical("open_app", "Can you search up uh YouTube music?"))
        assertEquals("search for web extension", NetCommands.canonical("search_web", "Not open app search for uh web extension."))
        assertEquals("open WhatsApp", NetCommands.canonical("open_app", "Open WhatsApp."))
    }
    @Test fun timetableFallsBackToADateWord() {
        assertEquals("timetable today", NetCommands.canonical("school_timetable", "We have to go to school."))
        assertEquals("timetable tomorrow", NetCommands.canonical("school_timetable", "what do I have tomorrow in school"))
    }
}
