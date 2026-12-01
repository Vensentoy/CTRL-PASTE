package com.revyu.app.core.research

import java.time.LocalDate

data class StudySetRow(
    val studySet: String,
    val subject: String,
    val createdDate: LocalDate,
    val afterConsent: Boolean,
    val planMode: String,
    val goal: String,
    val goalOverridden: Boolean?,
    val daysUntilExam: Int?,
    val techniques: List<String>,
    val weakTopicCount: Int?,
    val reviewerDetail: String,
    val difficultyMix: String,
    val flashcardCount: Int,
    val maxQuestions: Int
)

data class QuestionRow(
    val studySet: String,
    val question: String,
    val topic: String?,
    val type: String,
    val difficulty: Int,
    val timesAsked: Int,
    val timesCorrect: Int,
    val lastCorrect: Boolean?
)

data class AttemptRow(
    val studySet: String,
    val attempt: String,
    val startedDate: LocalDate,
    val submittedDate: LocalDate?,
    val totalQuestions: Int,
    val correctCount: Int,
    val scorePercent: Float,
    val elapsedSeconds: Int
)

data class OutcomeRow(
    val subject: String,
    val examLabel: String,
    val scorePercent: Float,
    val examDate: LocalDate,
    val planMode: String
)

object ResearchCsv {
    fun field(value: Any?): String {
        val text = value?.toString().orEmpty()
        val needsQuotes = text.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        return if (needsQuotes) "\"" + text.replace("\"", "\"\"") + "\"" else text
    }

    fun line(vararg values: Any?): String = values.joinToString(",") { field(it) }

    fun studySets(participant: String, rows: List<StudySetRow>): String = buildString {
        appendLine(
            line(
                "participant", "subject", "study_set", "created_date", "after_consent", "plan_mode", "goal",
                "goal_overridden", "days_until_exam", "techniques", "weak_topic_count", "reviewer_detail",
                "difficulty_mix", "flashcard_count", "max_questions"
            )
        )
        rows.forEach { r ->
            appendLine(
                line(
                    participant, r.subject, r.studySet, r.createdDate, r.afterConsent, r.planMode, r.goal,
                    r.goalOverridden, r.daysUntilExam, r.techniques.joinToString("|"), r.weakTopicCount,
                    r.reviewerDetail, r.difficultyMix, r.flashcardCount, r.maxQuestions
                )
            )
        }
    }

    fun questions(participant: String, rows: List<QuestionRow>): String = buildString {
        appendLine(
            line(
                "participant", "study_set", "question", "topic", "type", "difficulty",
                "times_asked", "times_correct", "last_correct"
            )
        )
        rows.forEach { r ->
            appendLine(
                line(
                    participant, r.studySet, r.question, r.topic, r.type, r.difficulty,
                    r.timesAsked, r.timesCorrect, r.lastCorrect
                )
            )
        }
    }

    fun attempts(participant: String, rows: List<AttemptRow>): String = buildString {
        appendLine(
            line(
                "participant", "study_set", "attempt", "started_date", "submitted_date",
                "total_questions", "correct_count", "score_percent", "elapsed_seconds"
            )
        )
        rows.forEach { r ->
            appendLine(
                line(
                    participant, r.studySet, r.attempt, r.startedDate, r.submittedDate,
                    r.totalQuestions, r.correctCount, r.scorePercent, r.elapsedSeconds
                )
            )
        }
    }

    fun outcomes(participant: String, rows: List<OutcomeRow>): String = buildString {
        appendLine(line("participant", "subject", "exam_label", "score_percent", "exam_date", "plan_mode"))
        rows.forEach { r ->
            appendLine(line(participant, r.subject, r.examLabel, r.scorePercent, r.examDate, r.planMode))
        }
    }
}