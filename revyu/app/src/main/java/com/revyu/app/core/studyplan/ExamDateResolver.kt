package com.revyu.app.core.studyplan

import com.revyu.app.core.calendar.CalendarEventType
import com.revyu.app.data.local.entities.CalendarEventEntity
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Finds days until the next exam from calendar rows. Handles dated school-calendar rows
 * (no subject, e.g. "Midterm Examinations") and weekly EXAM rows belonging to the subject.
 */
object ExamDateResolver {
    private val EXAM_WORDS = listOf("exam", "midterm", "finals", "long test", "quiz")

    fun daysUntilNextExam(events: List<CalendarEventEntity>, subjectId: String, today: LocalDate): Int? =
        events
            .mapNotNull { examDateFor(it, subjectId, today) }
            .map { ChronoUnit.DAYS.between(today, it).toInt() }
            .filter { it >= 0 }
            .minOrNull()

    private fun examDateFor(e: CalendarEventEntity, subjectId: String, today: LocalDate): LocalDate? {
        val forThisSubject = e.subjectId == subjectId
        val schoolWide = e.subjectId == null
        val isExamType = e.type == CalendarEventType.EXAM.name
        val titleLooksLikeExam = EXAM_WORDS.any { e.subjectName.contains(it, ignoreCase = true) }
        val date = e.eventDate
        return when {
            date != null ->
                if ((forThisSubject && (isExamType || titleLooksLikeExam)) || (schoolWide && titleLooksLikeExam)) date else null
            isExamType && forThisSubject -> nextOccurrence(today, e.dayOfWeek)
            else -> null
        }
    }

    private fun nextOccurrence(today: LocalDate, dayOfWeekValue: Int): LocalDate {
        val diff = (dayOfWeekValue - today.dayOfWeek.value + 7) % 7
        return today.plusDays(diff.toLong())
    }
}