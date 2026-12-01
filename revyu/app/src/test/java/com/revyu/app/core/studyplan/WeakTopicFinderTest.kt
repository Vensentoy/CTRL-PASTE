package com.revyu.app.core.studyplan

import com.revyu.app.data.local.entities.QuestionEntity
import com.revyu.app.data.local.entities.QuestionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WeakTopicFinderTest {
    private fun q(topic: String?, asked: Int, correct: Int) = QuestionEntity(
        studySetId = "set", type = QuestionType.SINGLE_CHOICE, prompt = "p",
        options = emptyList(), correctAnswers = emptyList(), orderIndex = 0,
        topicTitle = topic, timesAsked = asked, timesCorrect = correct
    )

    @Test
    fun `lowest accuracy first and strong topics excluded`() {
        val result = WeakTopicFinder.find(
            listOf(q("Strong", 5, 5), q("Weak", 4, 1), q("Medium", 4, 2))
        )
        assertEquals(listOf("Weak", "Medium"), result)
    }

    @Test
    fun `topics with too few attempts or no title are ignored`() {
        val result = WeakTopicFinder.find(listOf(q("Once", 1, 0), q(null, 5, 0), q("  ", 5, 0)))
        assertTrue(result.isEmpty())
    }

    @Test
    fun `attempts are pooled across questions of the same topic and the list is capped`() {
        val pooled = WeakTopicFinder.find(listOf(q("A", 1, 0), q("A", 1, 0)))
        assertEquals(listOf("A"), pooled)
        val many = (1..8).map { q("T$it", 4, 0) }
        assertEquals(StudyPlanPolicy.MAX_WEAK_TOPICS, WeakTopicFinder.find(many).size)
    }
}