package com.revyu.app.data.prompt

import com.revyu.app.core.studyplan.PlanMode
import com.revyu.app.core.studyplan.StudyPlanChooser
import com.revyu.app.core.studyplan.StudyPlanInputs
import com.revyu.app.core.studyplan.StudyPlanSpec
import com.revyu.app.data.local.entities.DifficultyMix
import com.revyu.app.data.local.entities.QuestionType
import com.revyu.app.data.local.entities.ReviewerDetail
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TechniqueInstructionsTest {
    private fun spec(days: Int?, mode: PlanMode = PlanMode.THEORY_BASED, weak: List<String> = emptyList()): StudyPlanSpec =
        StudyPlanChooser.choose(StudyPlanInputs(days, null, weak, "English", null, null, mode))

    private val types = listOf(QuestionType.SINGLE_CHOICE)

    @Test
    fun `null and baseline plans add nothing`() {
        assertEquals("", TechniqueInstructions.forReviewer(null))
        assertEquals("", TechniqueInstructions.forFlashcards(spec(3, PlanMode.GENERIC_BASELINE)))
        assertEquals("", TechniqueInstructions.forQuestions(spec(3, PlanMode.GENERIC_BASELINE)))
    }

    @Test
    fun `baseline and null plans give exactly today's prompts`() {
        val base = PromptBuilder.buildFlashcardMessages("Math", "src", "English", 10, null)
        assertEquals(base, PromptBuilder.buildFlashcardMessages("Math", "src", "English", 10, null, plan = null))
        assertEquals(
            base,
            PromptBuilder.buildFlashcardMessages("Math", "src", "English", 10, null, plan = spec(1, PlanMode.GENERIC_BASELINE))
        )
    }

    @Test
    fun `a theory-based plan only appends to the baseline system prompt`() {
        val base = PromptBuilder.buildQuestionMessages("Math", "src", "English", 10, types, DifficultyMix.BALANCED, null)
            .first().content
        val planned = PromptBuilder.buildQuestionMessages(
            "Math", "src", "English", 10, types, DifficultyMix.BALANCED, null, plan = spec(14)
        ).first().content
        assertTrue(planned.startsWith(base))
        assertTrue(planned.length > base.length)

        val reviewerBase = PromptBuilder.buildReviewerMessages("Math", "src", "English", ReviewerDetail.STANDARD, null).first().content
        val reviewerPlanned = PromptBuilder.buildReviewerMessages(
            "Math", "src", "English", ReviewerDetail.STANDARD, null, plan = spec(14)
        ).first().content
        assertTrue(reviewerPlanned.startsWith(reviewerBase))
    }

    @Test
    fun `deep plan adds overview and why callouts to the reviewer`() {
        val text = TechniqueInstructions.forReviewer(spec(14))
        assertTrue(text.contains("previews how the topics connect"))
        assertTrue(text.contains("starts with \"Why:\""))
    }

    @Test
    fun `interleaving appears for quick recall but not for cram`() {
        assertTrue(TechniqueInstructions.forFlashcards(spec(4)).contains("consecutive cards come from different topics"))
        assertFalse(TechniqueInstructions.forFlashcards(spec(1)).contains("consecutive cards come from different topics"))
        assertTrue(TechniqueInstructions.forQuestions(spec(4)).contains("consecutive questions come from different topics"))
    }

    @Test
    fun `misconception technique asks to name the misconception`() {
        assertTrue(TechniqueInstructions.forQuestions(spec(1)).contains("name the misconception"))
    }

    @Test
    fun `student note is added in a labeled line and sanitized`() {
        val text = TechniqueInstructions.forNote("focus on\nchapter 3")
        assertTrue(text.contains("STUDENT FOCUS NOTE"))
        assertTrue(text.contains("focus on chapter 3"))
        assertEquals("", TechniqueInstructions.forNote("   "))
    }

    @Test
    fun `weak topics are named and weighted`() {
        val text = TechniqueInstructions.forQuestions(spec(4, weak = listOf("Cell Biology")))
        assertTrue(text.contains("Cell Biology"))
        assertTrue(text.contains("about 40%"))
    }
}