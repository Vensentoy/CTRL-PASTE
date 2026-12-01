package com.revyu.app.core.research

import com.revyu.app.core.studyplan.PlanMode

object StudyArmAssigner {
    /** The subject's existing assignment, or the next arm in a balanced random sequence. */
    fun armFor(participantId: String, subjectId: String, existing: Map<String, PlanMode>): PlanMode =
        existing[subjectId] ?: blockArm(participantId, existing.size)

    /** Subjects are assigned in pairs: one of each arm, in a random order per participant and block. */
    fun blockArm(participantId: String, index: Int): PlanMode {
        val block = index / 2
        val theoryFirst = ("$participantId:$block".hashCode() and 1) == 0
        val firstInBlock = index % 2 == 0
        return if (theoryFirst == firstInBlock) PlanMode.THEORY_BASED else PlanMode.GENERIC_BASELINE
    }
}