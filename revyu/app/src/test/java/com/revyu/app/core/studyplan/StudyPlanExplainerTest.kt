package com.revyu.app.core.studyplan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StudyPlanExplainerTest {
    private fun spec(days: Int?, override: StudyGoal? = null, weak: List<String> = emptyList(), mode: PlanMode = PlanMode.THEORY_BASED) =
        StudyPlanChooser.choose(StudyPlanInputs(days, override, weak, "English", null, null, mode))

    @Test
    fun `mentions days left and keeps claims modest`() {
        val text = StudyPlanExplainer.explain(spec(5))
        assertTrue(text.contains("Your exam is in 5 days."))
        assertTrue(text.contains("varies from person to person"))
    }

    @Test
    fun `unknown date and special day wording`() {
        assertTrue(StudyPlanExplainer.explain(spec(null)).contains("No exam date was found"))
        assertTrue(StudyPlanExplainer.explain(spec(0)).contains("today"))
        assertTrue(StudyPlanExplainer.explain(spec(1)).contains("tomorrow"))
    }

    @Test
    fun `override and weak topics are mentioned`() {
        val text = StudyPlanExplainer.explain(spec(10, StudyGoal.EXAM_CRAM, listOf("Cell Biology")))
        assertTrue(text.contains("You picked exam cram"))
        assertTrue(text.contains("Cell Biology"))
    }

    @Test
    fun `baseline mode says no strategy was applied`() {
        assertEquals(
            "This is a standard study set with no special study strategy applied.",
            StudyPlanExplainer.explain(spec(3, mode = PlanMode.GENERIC_BASELINE))
        )
    }
}