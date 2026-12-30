package com.meetingalert.app.core.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeepLinkValidatorTest {

    @Test
    fun `accepts valid simulator and Firestore event IDs`() {
        val simId = "sim_evt_550e8400-e29b-41d4-a716-446655440000"
        val firestoreId = "aB1cD2eF3gH4iJ5kL6mN"
        assertEquals(simId, DeepLinkValidator.sanitizeEventId(simId))
        assertEquals(firestoreId, DeepLinkValidator.sanitizeEventId(firestoreId))
        assertEquals(firestoreId, DeepLinkValidator.sanitizeEventId("  $firestoreId  "))
    }

    @Test
    fun `rejects null, empty, and blank IDs`() {
        assertNull(DeepLinkValidator.sanitizeEventId(null))
        assertNull(DeepLinkValidator.sanitizeEventId(""))
        assertNull(DeepLinkValidator.sanitizeEventId("   \n\t  "))
    }

    @Test
    fun `rejects oversized IDs beyond max length`() {
        val maxOk = "a".repeat(DeepLinkValidator.MAX_EVENT_ID_LENGTH)
        val tooLong = "a".repeat(DeepLinkValidator.MAX_EVENT_ID_LENGTH + 1)
        assertEquals(maxOk, DeepLinkValidator.sanitizeEventId(maxOk))
        assertNull(DeepLinkValidator.sanitizeEventId(tooLong))
    }

    @Test
    fun `rejects malformed characters and injection attempts`() {
        assertNull(DeepLinkValidator.sanitizeEventId("../secret"))
        assertNull(DeepLinkValidator.sanitizeEventId("evt/123"))
        assertNull(DeepLinkValidator.sanitizeEventId("evt?foo=bar"))
        assertNull(DeepLinkValidator.sanitizeEventId("evt id with spaces"))
        assertNull(DeepLinkValidator.sanitizeEventId("evt'; DROP TABLE mention_events;--"))
    }
}

