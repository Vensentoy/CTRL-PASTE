package com.revyu.app.core.research

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PseudonymTest {
    @Test
    fun `same input gives same label and different participants differ`() {
        assertEquals(Pseudonym.of("p1", "abc"), Pseudonym.of("p1", "abc"))
        assertNotEquals(Pseudonym.of("p1", "abc"), Pseudonym.of("p2", "abc"))
    }

    @Test
    fun `label does not contain the raw value and has the requested length`() {
        val label = Pseudonym.of("p1", "Biology 101", 12)
        assertEquals(12, label.length)
        assertFalse(label.contains("Biology"))
    }

    @Test
    fun `participant code looks like R dash eight hex characters`() {
        assertTrue(Regex("R-[0-9A-F]{8}").matches(Pseudonym.participantCode("some-uuid")))
    }
}