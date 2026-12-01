package com.revyu.app.core.studyplan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StudentNoteTest {
    @Test
    fun `empty or blank notes become null`() {
        assertNull(StudentNote.sanitize(null))
        assertNull(StudentNote.sanitize("   \n  "))
    }

    @Test
    fun `whitespace and line breaks are collapsed`() {
        assertEquals("focus on ch 3", StudentNote.sanitize("  focus\n on   ch 3 "))
    }

    @Test
    fun `length is capped`() {
        assertEquals(StudentNote.MAX_CHARS, StudentNote.sanitize("a".repeat(500))!!.length)
    }
}