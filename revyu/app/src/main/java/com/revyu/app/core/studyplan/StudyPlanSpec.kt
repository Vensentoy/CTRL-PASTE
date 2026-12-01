package com.revyu.app.core.studyplan

import com.revyu.app.data.local.entities.DifficultyMix
import com.revyu.app.data.local.entities.ReviewerDetail
import kotlinx.serialization.Serializable

/** What the student is mainly trying to do with this Study Set. */
enum class StudyGoal { QUICK_RECALL, DEEP_UNDERSTANDING, EXAM_CRAM }

/**
 * Study techniques the prompt templates know how to render (deliverable 3).
 * The research behind these is mixed in places; the UI and docs must keep claims modest.
 */
enum class StudyTechnique {
    RETRIEVAL_PRACTICE,
    SPACING_WEAK_TOPIC_PRIORITY,
    INTERLEAVING,
    ELABORATION,
    WORKED_EXAMPLES,
    MISCONCEPTION_DISTRACTORS,
    ADVANCE_ORGANIZER
}

/**
 * GENERIC_BASELINE reproduces today's prompts (no techniques) so the capstone study can
 * compare old vs new. THEORY_BASED applies the technique templates.
 */
enum class PlanMode { GENERIC_BASELINE, THEORY_BASED }

/**
 * Small, deterministic description of how a Study Set should be generated. Built by
 * [StudyPlanChooser], persisted with the StudySet (deliverable 2) so it can be analyzed later.
 */
@Serializable
data class StudyPlanSpec(
    val mode: PlanMode,
    val goal: StudyGoal,
    /** True when the student picked the goal instead of accepting the default. */
    val goalOverridden: Boolean,
    /** Whole days from today to the next exam for this subject, or null if unknown. */
    val daysUntilExam: Int?,
    val weakTopicIds: List<String>,
    val techniques: Set<StudyTechnique>,
    val reviewerDetail: ReviewerDetail,
    val difficultyMix: DifficultyMix,
    val language: String
)