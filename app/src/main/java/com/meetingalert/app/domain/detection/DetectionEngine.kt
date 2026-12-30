package com.meetingalert.app.domain.detection

import com.meetingalert.app.domain.model.AlertPriority
import com.meetingalert.app.domain.model.EventCategory
import com.meetingalert.app.domain.model.Keyword
import com.meetingalert.app.domain.model.KeywordCategory
import com.meetingalert.app.domain.model.MatchingMode
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/**
 * Normalizes caption text and keywords consistently so rules can be ported 1:1 to TypeScript.
 */
object TextNormalizer {
    private val multiSpaceRegex = Regex("\\s+")
    private val punctuationRegex = Regex("[^\\p{L}\\p{N}\\s]")

    fun normalize(input: String, preserveCase: Boolean = false): String {
        val trimmed = input.trim()
        val cased = if (preserveCase) trimmed else trimmed.lowercase(Locale.ROOT)
        val noPunct = punctuationRegex.replace(cased, " ")
        return multiSpaceRegex.replace(noPunct, " ").trim()
    }

    fun tokenize(input: String): List<String> {
        val normalized = normalize(input)
        return if (normalized.isEmpty()) emptyList() else normalized.split(" ")
    }
}

data class MatchResult(
    val keyword: Keyword,
    val matchedText: String,
    val matchQuality: Int // 0..100
)

object ExactMatcher {
    fun match(caption: String, keyword: Keyword): MatchResult? {
        val query = keyword.value.trim()
        if (query.isEmpty()) return null
        val ignoreCase = keyword.matchingMode == MatchingMode.CASE_INSENSITIVE ||
            keyword.matchingMode == MatchingMode.PHRASE

        val regex = if (keyword.matchingMode == MatchingMode.PHRASE) {
            Regex("\\b${Regex.escape(query)}\\b", if (ignoreCase) setOf(RegexOption.IGNORE_CASE) else emptySet())
        } else {
            Regex("(?<!\\w)${Regex.escape(query)}(?!\\w)", if (ignoreCase) setOf(RegexOption.IGNORE_CASE) else emptySet())
        }

        val found = regex.find(caption) ?: return null
        return MatchResult(
            keyword = keyword,
            matchedText = found.value,
            matchQuality = 100
        )
    }
}

object FuzzyMatcher {
    private const val MIN_FUZZY_SIMILARITY = 78

    fun match(caption: String, keyword: Keyword): MatchResult? {
        val normalizedKeyword = TextNormalizer.normalize(keyword.value)
        if (normalizedKeyword.isEmpty()) return null

        val tokens = TextNormalizer.tokenize(caption)
        if (tokens.isEmpty()) return null

        val keywordTokenCount = normalizedKeyword.split(" ").size
        var bestScore = 0
        var bestSlice = ""

        for (i in 0..max(0, tokens.size - keywordTokenCount)) {
            val end = min(tokens.size, i + keywordTokenCount)
            val candidate = tokens.subList(i, end).joinToString(" ")
            val similarity = similarityPercent(normalizedKeyword, candidate)
            if (similarity > bestScore) {
                bestScore = similarity
                bestSlice = candidate
            }
        }

        return if (bestScore >= MIN_FUZZY_SIMILARITY) {
            MatchResult(keyword = keyword, matchedText = bestSlice, matchQuality = bestScore)
        } else {
            null
        }
    }

    fun similarityPercent(a: String, b: String): Int {
        if (a == b) return 100
        val maxLen = max(a.length, b.length)
        if (maxLen == 0) return 100
        val dist = levenshtein(a, b)
        return (((maxLen - dist).toDouble() / maxLen) * 100).toInt().coerceIn(0, 100)
    }

    private fun levenshtein(a: String, b: String): Int {
        // Damerau-Levenshtein (optimal string alignment) so adjacent ASR transpositions
        // such as "awais" <-> "awias" count as 1 edit instead of 2.
        val lenA = a.length
        val lenB = b.length
        val dp = Array(lenA + 1) { IntArray(lenB + 1) }
        for (i in 0..lenA) dp[i][0] = i
        for (j in 0..lenB) dp[0][j] = j

        for (i in 1..lenA) {
            for (j in 1..lenB) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                var best = min(
                    dp[i - 1][j] + 1,
                    min(dp[i][j - 1] + 1, dp[i - 1][j - 1] + cost)
                )
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    best = min(best, dp[i - 2][j - 2] + 1)
                }
                dp[i][j] = best
            }
        }
        return dp[lenA][lenB]
    }
}

object ContextClassifier {
    private val directRequestCues = listOf(
        "please explain",
        "can you",
        "could you",
        "would you",
        "your turn",
        "present",
        "share your",
        "tell us",
        "what do you think",
        "any update",
        "status update",
        "are you there",
        "over to you",
        "unmute"
    )

    private val taskAssignmentCues = listOf(
        "assigned to",
        "responsible for",
        "take care of",
        "follow up",
        "action item",
        "will handle"
    )

    private val negativePastContextCues = listOf(
        "last week",
        "yesterday",
        "previously",
        "last semester",
        "used to"
    )

    fun isNegativePastContext(caption: String): Boolean {
        val normalized = TextNormalizer.normalize(caption)
        return negativePastContextCues.any { normalized.contains(it) }
    }

    fun classify(caption: String, keyword: Keyword): EventCategory {
        val normalized = TextNormalizer.normalize(caption)
        val hasDirectCue = directRequestCues.any { normalized.contains(it) } || caption.trim().endsWith("?")
        if (hasDirectCue && (keyword.category == KeywordCategory.NAME ||
                keyword.category == KeywordCategory.ALIAS ||
                keyword.category == KeywordCategory.IDENTIFIER)
        ) {
            return EventCategory.DIRECT_REQUEST
        }
        if (taskAssignmentCues.any { normalized.contains(it) }) {
            return EventCategory.TASK_ASSIGNMENT
        }
        return when (keyword.category) {
            KeywordCategory.NAME, KeywordCategory.ALIAS -> EventCategory.NAME_MENTION
            KeywordCategory.IDENTIFIER -> EventCategory.IDENTIFIER_MENTION
            KeywordCategory.TOPIC, KeywordCategory.PROJECT, KeywordCategory.TECHNICAL_TERM ->
                EventCategory.TOPIC_DISCUSSION
            KeywordCategory.PHRASE, KeywordCategory.CUSTOM ->
                if (hasDirectCue) EventCategory.DIRECT_REQUEST else EventCategory.GENERAL_MENTION
        }
    }
}

/**
 * Computes rule-based match confidence (0..100), intentionally distinct from alert priority/urgency.
 */
object ConfidenceScorer {
    fun score(match: MatchResult, category: EventCategory, caption: String = ""): Int {
        val categoryBonus = when (category) {
            EventCategory.DIRECT_REQUEST -> 5
            EventCategory.IDENTIFIER_MENTION -> 5
            EventCategory.NAME_MENTION -> 2
            else -> 0
        }
        val negativePenalty = if (category == EventCategory.TOPIC_DISCUSSION && ContextClassifier.isNegativePastContext(caption)) {
            15
        } else {
            0
        }
        return (match.matchQuality + categoryBonus - negativePenalty).coerceIn(0, 100)
    }
}

/**
 * Evaluates urgency independently from match confidence.
 */
object PriorityEvaluator {
    fun evaluate(keyword: Keyword, category: EventCategory, caption: String = ""): AlertPriority {
        if (category == EventCategory.TOPIC_DISCUSSION && ContextClassifier.isNegativePastContext(caption)) {
            return AlertPriority.LOW
        }
        return when (category) {
            EventCategory.DIRECT_REQUEST -> AlertPriority.CRITICAL
            EventCategory.TASK_ASSIGNMENT ->
                if (keyword.priority.level >= AlertPriority.HIGH.level) keyword.priority else AlertPriority.HIGH
            EventCategory.IDENTIFIER_MENTION ->
                if (keyword.priority.level >= AlertPriority.HIGH.level) keyword.priority else AlertPriority.HIGH
            else -> keyword.priority
        }
    }
}

class DuplicateEventDetector(
    private val windowMillis: Long = 15_000L
) {
    private val recentSignatures = mutableMapOf<String, Long>()

    fun isDuplicate(keyword: String, caption: String, nowMillis: Long): Boolean {
        purgeExpired(nowMillis)
        val signature = "${TextNormalizer.normalize(keyword)}::${TextNormalizer.normalize(caption)}"
        val lastSeen = recentSignatures[signature]
        if (lastSeen != null && (nowMillis - lastSeen) < windowMillis) {
            return true
        }
        recentSignatures[signature] = nowMillis
        return false
    }

    private fun purgeExpired(nowMillis: Long) {
        val iterator = recentSignatures.entries.iterator()
        while (iterator.hasNext()) {
            if (nowMillis - iterator.next().value >= windowMillis) {
                iterator.remove()
            }
        }
    }
}

data class DetectionOutcome(
    val keyword: Keyword,
    val category: EventCategory,
    val priority: AlertPriority,
    val confidenceScore: Int,
    val matchedText: String
)

class CaptionDetectionEngine(
    private val duplicateDetector: DuplicateEventDetector = DuplicateEventDetector()
) {
    fun evaluate(
        caption: String,
        keywords: List<Keyword>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<DetectionOutcome> {
        if (caption.isBlank()) return emptyList()

        return keywords
            .filter { it.isEnabled && it.value.isNotBlank() }
            .mapNotNull { keyword ->
                val match = when (keyword.matchingMode) {
                    MatchingMode.EXACT,
                    MatchingMode.CASE_INSENSITIVE,
                    MatchingMode.PHRASE -> ExactMatcher.match(caption, keyword)
                    MatchingMode.FUZZY -> ExactMatcher.match(caption, keyword)
                        ?: FuzzyMatcher.match(caption, keyword)
                } ?: return@mapNotNull null

                if (duplicateDetector.isDuplicate(keyword.value, caption, nowMillis)) {
                    return@mapNotNull null
                }

                val category = ContextClassifier.classify(caption, keyword)
                val confidence = ConfidenceScorer.score(match, category, caption)
                val priority = PriorityEvaluator.evaluate(keyword, category, caption)
                DetectionOutcome(
                    keyword = keyword,
                    category = category,
                    priority = priority,
                    confidenceScore = confidence,
                    matchedText = match.matchedText
                )
            }
            .sortedByDescending { it.priority.level }
    }
}
