package com.revyu.app.data.repository

import com.revyu.app.core.studyplan.ExamDateResolver
import com.revyu.app.core.studyplan.WeakTopicFinder
import com.revyu.app.data.local.dao.CalendarEventDao
import com.revyu.app.data.local.dao.QuestionDao
import java.time.Clock
import java.time.LocalDate

class StudyPlanContextRepository(
    private val calendarEventDao: CalendarEventDao,
    private val questionDao: QuestionDao,
    private val clock: Clock = Clock.systemDefaultZone()
) {
    suspend fun daysUntilExam(subjectId: String): Int? =
        ExamDateResolver.daysUntilNextExam(calendarEventDao.getAll(), subjectId, LocalDate.now(clock))

    suspend fun weakTopics(subjectId: String): List<String> =
        WeakTopicFinder.find(questionDao.getForSubjectOnce(subjectId))
}