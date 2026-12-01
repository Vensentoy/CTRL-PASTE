package com.revyu.app.core.studyplan

import com.revyu.app.data.local.entities.CalendarEventEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class ExamDateResolverTest {
    private val today = LocalDate.of(2026, 11, 23) // a Monday

    private fun dated(title: String, date: LocalDate, subjectId: String? = null, type: String = "REMINDER") =
        CalendarEventEntity(
            subjectId = subjectId, type = type, dayOfWeek = date.dayOfWeek.value,
            startMinute = 0, endMinute = 0, subjectName = title, eventDate = date
        )

    private fun weeklyExam(subjectId: String, dayOfWeek: Int) =
        CalendarEventEntity(
            subjectId = subjectId, type = "EXAM", dayOfWeek = dayOfWeek,
            startMinute = 600, endMinute = 660, subjectName = "Exam"
        )

    @Test
    fun `school-wide exam row is used`() {
        val events = listOf(dated("Midterm Examinations", today.plusDays(5)))
        assertEquals(5, ExamDateResolver.daysUntilNextExam(events, "s1", today))
    }

    @Test
    fun `non-exam school rows and past rows are ignored`() {
        val events = listOf(
            dated("Foundation Day", today.plusDays(2)),
            dated("Midterm Examinations", today.minusDays(3))
        )
        assertNull(ExamDateResolver.daysUntilNextExam(events, "s1", today))
    }

    @Test
    fun `nearest upcoming exam wins and today counts as zero`() {
        val events = listOf(
            dated("Final Exams", today.plusDays(30)),
            dated("Quiz week", today)
        )
        assertEquals(0, ExamDateResolver.daysUntilNextExam(events, "s1", today))
    }

    @Test
    fun `weekly exam row for the subject gives next occurrence`() {
        val events = listOf(weeklyExam("s1", 3)) // Wednesday
        assertEquals(2, ExamDateResolver.daysUntilNextExam(events, "s1", today))
        assertEquals(0, ExamDateResolver.daysUntilNextExam(listOf(weeklyExam("s1", 1)), "s1", today))
    }

    @Test
    fun `another subject's exam row is ignored`() {
        assertNull(ExamDateResolver.daysUntilNextExam(listOf(weeklyExam("s2", 3)), "s1", today))
    }

    @Test
    fun `no events gives null`() {
        assertNull(ExamDateResolver.daysUntilNextExam(emptyList(), "s1", today))
    }
}