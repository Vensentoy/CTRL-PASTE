package com.revyu.app.core.studyplan

import com.revyu.app.data.remote.GeneratedOutline
import com.revyu.app.data.remote.GeneratedTopic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OutlineSelectionTest {
    private fun outline() = GeneratedOutline(
        listOf(
            GeneratedTopic(id = "t1", title = "Cells"),
            GeneratedTopic(id = "t2", title = " Enzymes "),
            GeneratedTopic(id = "t3", title = "DNA")
        )
    )

    @Test
    fun `unchecked topics are removed and order is kept`() {
        val result = OutlineSelection.withoutExcluded(outline(), setOf("t2"))
        assertEquals(listOf("t1", "t3"), result.topics.map { it.id })
    }

    @Test
    fun `starred titles skip excluded topics and are trimmed`() {
        val titles = OutlineSelection.starredTitles(outline(), setOf("t1", "t2", "t3"), setOf("t1"))
        assertEquals(listOf("Enzymes", "DNA"), titles)
    }

    @Test
    fun `cannot generate when outline is missing or everything is unchecked`() {
        assertFalse(OutlineSelection.canGenerate(null, emptySet()))
        assertFalse(OutlineSelection.canGenerate(outline(), setOf("t1", "t2", "t3")))
        assertTrue(OutlineSelection.canGenerate(outline(), setOf("t1")))
    }
}