package com.revyu.app.data.research

import com.revyu.app.core.research.AttemptRow
import com.revyu.app.core.research.OutcomeRow
import com.revyu.app.core.research.Pseudonym
import com.revyu.app.core.research.QuestionRow
import com.revyu.app.core.research.ResearchCsv
import com.revyu.app.core.research.StudySetRow
import com.revyu.app.core.studyplan.StudyPlanSpec
import com.revyu.app.data.local.dao.ExamAttemptDao
import com.revyu.app.data.local.dao.ExamOutcomeDao
import com.revyu.app.data.local.dao.QuestionDao
import com.revyu.app.data.local.dao.StudySetDao
import com.revyu.app.data.local.entities.ExamOutcomeEntity
import com.revyu.app.data.local.entities.GenerationStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

class ResearchRepository(
    private val prefs: ResearchPrefs,
    private val studySetDao: StudySetDao,
    private val questionDao: QuestionDao,
    private val attemptDao: ExamAttemptDao,
    private val outcomeDao: ExamOutcomeDao
) {
    val outcomes: Flow<List<ExamOutcomeEntity>> = outcomeDao.observeAll()

    suspend fun addOutcome(subjectId: String, examLabel: String, scorePercent: Float, daysAgo: Int) {
        val day = LocalDate.now().minusDays(daysAgo.toLong()).toEpochDay()
        outcomeDao.insert(
            ExamOutcomeEntity(
                subjectId = subjectId,
                examLabel = examLabel,
                scorePercent = scorePercent.coerceIn(0f, 100f),
                examEpochDay = day
            )
        )
    }

    suspend fun deleteOutcome(id: String) = outcomeDao.deleteById(id)

    /** Deletes the entered exam results and forgets consent, the participant id and the assignments. */
    suspend fun withdrawAndDelete() {
        outcomeDao.deleteAll()
        prefs.withdraw()
    }

    /** Writes the four CSV files into cache/research and returns them, or null when not taking part. */
    suspend fun exportFiles(cacheDir: File): List<File>? = withContext(Dispatchers.IO) {
        val participantId = prefs.participantId
        if (participantId == null || !prefs.consented.value) return@withContext null

        val code = Pseudonym.participantCode(participantId)
        fun pseudo(raw: String) = Pseudonym.of(participantId, raw)
        val zone = ZoneId.systemDefault()
        val json = Json { ignoreUnknownKeys = true }
        val consentedAt = prefs.consentedAt

        val studySets = studySetDao.getAllOnce().filter { it.generationStatus == GenerationStatus.READY }
        val setRows = studySets.map { s ->
            val plan = s.studyPlanJson?.let { runCatching { json.decodeFromString<StudyPlanSpec>(it) }.getOrNull() }
            StudySetRow(
                studySet = pseudo(s.id),
                subject = pseudo(s.subjectId),
                createdDate = s.createdAt.atZone(zone).toLocalDate(),
                afterConsent = s.createdAt.toEpochMilli() >= consentedAt,
                planMode = plan?.mode?.name ?: "NONE",
                goal = plan?.goal?.name.orEmpty(),
                goalOverridden = plan?.goalOverridden,
                daysUntilExam = plan?.daysUntilExam,
                techniques = plan?.techniques?.map { it.name }?.sorted().orEmpty(),
                weakTopicCount = plan?.weakTopicIds?.size,
                reviewerDetail = s.reviewerDetail.name,
                difficultyMix = s.difficultyMix.name,
                flashcardCount = s.flashcardCount,
                maxQuestions = s.maxQuestions
            )
        }

        val readyIds = studySets.map { it.id }.toSet()
        val questionRows = questionDao.getAllOnce().filter { it.studySetId in readyIds }.map { q ->
            QuestionRow(
                studySet = pseudo(q.studySetId),
                question = pseudo(q.id),
                topic = (q.topicTitle ?: q.topicId)?.takeIf { it.isNotBlank() }?.let { pseudo(it) },
                type = q.type.name,
                difficulty = q.difficulty,
                timesAsked = q.timesAsked,
                timesCorrect = q.timesCorrect,
                lastCorrect = q.lastCorrect
            )
        }

        val attemptRows = attemptDao.getAllSubmittedOnce().filter { it.studySetId in readyIds }.map { a ->
            AttemptRow(
                studySet = pseudo(a.studySetId),
                attempt = pseudo(a.id),
                startedDate = a.startedAt.atZone(zone).toLocalDate(),
                submittedDate = a.submittedAt?.atZone(zone)?.toLocalDate(),
                totalQuestions = a.totalQuestions,
                correctCount = a.correctCount,
                scorePercent = a.scorePercentage,
                elapsedSeconds = a.elapsedSeconds
            )
        }

        val outcomeRows = outcomeDao.getAllOnce().map { o ->
            OutcomeRow(
                subject = pseudo(o.subjectId),
                examLabel = o.examLabel,
                scorePercent = o.scorePercent,
                examDate = LocalDate.ofEpochDay(o.examEpochDay),
                planMode = prefs.armOf(o.subjectId)?.name ?: "UNASSIGNED"
            )
        }

        val dir = File(cacheDir, "research").apply { mkdirs() }
        fun write(name: String, text: String): File = File(dir, name).also { it.writeText(text) }
        listOf(
            write("study_sets.csv", ResearchCsv.studySets(code, setRows)),
            write("questions.csv", ResearchCsv.questions(code, questionRows)),
            write("attempts.csv", ResearchCsv.attempts(code, attemptRows)),
            write("exam_outcomes.csv", ResearchCsv.outcomes(code, outcomeRows))
        )
    }
}