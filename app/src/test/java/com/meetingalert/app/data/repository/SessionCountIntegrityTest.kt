package com.meetingalert.app.data.repository

import android.content.Context
import com.meetingalert.app.core.common.AppResult
import com.meetingalert.app.data.local.dao.MeetingSessionDao
import com.meetingalert.app.data.local.dao.MentionEventDao
import com.meetingalert.app.data.local.dao.PendingSyncDao
import com.meetingalert.app.data.local.entity.MeetingSessionEntity
import com.meetingalert.app.data.local.entity.PendingSyncEntity
import com.meetingalert.app.data.mapper.toJsonString
import com.meetingalert.app.data.sync.SyncWorker
import com.meetingalert.app.domain.model.AlertPriority
import com.meetingalert.app.domain.model.AlertStatus
import com.meetingalert.app.domain.model.EventCategory
import com.meetingalert.app.domain.model.MeetingPlatform
import com.meetingalert.app.domain.model.MeetingSession
import com.meetingalert.app.domain.model.MentionEvent
import com.meetingalert.app.domain.model.MonitoringStatus
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.slot
import io.mockk.unmockkAll
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SessionCountIntegrityTest {

    private lateinit var context: Context
    private lateinit var sessionDao: MeetingSessionDao
    private lateinit var eventDao: MentionEventDao
    private lateinit var pendingSyncDao: PendingSyncDao

    @Before
    fun setup() {
        mockkObject(SyncWorker)
        every { SyncWorker.enqueue(any()) } returns Unit
        context = mockk(relaxed = true)
        sessionDao = mockk(relaxed = true)
        eventDao = mockk(relaxed = true)
        pendingSyncDao = mockk(relaxed = true)
    }

    @After
    fun teardown() {
        unmockkAll()
    }

    @Test
    fun `saveSession preserves merged mentionCount and syncRevision in PendingSync payload`() = runTest {
        val repo = MeetingSessionRepositoryImpl(context, sessionDao, pendingSyncDao)
        val mergedEntity = MeetingSessionEntity(
            sessionId = "sim_session_uid_1",
            userId = "uid_1",
            profileId = "p2",
            profileName = "Updated",
            meetingTitle = "Simulated Meeting Session",
            platform = MeetingPlatform.SIMULATOR.name,
            startedAtEpochMs = 100L,
            endedAtEpochMs = null,
            monitoringHealth = MonitoringStatus.EXTENSION_NOT_INSTALLED.name,
            mentionCount = 4,
            acknowledgedCount = 2,
            resolvedCount = 1,
            updatedAtEpochMs = 200L,
            syncRevision = 5L
        )
        coEvery { sessionDao.upsertPreservingCounts(any()) } returns mergedEntity
        val syncSlot = slot<PendingSyncEntity>()
        coEvery { pendingSyncDao.enqueueCoalesced(capture(syncSlot)) } returns Unit

        val result = repo.saveSession(
            MeetingSession(
                sessionId = "sim_session_uid_1",
                userId = "uid_1",
                profileId = "p2",
                profileName = "Updated",
                meetingTitle = "Simulated Meeting Session",
                platform = MeetingPlatform.SIMULATOR,
                startedAtEpochMs = 999L,
                mentionCount = 0
            )
        )

        assertTrue(result is AppResult.Success)
        assertEquals("MEETING_SESSION", syncSlot.captured.entityType)
        assertTrue(syncSlot.captured.payloadJson.contains("\"mentionCount\":4"))
        assertTrue(syncSlot.captured.payloadJson.contains("\"acknowledgedCount\":2"))
        assertTrue(syncSlot.captured.payloadJson.contains("\"resolvedCount\":1"))
        assertTrue(syncSlot.captured.payloadJson.contains("\"syncRevision\":5"))
    }

    @Test
    fun `recordEvent inserts once and syncs updated session counts`() = runTest {
        mockkStatic("com.meetingalert.app.data.mapper.MappersKt")
        val event = MentionEvent(
            eventId = "e1",
            userId = "uid_1",
            sessionId = "s1",
            profileId = "p1",
            platform = MeetingPlatform.GOOGLE_MEET,
            matchedKeyword = "Awais",
            category = EventCategory.NAME_MENTION,
            priority = AlertPriority.HIGH,
            confidenceScore = 90,
            captionContext = "Awais please present",
            status = AlertStatus.ALERTING
        )
        every { event.toJsonString() } returns "{\"eventId\":\"e1\"}"
        val repo = MentionEventRepositoryImpl(context, eventDao, sessionDao, pendingSyncDao)
        coEvery { eventDao.insertEventAndRecomputeSession(any(), any()) } returns true
        coEvery { sessionDao.getById("s1") } returns MeetingSessionEntity(
            sessionId = "s1",
            userId = "uid_1",
            profileId = "p1",
            profileName = "Uni",
            meetingTitle = "Standup",
            platform = MeetingPlatform.GOOGLE_MEET.name,
            startedAtEpochMs = 100L,
            endedAtEpochMs = null,
            monitoringHealth = MonitoringStatus.MONITORING_ACTIVE.name,
            mentionCount = 3,
            acknowledgedCount = 1,
            resolvedCount = 1,
            updatedAtEpochMs = 300L,
            syncRevision = 4L
        )

        val res = repo.recordEvent(event)

        assertTrue(res is AppResult.Success)
        coVerify(exactly = 1) { eventDao.insertEventAndRecomputeSession(any(), any()) }
        coVerify(exactly = 1) {
            pendingSyncDao.enqueueCoalesced(match { it.entityType == "MENTION_EVENT" && it.entityId == "e1" })
        }
        coVerify(exactly = 1) {
            pendingSyncDao.enqueueCoalesced(
                match {
                    it.entityType == "MEETING_SESSION" &&
                        it.entityId == "s1" &&
                        it.payloadJson.contains("\"mentionCount\":3") &&
                        it.payloadJson.contains("\"syncRevision\":4")
                }
            )
        }
    }

    @Test
    fun `duplicate recordEvent does not double-count or enqueue duplicate sync`() = runTest {
        val repo = MentionEventRepositoryImpl(context, eventDao, sessionDao, pendingSyncDao)
        coEvery { eventDao.insertEventAndRecomputeSession(any(), any()) } returns false

        val res = repo.recordEvent(
            MentionEvent(
                eventId = "dup_evt",
                userId = "uid_1",
                sessionId = "s1",
                profileId = "p1",
                platform = MeetingPlatform.SIMULATOR,
                matchedKeyword = "Awais",
                category = EventCategory.NAME_MENTION,
                priority = AlertPriority.HIGH,
                confidenceScore = 90,
                captionContext = "dup",
                status = AlertStatus.ALERTING
            )
        )

        assertTrue(res is AppResult.Success)
        coVerify(exactly = 0) { pendingSyncDao.enqueueCoalesced(any()) }
        coVerify(exactly = 0) { sessionDao.getById(any()) }
    }

    @Test
    fun `failed recordEvent returns error and does not enqueue sync`() = runTest {
        val repo = MentionEventRepositoryImpl(context, eventDao, sessionDao, pendingSyncDao)
        coEvery { eventDao.insertEventAndRecomputeSession(any(), any()) } throws IllegalStateException("FK constraint failed")

        val res = repo.recordEvent(
            MentionEvent(
                eventId = "bad_evt",
                userId = "uid_1",
                sessionId = "missing_session",
                profileId = "p1",
                platform = MeetingPlatform.SIMULATOR,
                matchedKeyword = "Awais",
                category = EventCategory.NAME_MENTION,
                priority = AlertPriority.HIGH,
                confidenceScore = 90,
                captionContext = "fail",
                status = AlertStatus.ALERTING
            )
        )

        assertTrue(res is AppResult.Error)
        coVerify(exactly = 0) { pendingSyncDao.enqueueCoalesced(any()) }
    }

    @Test
    fun `buildSessionPayload serializes counts and syncRevision accurately`() {
        val entity = MeetingSessionEntity(
            sessionId = "s_json",
            userId = "uid_1",
            profileId = "p1",
            profileName = "Client",
            meetingTitle = "Demo",
            platform = MeetingPlatform.GOOGLE_MEET.name,
            startedAtEpochMs = 10L,
            endedAtEpochMs = null,
            monitoringHealth = MonitoringStatus.MONITORING_ACTIVE.name,
            mentionCount = 5,
            acknowledgedCount = 3,
            resolvedCount = 2,
            updatedAtEpochMs = 50L,
            syncRevision = 7L
        )
        val json = buildSessionPayload(entity)
        assertTrue(json.contains("\"mentionCount\":5"))
        assertTrue(json.contains("\"acknowledgedCount\":3"))
        assertTrue(json.contains("\"resolvedCount\":2"))
        assertTrue(json.contains("\"syncRevision\":7"))
    }
}
