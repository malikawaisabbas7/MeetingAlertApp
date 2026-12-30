package com.meetingalert.app.domain.detection

import com.meetingalert.app.domain.model.AlertPriority
import com.meetingalert.app.domain.model.EventCategory
import com.meetingalert.app.domain.model.Keyword
import com.meetingalert.app.domain.model.KeywordCategory
import com.meetingalert.app.domain.model.MatchingMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DetectionEngineTest {

    @Test
    fun `TextNormalizer strips punctuation and extra whitespace`() {
        val result = TextNormalizer.normalize("  Awais,  please explain   Android!! ")
        assertEquals("awais please explain android", result)
    }

    @Test
    fun `ExactMatcher respects case sensitivity for EXACT mode`() {
        val kw = Keyword("1", "p1", "Awais", KeywordCategory.NAME, MatchingMode.EXACT, AlertPriority.HIGH)
        assertNotNull(ExactMatcher.match("Awais is presenting", kw))
        assertNull(ExactMatcher.match("awais is presenting", kw))
    }

    @Test
    fun `FuzzyMatcher detects minor ASR spelling variation`() {
        val kw = Keyword("1", "p1", "Awais", KeywordCategory.NAME, MatchingMode.FUZZY, AlertPriority.HIGH)
        val match = FuzzyMatcher.match("Hello Awias please share your update", kw)
        assertNotNull(match)
        assertTrue(match!!.matchQuality >= 78)
    }

    @Test
    fun `ContextClassifier distinguishes direct request from ordinary topic mention`() {
        val nameKw = Keyword("1", "p1", "Awais", KeywordCategory.NAME, MatchingMode.CASE_INSENSITIVE, AlertPriority.HIGH)
        val topicKw = Keyword("2", "p1", "Android", KeywordCategory.TECHNICAL_TERM, MatchingMode.CASE_INSENSITIVE, AlertPriority.MEDIUM)

        val directCategory = ContextClassifier.classify("Awais, please explain your Android application development project.", nameKw)
        val topicCategory = ContextClassifier.classify("We are using Android for the mobile client.", topicKw)

        assertEquals(EventCategory.DIRECT_REQUEST, directCategory)
        assertEquals(EventCategory.TOPIC_DISCUSSION, topicCategory)
        assertEquals(AlertPriority.CRITICAL, PriorityEvaluator.evaluate(nameKw, directCategory))
        assertEquals(AlertPriority.MEDIUM, PriorityEvaluator.evaluate(topicKw, topicCategory))
    }

    @Test
    fun `Negative past-tense context lowers topic priority and confidence`() {
        val topicKw = Keyword("2", "p1", "Android", KeywordCategory.TECHNICAL_TERM, MatchingMode.CASE_INSENSITIVE, AlertPriority.HIGH)
        val caption = "We discussed Android last week in the retrospective."
        val category = ContextClassifier.classify(caption, topicKw)
        val priority = PriorityEvaluator.evaluate(topicKw, category, caption)
        val score = ConfidenceScorer.score(MatchResult(topicKw, "Android", 100), category, caption)

        assertEquals(EventCategory.TOPIC_DISCUSSION, category)
        assertEquals(AlertPriority.LOW, priority)
        assertEquals(85, score)
    }

    @Test
    fun `DuplicateEventDetector suppresses identical caption within window and allows after expiry`() {
        val detector = DuplicateEventDetector(windowMillis = 10_000L)
        assertFalse(detector.isDuplicate("Awais", "Awais please explain", 1_000L))
        assertTrue(detector.isDuplicate("Awais", "Awais please explain", 5_000L))
        assertFalse(detector.isDuplicate("Awais", "Awais please explain", 12_000L))
    }

    @Test
    fun `CaptionDetectionEngine sorts highest priority outcomes first`() {
        val engine = CaptionDetectionEngine()
        val keywords = listOf(
            Keyword("1", "p1", "Android", KeywordCategory.TECHNICAL_TERM, MatchingMode.CASE_INSENSITIVE, AlertPriority.MEDIUM),
            Keyword("2", "p1", "Awais", KeywordCategory.NAME, MatchingMode.CASE_INSENSITIVE, AlertPriority.HIGH)
        )
        val outcomes = engine.evaluate("Awais, please explain your Android project.", keywords, nowMillis = 1_000L)
        assertEquals(2, outcomes.size)
        assertEquals("Awais", outcomes.first().keyword.value)
        assertEquals(AlertPriority.CRITICAL, outcomes.first().priority)
    }
}
