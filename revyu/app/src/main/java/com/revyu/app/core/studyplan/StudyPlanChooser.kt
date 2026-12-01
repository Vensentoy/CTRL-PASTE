package com.revyu.app.core.studyplan

import com.revyu.app.data.local.entities.DifficultyMix
import com.revyu.app.data.local.entities.ReviewerDetail

/**
 * Tunable thresholds. These are untested starting guesses (not research-derived), kept in one
 * place so the study can adjust them.
 */
object StudyPlanPolicy {
    /** daysUntilExam >= this -> DEEP_UNDERSTANDING. */
    const val DEEP_MIN_DAYS = 7
    /** daysUntilExam < this -> EXAM_CRAM. Between the two -> QUICK_RECALL. */
    const val CRAM_BELOW_DAYS = 2
    /** Goal used when there is no usable exam date. */
    val GOAL_WHEN_DATE_UNKNOWN = StudyGoal.QUICK_RECALL
    const val MAX_WEAK_TOPICS = 5
    /** Which plan mode the app uses. GENERIC_BASELINE reproduces the old prompts. */
    val ACTIVE_MODE = PlanMode.THEORY_BASED
}

data class StudyPlanInputs(
    val daysUntilExam: Int?,
    val goalOverride: StudyGoal? = null,
    val weakTopicIds: List<String> = emptyList(),
    val language: String,
    /** The student's own choices from the existing create flow; null means "use the plan's default". */
    val requestedReviewerDetail: ReviewerDetail? = null,
    val requestedDifficultyMix: DifficultyMix? = null,
    val mode: PlanMode = PlanMode.THEORY_BASED
)

object StudyPlanChooser {

    /** Default goal from days left. Negative values (a stale date) are treated as unknown. */
    fun defaultGoal(daysUntilExam: Int?): StudyGoal {
        val days = daysUntilExam?.takeIf { it >= 0 } ?: return StudyPlanPolicy.GOAL_WHEN_DATE_UNKNOWN
        return when {
            days >= StudyPlanPolicy.DEEP_MIN_DAYS -> StudyGoal.DEEP_UNDERSTANDING
            days < StudyPlanPolicy.CRAM_BELOW_DAYS -> StudyGoal.EXAM_CRAM
            else -> StudyGoal.QUICK_RECALL
        }
    }

    fun choose(input: StudyPlanInputs): StudyPlanSpec {
        val goal = input.goalOverride ?: defaultGoal(input.daysUntilExam)
        val days = input.daysUntilExam?.takeIf { it >= 0 }

        if (input.mode == PlanMode.GENERIC_BASELINE) {
            // Mirrors today's behavior: no techniques, no weak-topic steering, existing defaults.
            return StudyPlanSpec(
                mode = PlanMode.GENERIC_BASELINE,
                goal = goal,
                goalOverridden = input.goalOverride != null,
                daysUntilExam = days,
                weakTopicIds = emptyList(),
                techniques = emptySet(),
                reviewerDetail = input.requestedReviewerDetail ?: ReviewerDetail.STANDARD,
                difficultyMix = input.requestedDifficultyMix ?: DifficultyMix.BALANCED,
                language = input.language
            )
        }

        val weak = input.weakTopicIds
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(StudyPlanPolicy.MAX_WEAK_TOPICS)

        return StudyPlanSpec(
            mode = PlanMode.THEORY_BASED,
            goal = goal,
            goalOverridden = input.goalOverride != null,
            daysUntilExam = days,
            weakTopicIds = weak,
            techniques = techniquesFor(goal, hasWeakTopics = weak.isNotEmpty()),
            reviewerDetail = input.requestedReviewerDetail ?: defaultDetail(goal),
            difficultyMix = input.requestedDifficultyMix ?: DifficultyMix.BALANCED,
            language = input.language
        )
    }

    internal fun techniquesFor(goal: StudyGoal, hasWeakTopics: Boolean): Set<StudyTechnique> {
        val set = linkedSetOf(StudyTechnique.RETRIEVAL_PRACTICE)
        when (goal) {
            StudyGoal.EXAM_CRAM -> set += StudyTechnique.MISCONCEPTION_DISTRACTORS
            StudyGoal.QUICK_RECALL -> {
                set += StudyTechnique.INTERLEAVING
                set += StudyTechnique.MISCONCEPTION_DISTRACTORS
            }
            StudyGoal.DEEP_UNDERSTANDING -> {
                set += StudyTechnique.ADVANCE_ORGANIZER
                set += StudyTechnique.ELABORATION
                set += StudyTechnique.WORKED_EXAMPLES
                set += StudyTechnique.INTERLEAVING
            }
        }
        if (hasWeakTopics) set += StudyTechnique.SPACING_WEAK_TOPIC_PRIORITY
        return set
    }

    private fun defaultDetail(goal: StudyGoal): ReviewerDetail = when (goal) {
        StudyGoal.EXAM_CRAM -> ReviewerDetail.CONCISE
        StudyGoal.QUICK_RECALL -> ReviewerDetail.STANDARD
        StudyGoal.DEEP_UNDERSTANDING -> ReviewerDetail.DETAILED
    }
}