package com.revyu.app.core.studyplan

/** Builds the "Why this plan?" text from the spec itself, so it can never describe something the plan doesn't do. */
object StudyPlanExplainer {

    fun goalName(goal: StudyGoal): String = when (goal) {
        StudyGoal.QUICK_RECALL -> "quick recall"
        StudyGoal.DEEP_UNDERSTANDING -> "deep understanding"
        StudyGoal.EXAM_CRAM -> "exam cram"
    }

    fun explain(spec: StudyPlanSpec): String {
        if (spec.mode == PlanMode.GENERIC_BASELINE || spec.techniques.isEmpty()) {
            return "This is a standard study set with no special study strategy applied."
        }
        val timing = when (val days = spec.daysUntilExam) {
            null -> "No exam date was found for this subject, so Revyu is using a balanced plan."
            0 -> "Your exam is today."
            1 -> "Your exam is tomorrow."
            else -> "Your exam is in $days days."
        }
        val chosen = if (spec.goalOverridden) " You picked ${goalName(spec.goal)} as your goal." else ""
        val parts = spec.techniques.sortedBy { it.ordinal }.map { describe(it) }
        val weak = if (spec.weakTopicIds.isNotEmpty()) {
            " Topics getting extra focus: ${spec.weakTopicIds.joinToString(", ")}."
        } else ""
        return "$timing$chosen This set uses ${joinNatural(parts)}.$weak " +
                "These are common study techniques, but how well they work varies from person to person."
    }

    private fun describe(t: StudyTechnique): String = when (t) {
        StudyTechnique.RETRIEVAL_PRACTICE -> "practice that makes you recall answers"
        StudyTechnique.SPACING_WEAK_TOPIC_PRIORITY -> "extra items on topics you missed before"
        StudyTechnique.INTERLEAVING -> "mixed-up topic order"
        StudyTechnique.ELABORATION -> "short \"why\" explanations"
        StudyTechnique.WORKED_EXAMPLES -> "worked examples from your material"
        StudyTechnique.MISCONCEPTION_DISTRACTORS -> "answer choices based on common mix-ups"
        StudyTechnique.ADVANCE_ORGANIZER -> "a short overview before the details"
    }

    private fun joinNatural(parts: List<String>): String = when (parts.size) {
        0 -> ""
        1 -> parts[0]
        2 -> "${parts[0]} and ${parts[1]}"
        else -> parts.dropLast(1).joinToString(", ") + ", and " + parts.last()
    }
}