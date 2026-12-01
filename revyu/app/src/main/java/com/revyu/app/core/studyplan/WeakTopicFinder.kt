package com.revyu.app.core.studyplan

import com.revyu.app.data.local.entities.QuestionEntity

/**
 * Weak topics from past practice: lowest accuracy first. Returns topic TITLES (not outline ids)
 * because ids like "t1" are only meaningful inside one study set's outline. The spec field is
 * still called weakTopicIds; it holds these titles.
 */
object WeakTopicFinder {
    const val MIN_ATTEMPTS = 2
    const val WEAK_BELOW_ACCURACY = 0.6

    fun find(questions: List<QuestionEntity>, max: Int = StudyPlanPolicy.MAX_WEAK_TOPICS): List<String> =
        questions
            .filter { !it.topicTitle.isNullOrBlank() && it.timesAsked > 0 }
            .groupBy { it.topicTitle!!.trim() }
            .mapNotNull { (title, qs) ->
                val asked = qs.sumOf { it.timesAsked }
                if (asked < MIN_ATTEMPTS) return@mapNotNull null
                val accuracy = qs.sumOf { it.timesCorrect }.toDouble() / asked
                if (accuracy >= WEAK_BELOW_ACCURACY) null else title to accuracy
            }
            .sortedBy { it.second }
            .take(max)
            .map { it.first }
}