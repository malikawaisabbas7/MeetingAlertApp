package com.meetingalert.app.domain.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertLifecycleTest {

    @Test
    fun `terminal states do not require repetition`() {
        assertTrue(AlertStatus.RESOLVED.isTerminal)
        assertTrue(AlertStatus.DISMISSED.isTerminal)
        assertTrue(AlertStatus.EXPIRED.isTerminal)
        assertFalse(AlertStatus.RESOLVED.requiresRepetition)
        assertFalse(AlertStatus.ACKNOWLEDGED.requiresRepetition)
        assertTrue(AlertStatus.ALERTING.requiresRepetition)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `MentionEvent rejects confidenceScore above 100`() {
        MentionEvent(
            eventId = "e1",
            userId = "u1",
            sessionId = "s1",
            profileId = "p1",
            matchedKeyword = "Awais",
            confidenceScore = 105
        )
    }
}
