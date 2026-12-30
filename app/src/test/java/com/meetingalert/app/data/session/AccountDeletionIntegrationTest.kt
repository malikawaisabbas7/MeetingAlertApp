package com.meetingalert.app.data.session

import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.HttpsCallableReference
import com.google.firebase.functions.HttpsCallableResult
import com.meetingalert.app.core.common.AppResult
import com.meetingalert.app.data.local.dao.UserProfileDao
import com.meetingalert.app.data.local.datastore.UserPreferencesDataStore
import com.meetingalert.app.data.remote.firebase.FirebaseAvailability
import com.meetingalert.app.data.repository.AuthRepositoryImpl
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AccountDeletionIntegrationTest {

    @Test
    fun `deleteAccount invokes deleteUserAccountData callable and preserves local data if cloud call fails`() = runTest {
        val availability = mockk<FirebaseAvailability>()
        val auth = mockk<FirebaseAuth>(relaxed = true)
        val user = mockk<FirebaseUser>()
        val functions = mockk<FirebaseFunctions>()
        val callable = mockk<HttpsCallableReference>()
        val prefs = mockk<UserPreferencesDataStore>(relaxed = true)
        val profileDao = mockk<UserProfileDao>(relaxed = true)

        every { availability.authOrNull() } returns auth
        every { availability.functionsOrNull() } returns functions
        every { auth.currentUser } returns user
        every { user.uid } returns "uid_test"
        every { functions.getHttpsCallable("deleteUserAccountData") } returns callable
        every { callable.call() } returns Tasks.forException(RuntimeException("Functions unavailable"))

        val repo = AuthRepositoryImpl(availability, prefs, profileDao)
        val failResult = repo.deleteAccount()

        assertTrue(failResult is AppResult.Error)
        coVerify(exactly = 0) { profileDao.deleteByUserId(any()) }
        verify(exactly = 0) { auth.signOut() }

        // Now succeed
        val okResultObj = mockk<HttpsCallableResult>()
        every { callable.call() } returns Tasks.forResult(okResultObj)
        val okResult = repo.deleteAccount()

        assertTrue(okResult is AppResult.Success)
        verify(exactly = 1) { auth.signOut() }
        coVerify(exactly = 1) { profileDao.deleteByUserId("uid_test") }
    }

    @Test
    fun `deleteAccount treats already-deleted server user as idempotent success`() = runTest {
        val availability = mockk<FirebaseAvailability>()
        val auth = mockk<FirebaseAuth>(relaxed = true)
        val user = mockk<FirebaseUser>()
        val functions = mockk<FirebaseFunctions>()
        val callable = mockk<HttpsCallableReference>()
        val prefs = mockk<UserPreferencesDataStore>(relaxed = true)
        val profileDao = mockk<UserProfileDao>(relaxed = true)

        every { availability.authOrNull() } returns auth
        every { availability.functionsOrNull() } returns functions
        every { auth.currentUser } returns user
        every { user.uid } returns "uid_test"
        every { functions.getHttpsCallable("deleteUserAccountData") } returns callable
        every { callable.call() } returns Tasks.forException(
            FirebaseAuthInvalidUserException("ERROR_USER_NOT_FOUND", "User already deleted")
        )

        val repo = AuthRepositoryImpl(availability, prefs, profileDao)
        val result = repo.deleteAccount()

        assertTrue(result is AppResult.Success)
        verify(exactly = 1) { auth.signOut() }
        coVerify(exactly = 1) { profileDao.deleteByUserId("uid_test") }
    }
}

