import com.revyu.app.core.studyplan.PlanMode
import com.revyu.app.core.studyplan.StudyGoal
import com.revyu.app.core.studyplan.StudyPlanChooser
import com.revyu.app.core.studyplan.StudyPlanInputs
import com.revyu.app.core.studyplan.StudyPlanPolicy
import com.revyu.app.core.studyplan.StudyPlanSpec
import com.revyu.app.core.studyplan.StudyTechnique
import com.revyu.app.data.local.entities.DifficultyMix
import com.revyu.app.data.local.entities.ReviewerDetail
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class StudyPlanChooserTest {

    private fun inputs(
        days: Int?,
        override: StudyGoal? = null,
        weak: List<String> = emptyList(),
        detail: ReviewerDetail? = null,
        mix: DifficultyMix? = null,
        mode: PlanMode = PlanMode.THEORY_BASED
    ) = StudyPlanInputs(days, override, weak, "English", detail, mix, mode)

    @Test
    fun `goal cutoffs at the boundaries`() {
        assertEquals(StudyGoal.DEEP_UNDERSTANDING, StudyPlanChooser.defaultGoal(30))
        assertEquals(StudyGoal.DEEP_UNDERSTANDING, StudyPlanChooser.defaultGoal(7))
        assertEquals(StudyGoal.QUICK_RECALL, StudyPlanChooser.defaultGoal(6))
        assertEquals(StudyGoal.QUICK_RECALL, StudyPlanChooser.defaultGoal(2))
        assertEquals(StudyGoal.EXAM_CRAM, StudyPlanChooser.defaultGoal(1))
        assertEquals(StudyGoal.EXAM_CRAM, StudyPlanChooser.defaultGoal(0))
    }

    @Test
    fun `unknown or stale exam date uses the fallback goal and stores null days`() {
        assertEquals(StudyPlanPolicy.GOAL_WHEN_DATE_UNKNOWN, StudyPlanChooser.defaultGoal(null))
        assertEquals(StudyPlanPolicy.GOAL_WHEN_DATE_UNKNOWN, StudyPlanChooser.defaultGoal(-3))
        assertNull(StudyPlanChooser.choose(inputs(-3)).daysUntilExam)
        assertNull(StudyPlanChooser.choose(inputs(null)).daysUntilExam)
    }

    @Test
    fun `student override wins and is flagged`() {
        val spec = StudyPlanChooser.choose(inputs(days = 10, override = StudyGoal.EXAM_CRAM))
        assertEquals(StudyGoal.EXAM_CRAM, spec.goal)
        assertTrue(spec.goalOverridden)
        assertEquals(10, spec.daysUntilExam)
        assertFalse(StudyPlanChooser.choose(inputs(days = 10)).goalOverridden)
    }

    @Test
    fun `weak topics are trimmed, deduped, capped and drive the spacing technique`() {
        val spec = StudyPlanChooser.choose(
            inputs(days = 4, weak = listOf(" t1 ", "t1", "", "t2", "t3", "t4", "t5", "t6", "t7"))
        )
        assertEquals(listOf("t1", "t2", "t3", "t4", "t5"), spec.weakTopicIds)
        assertTrue(StudyTechnique.SPACING_WEAK_TOPIC_PRIORITY in spec.techniques)

        val none = StudyPlanChooser.choose(inputs(days = 4, weak = listOf("  ")))
        assertTrue(none.weakTopicIds.isEmpty())
        assertFalse(StudyTechnique.SPACING_WEAK_TOPIC_PRIORITY in none.techniques)
    }

    @Test
    fun `every theory-based plan includes retrieval practice`() {
        listOf(0, 4, 20, null).forEach { d ->
            assertTrue(StudyTechnique.RETRIEVAL_PRACTICE in StudyPlanChooser.choose(inputs(d)).techniques)
        }
    }

    @Test
    fun `technique sets differ by goal`() {
        val cram = StudyPlanChooser.choose(inputs(1)).techniques
        val deep = StudyPlanChooser.choose(inputs(14)).techniques
        assertFalse(StudyTechnique.ELABORATION in cram)
        assertFalse(StudyTechnique.ADVANCE_ORGANIZER in cram)
        assertTrue(StudyTechnique.MISCONCEPTION_DISTRACTORS in cram)
        assertTrue(StudyTechnique.ELABORATION in deep)
        assertTrue(StudyTechnique.ADVANCE_ORGANIZER in deep)
        assertTrue(StudyTechnique.WORKED_EXAMPLES in deep)
    }

    @Test
    fun `reviewer detail defaults follow the goal but student choices are respected`() {
        assertEquals(ReviewerDetail.CONCISE, StudyPlanChooser.choose(inputs(1)).reviewerDetail)
        assertEquals(ReviewerDetail.STANDARD, StudyPlanChooser.choose(inputs(4)).reviewerDetail)
        assertEquals(ReviewerDetail.DETAILED, StudyPlanChooser.choose(inputs(14)).reviewerDetail)
        val chosen = StudyPlanChooser.choose(inputs(1, detail = ReviewerDetail.DETAILED, mix = DifficultyMix.HARDER))
        assertEquals(ReviewerDetail.DETAILED, chosen.reviewerDetail)
        assertEquals(DifficultyMix.HARDER, chosen.difficultyMix)
    }

    @Test
    fun `generic baseline has no techniques or weak topics and uses today's defaults`() {
        val spec = StudyPlanChooser.choose(
            inputs(days = 1, weak = listOf("t1"), mode = PlanMode.GENERIC_BASELINE)
        )
        assertEquals(PlanMode.GENERIC_BASELINE, spec.mode)
        assertTrue(spec.techniques.isEmpty())
        assertTrue(spec.weakTopicIds.isEmpty())
        assertEquals(ReviewerDetail.STANDARD, spec.reviewerDetail)
        assertEquals(DifficultyMix.BALANCED, spec.difficultyMix)
    }

    @Test
    fun `spec survives a JSON round trip`() {
        val spec = StudyPlanChooser.choose(inputs(days = 3, weak = listOf("t2", "t9")))
        val json = Json.encodeToString(spec)
        assertEquals(spec, Json.decodeFromString<StudyPlanSpec>(json))
    }
}