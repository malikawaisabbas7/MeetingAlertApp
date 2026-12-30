package com.meetingalert.app.data.local

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.meetingalert.app.data.local.database.MeetingAlertDatabase
import com.meetingalert.app.data.local.entity.MeetingSessionEntity
import com.meetingalert.app.data.local.entity.MentionEventEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SessionCountIntegrityAndroidTest {

    private lateinit var db: MeetingAlertDatabase

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, MeetingAlertDatabase::class.java)
            .build()
    }

    @After
    fun teardown() {
        db.close()
    }

    private fun newSession(
        sessionId: String = "sim_session_u1",
        profileName: String = "Uni",
        startedAt: Long = 1000L,
        mentionCount: Int = 0
    ) = MeetingSessionEntity(
        sessionId = sessionId,
        userId = "u1",
        profileId = "p1",
        profileName = profileName,
        meetingTitle = "Simulated Meeting Session",
        platform = "SIMULATOR",
        startedAtEpochMs = startedAt,
        endedAtEpochMs = null,
        monitoringHealth = "EXTENSION_NOT_INSTALLED",
        mentionCount = mentionCount,
        acknowledgedCount = 0,
        resolvedCount = 0,
        updatedAtEpochMs = startedAt
    )

    private fun newEvent(
        eventId: String,
        sessionId: String = "sim_session_u1",
        status: String = "ALERTING",
        ackedAt: Long? = null,
        resolvedAt: Long? = null
    ) = MentionEventEntity(
        eventId = eventId,
        userId = "u1",
        sessionId = sessionId,
        profileId = "p1",
        platform = "SIMULATOR",
        matchedKeyword = "Awais",
        category = "NAME_MENTION",
        priority = "HIGH",
        confidenceScore = 90,
        captionContext = "Awais please speak",
        detectedAtEpochMs = 2000L,
        acknowledgedAtEpochMs = ackedAt,
        resolvedAtEpochMs = resolvedAt,
        snoozedUntilEpochMs = null,
        status = status,
        repetitionCount = 1,
        source = "ANDROID_SIMULATOR",
        schemaVersion = 1
    )

    @Test
    fun newAndReusedSessionPreserveCountsEventsAndStartTime() = runBlocking {
        val sessionDao = db.meetingSessionDao()
        val eventDao = db.mentionEventDao()

        // 1. New session initializes count to 0.
        val created = sessionDao.upsertPreservingCounts(newSession(startedAt = 1000L, mentionCount = 0))
        assertEquals(0, created.mentionCount)

        // 2. Record two unique events -> mentionCount = 2.
        assertTrue(eventDao.insertEventAndRecomputeSession(newEvent("e1"), 2001L))
        assertTrue(eventDao.insertEventAndRecomputeSession(newEvent("e2"), 2002L))
        assertEquals(2, sessionDao.getById("sim_session_u1")!!.mentionCount)

        // 3. Reuse existing session with default mentionCount=0 and newer startedAt -> preserved!
        val reused = sessionDao.upsertPreservingCounts(
            newSession(profileName = "Client", startedAt = 9999L, mentionCount = 0)
        )
        assertEquals(2, reused.mentionCount)
        assertEquals(1000L, reused.startedAtEpochMs)
        assertEquals("Client", reused.profileName)
        assertEquals(2, eventDao.observeBySession("sim_session_u1").first().size)
    }

    @Test
    fun duplicateEventDoesNotDoubleCount() = runBlocking {
        val sessionDao = db.meetingSessionDao()
        val eventDao = db.mentionEventDao()
        sessionDao.upsertPreservingCounts(newSession())

        assertTrue(eventDao.insertEventAndRecomputeSession(newEvent("e_dup"), 2001L))
        assertFalse(eventDao.insertEventAndRecomputeSession(newEvent("e_dup"), 2002L))

        val session = sessionDao.getById("sim_session_u1")!!
        assertEquals(1, session.mentionCount)
        assertEquals(1, eventDao.observeBySession("sim_session_u1").first().size)
    }

    @Test
    fun concurrentEventInsertsProduceExactCountAndMatchEvents() = runBlocking {
        val sessionDao = db.meetingSessionDao()
        val eventDao = db.mentionEventDao()
        sessionDao.upsertPreservingCounts(newSession(sessionId = "s_conc"))

        val total = 10
        val results = (1..total).map { i ->
            async(Dispatchers.IO) {
                eventDao.insertEventAndRecomputeSession(
                    newEvent(eventId = "conc_$i", sessionId = "s_conc"),
                    now = 3000L + i
                )
            }
        }.awaitAll()

        assertTrue(results.all { it })
        val session = sessionDao.getById("s_conc")!!
        val events = eventDao.observeBySession("s_conc").first()
        assertEquals(total, events.size)
        assertEquals(total, session.mentionCount)
    }

    @Test
    fun statusUpdatesAndFailedForeignKeyInsertMaintainExactCounts() = runBlocking {
        val sessionDao = db.meetingSessionDao()
        val eventDao = db.mentionEventDao()
        sessionDao.upsertPreservingCounts(newSession(sessionId = "s_status"))

        assertTrue(eventDao.insertEventAndRecomputeSession(newEvent("st1", sessionId = "s_status"), 10L))
        assertTrue(eventDao.insertEventAndRecomputeSession(newEvent("st2", sessionId = "s_status"), 20L))

        // Ack st1 and resolve st2 atomically
        eventDao.upsertEventAndRecomputeSession(
            newEvent("st1", sessionId = "s_status", status = "ACKNOWLEDGED", ackedAt = 30L),
            30L
        )
        eventDao.upsertEventAndRecomputeSession(
            newEvent("st2", sessionId = "s_status", status = "RESOLVED", resolvedAt = 40L),
            40L
        )

        val updated = sessionDao.getById("s_status")!!
        assertEquals(2, updated.mentionCount)
        assertEquals(1, updated.acknowledgedCount)
        assertEquals(1, updated.resolvedCount)
        // Unresolved filter invariant: mentionCount > resolvedCount (2 > 1)
        assertTrue(updated.mentionCount > updated.resolvedCount)

        // Failed insert (non-existent sessionId FK violation) must not alter s_status counts
        var threw = false
        try {
            eventDao.insertEventAndRecomputeSession(newEvent("bad_fk", sessionId = "does_not_exist"), 50L)
        } catch (_: SQLiteConstraintException) {
            threw = true
        }
        assertTrue(threw)
        assertEquals(2, sessionDao.getById("s_status")!!.mentionCount)
    }
}
