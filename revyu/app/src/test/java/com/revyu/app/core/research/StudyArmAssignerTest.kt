package com.revyu.app.core.research

import com.revyu.app.core.studyplan.PlanMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StudyArmAssignerTest {
    @Test
    fun `each block of two subjects has one of each arm`() {
        listOf("a", "b", "c", "d").forEach { p ->
            (0 until 8 step 2).forEach { i ->
                val pair = setOf(StudyArmAssigner.blockArm(p, i), StudyArmAssigner.blockArm(p, i + 1))
                assertEquals(2, pair.size)
            }
        }
    }

    @Test
    fun `an existing assignment is kept`() {
        val existing = mapOf("s1" to PlanMode.GENERIC_BASELINE)
        assertEquals(PlanMode.GENERIC_BASELINE, StudyArmAssigner.armFor("p", "s1", existing))
    }

    @Test
    fun `same inputs always give the same arm`() {
        assertEquals(StudyArmAssigner.blockArm("p9", 3), StudyArmAssigner.blockArm("p9", 3))
    }

    @Test
    fun `nine subjects are balanced within one`() {
        val existing = mutableMapOf<String, PlanMode>()
        (1..9).forEach { n -> existing["s$n"] = StudyArmAssigner.armFor("participant-x", "s$n", existing) }
        val theory = existing.values.count { it == PlanMode.THEORY_BASED }
        assertTrue(theory in 4..5)
    }

    @Test
    fun `both orders occur across participants`() {
        val firsts = (1..40).map { StudyArmAssigner.blockArm("p$it", 0) }.toSet()
        assertEquals(2, firsts.size)
    }
}