package com.meetingalert.app.data.remote.firebase

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.functions.FirebaseFunctions
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FirebaseEmulatorConfigTest {

    @After
    fun tearDown() {
        unmockkStatic(FirebaseApp::class)
        unmockkStatic(FirebaseAuth::class)
        unmockkStatic(FirebaseFirestore::class)
        unmockkStatic(FirebaseFunctions::class)
    }

    @Test
    fun `prod flavor and release builds are hard-locked against emulator usage`() {
        assertFalse(FirebaseEmulatorConfig.shouldUseEmulator(isDebug = true, flavor = "prod", requested = true, host = "10.0.2.2"))
        assertFalse(FirebaseEmulatorConfig.shouldUseEmulator(isDebug = false, flavor = "prod", requested = true, host = "10.0.2.2"))
        assertFalse(FirebaseEmulatorConfig.shouldUseEmulator(isDebug = false, flavor = "staging", requested = true, host = "10.0.2.2"))
    }

    @Test
    fun `staging debug requires explicit opt-in and non-blank host`() {
        assertFalse(FirebaseEmulatorConfig.shouldUseEmulator(isDebug = true, flavor = "staging", requested = false, host = "10.0.2.2"))
        assertFalse(FirebaseEmulatorConfig.shouldUseEmulator(isDebug = true, flavor = "staging", requested = true, host = ""))
        assertTrue(FirebaseEmulatorConfig.shouldUseEmulator(isDebug = true, flavor = "staging", requested = true, host = "10.0.2.2"))
        assertTrue(FirebaseEmulatorConfig.shouldUseEmulator(isDebug = true, flavor = "staging", requested = true, host = "127.0.0.1"))
    }

    @Test
    fun `FirebaseAvailability does not invoke emulator when disabled in current BuildConfig`() {
        val context = mockk<Context>(relaxed = true)
        mockkStatic(FirebaseApp::class)
        every { FirebaseApp.getApps(context) } returns listOf(mockk(relaxed = true))

        val availability = FirebaseAvailability(context)
        availability.ensureEmulatorConfigured()
        assertFalse(availability.isUsingEmulator)
    }
}
