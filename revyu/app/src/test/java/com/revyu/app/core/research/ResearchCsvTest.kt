package com.revyu.app.core.research

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ResearchCsvTest {
    @Test
    fun `fields with commas quotes or line breaks are quoted`() {
        assertEquals("plain", ResearchCsv.field("plain"))
        assertEquals("\"a,b\"", ResearchCsv.field("a,b"))
        assertEquals("\"say \"\"hi\"\"\"", ResearchCsv.field("say \"hi\""))
        assertEquals("\"a\nb\"", ResearchCsv.field("a\nb"))
    }

    @Test
    fun `null becomes an empty field`() {
        assertEquals("a,,b", ResearchCsv.line("a", null, "b"))
    }

    @Test
    fun `study set csv has a header and one row per set`() {
        val csv = ResearchCsv.studySets(
            "R-1",
            listOf(
                StudySetRow(
                    studySet = "set1", subject = "subj", createdDate = LocalDate.of(2026, 11, 20),
                    afterConsent = true, planMode = "THEORY_BASED", goal = "QUICK_RECALL",
                    goalOverridden = false, daysUntilExam = 4,
                    techniques = listOf("INTERLEAVING", "RETRIEVAL_PRACTICE"), weakTopicCount = 2,
                    reviewerDetail = "STANDARD", difficultyMix = "BALANCED", flashcardCount = 20, maxQuestions = 30
                )
            )
        )
        val lines = csv.trim().lines()
        assertEquals(2, lines.size)
        assertTrue(lines[0].startsWith("participant,subject,study_set"))
        assertTrue(
            lines[1].startsWith("R-1,subj,set1,2026-11-20,true,THEORY_BASED,QUICK_RECALL,false,4,INTERLEAVING|RETRIEVAL_PRACTICE")
        )
    }

    @Test
    fun `attempt csv leaves an unsubmitted date empty`() {
        val csv = ResearchCsv.attempts(
            "R-1",
            listOf(AttemptRow("set1", "att1", LocalDate.of(2026, 11, 21), null, 10, 7, 70f, 300))
        )
        assertTrue(csv.trim().lines()[1].startsWith("R-1,set1,att1,2026-11-21,,10,7,70.0,300"))
    }
}