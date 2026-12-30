package com.meetingalert.app.presentation.auth

import com.meetingalert.app.core.common.AppResult
import com.meetingalert.app.domain.model.UserAccount
import com.meetingalert.app.domain.model.UserProfile
import com.meetingalert.app.domain.repository.AuthRepository
import com.meetingalert.app.domain.repository.UserProfileRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val authRepository = mockk<AuthRepository>(relaxed = true)
    private val userProfileRepository = mockk<UserProfileRepository>(relaxed = true)

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        every { authRepository.isFirebaseConfigured } returns true
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel() = AuthViewModel(
        authRepository = authRepository,
        userProfileRepository = userProfileRepository
    )

    @Test
    fun passwordVisibilityToggle_preservesEnteredPassword() {
        val vm = createViewModel()
        vm.onPasswordChange("MySecret#123")
        assertFalse(vm.uiState.value.isPasswordVisible)

        vm.togglePasswordVisibility()
        assertTrue(vm.uiState.value.isPasswordVisible)
        assertEquals("MySecret#123", vm.uiState.value.password)

        vm.togglePasswordVisibility()
        assertFalse(vm.uiState.value.isPasswordVisible)
        assertEquals("MySecret#123", vm.uiState.value.password)
    }

    @Test
    fun signIn_invalidInput_showsFieldErrorsWithoutCallingRepository() = runTest {
        val vm = createViewModel()
        vm.onEmailChange("not-an-email")
        vm.onPasswordChange("123")

        var authenticated = false
        vm.signIn { authenticated = true }
        advanceUntilIdle()

        assertFalse(authenticated)
        assertNotNull(vm.uiState.value.emailError)
        assertNotNull(vm.uiState.value.passwordError)
        coVerify(exactly = 0) { authRepository.signInWithEmail(any(), any()) }
    }

    @Test
    fun signIn_success_trimsEmailAndClearsPassword() = runTest {
        val vm = createViewModel()
        coEvery { authRepository.signInWithEmail("awais@example.com", "secret123") } returns
            AppResult.Success(UserAccount("uid_123", "awais@example.com"))

        vm.onEmailChange("  awais@example.com  ")
        vm.onPasswordChange("secret123")
        var authenticated = false
        vm.signIn { authenticated = true }
        advanceUntilIdle()

        assertTrue(authenticated)
        assertEquals("", vm.uiState.value.password)
        assertFalse(vm.uiState.value.isPasswordVisible)
        assertNull(vm.uiState.value.errorMessage)
    }

    @Test
    fun signIn_failure_keepsPasswordAndShowsMappedError() = runTest {
        val vm = createViewModel()
        coEvery { authRepository.signInWithEmail("awais@example.com", "wrongpass") } returns
            AppResult.Error("Incorrect email or password. Please check your details and try again.")

        vm.onEmailChange("awais@example.com")
        vm.onPasswordChange("wrongpass")
        var authenticated = false
        vm.signIn { authenticated = true }
        advanceUntilIdle()

        assertFalse(authenticated)
        assertEquals(
            "Incorrect email or password. Please check your details and try again.",
            vm.uiState.value.errorMessage
        )
    }

    @Test
    fun register_validatesFullNameEmailAndPassword() = runTest {
        val vm = createViewModel()
        vm.onFullNameChange(" ")
        vm.onEmailChange("bad")
        vm.onPasswordChange("12")

        var authenticated = false
        vm.register { authenticated = true }
        advanceUntilIdle()

        assertFalse(authenticated)
        assertNotNull(vm.uiState.value.fullNameError)
        assertNotNull(vm.uiState.value.emailError)
        assertNotNull(vm.uiState.value.passwordError)
        coVerify(exactly = 0) { authRepository.registerWithEmail(any(), any()) }
    }

    @Test
    fun register_success_setsDisplayNameAndSavesProfileWithFirebaseUid() = runTest {
        val vm = createViewModel()
        val createdUser = UserAccount("firebase_uid_42", "awais@example.com")
        val profileSlot = slot<UserProfile>()

        coEvery { authRepository.registerWithEmail("awais@example.com", "secret123") } returns
            AppResult.Success(createdUser)
        coEvery { authRepository.updateDisplayName("Awais Abbas") } returns AppResult.Success(Unit)
        coEvery { userProfileRepository.saveUserProfile(capture(profileSlot)) } returns AppResult.Success(Unit)

        vm.onFullNameChange("  Awais Abbas  ")
        vm.onEmailChange("  awais@example.com  ")
        vm.onPasswordChange("secret123")
        var authenticated = false
        vm.register { authenticated = true }
        advanceUntilIdle()

        assertTrue(authenticated)
        assertEquals("firebase_uid_42", profileSlot.captured.userId)
        assertEquals("Awais Abbas", profileSlot.captured.fullName)
        assertEquals("awais@example.com", profileSlot.captured.email)
        assertEquals("", vm.uiState.value.password)
        assertFalse(vm.uiState.value.needsProfileRetry)
        coVerify(exactly = 1) { authRepository.updateDisplayName("Awais Abbas") }
        coVerify(exactly = 1) { userProfileRepository.saveUserProfile(any()) }
    }

    @Test
    fun register_profileSaveFailure_entersRetryStateWithoutRecreatingOrDeletingAccount() = runTest {
        val vm = createViewModel()
        val createdUser = UserAccount("firebase_uid_99", "awais@example.com")

        coEvery { authRepository.registerWithEmail("awais@example.com", "secret123") } returns
            AppResult.Success(createdUser)
        coEvery { authRepository.updateDisplayName("Awais Abbas") } returns AppResult.Success(Unit)
        coEvery { userProfileRepository.saveUserProfile(any()) } returnsMany listOf(
            AppResult.Error("Temporary Firestore outage"),
            AppResult.Success(Unit)
        )

        vm.onFullNameChange("Awais Abbas")
        vm.onEmailChange("awais@example.com")
        vm.onPasswordChange("secret123")
        var authenticated = false
        vm.register { authenticated = true }
        advanceUntilIdle()

        assertFalse(authenticated)
        assertTrue(vm.uiState.value.needsProfileRetry)
        assertEquals("firebase_uid_99", vm.uiState.value.pendingProfileSetupUser?.userId)
        assertNotNull(vm.uiState.value.errorMessage)
        coVerify(exactly = 0) { authRepository.deleteAccount() }

        // Retry setup: must NOT call registerWithEmail a second time
        vm.register { authenticated = true }
        advanceUntilIdle()

        assertTrue(authenticated)
        assertFalse(vm.uiState.value.needsProfileRetry)
        assertEquals("", vm.uiState.value.password)
        coVerify(exactly = 1) { authRepository.registerWithEmail(any(), any()) }
        coVerify(exactly = 2) { userProfileRepository.saveUserProfile(match { it.userId == "firebase_uid_99" }) }
    }

    @Test
    fun forgotPassword_success_showsAntiEnumerationConfirmation() = runTest {
        val vm = createViewModel()
        coEvery { authRepository.sendPasswordReset("unknown@example.com") } returns AppResult.Success(Unit)

        vm.onEmailChange("  unknown@example.com  ")
        vm.sendPasswordReset()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isResetSent)
        assertEquals(AuthValidators.PASSWORD_RESET_CONFIRMATION, vm.uiState.value.infoMessage)
        assertNull(vm.uiState.value.errorMessage)
        coVerify(exactly = 1) { authRepository.sendPasswordReset("unknown@example.com") }
    }

    @Test
    fun forgotPassword_invalidEmail_doesNotCallRepository() = runTest {
        val vm = createViewModel()
        vm.onEmailChange("invalid")
        vm.sendPasswordReset()
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isResetSent)
        assertNotNull(vm.uiState.value.emailError)
        coVerify(exactly = 0) { authRepository.sendPasswordReset(any()) }
    }

    @Test
    fun forgotPassword_existingAndUnknownEmails_showIdenticalConfirmation() = runTest {
        coEvery { authRepository.sendPasswordReset("existing@example.com") } returns AppResult.Success(Unit)
        coEvery { authRepository.sendPasswordReset("unknown@example.com") } returns AppResult.Success(Unit)

        val vmExisting = createViewModel()
        vmExisting.onEmailChange("existing@example.com")
        vmExisting.sendPasswordReset()
        advanceUntilIdle()

        val vmUnknown = createViewModel()
        vmUnknown.onEmailChange("unknown@example.com")
        vmUnknown.sendPasswordReset()
        advanceUntilIdle()

        assertTrue(vmExisting.uiState.value.isResetSent)
        assertTrue(vmUnknown.uiState.value.isResetSent)
        assertEquals(vmExisting.uiState.value.infoMessage, vmUnknown.uiState.value.infoMessage)
        assertEquals(AuthValidators.PASSWORD_RESET_CONFIRMATION, vmExisting.uiState.value.infoMessage)
    }

    @Test
    fun forgotPassword_networkFailure_showsErrorMessage() = runTest {
        val vm = createViewModel()
        coEvery { authRepository.sendPasswordReset("awais@example.com") } returns
            AppResult.Error("Network unavailable. Please check your internet connection and try again.")

        vm.onEmailChange("awais@example.com")
        vm.sendPasswordReset()
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isResetSent)
        assertEquals(
            "Network unavailable. Please check your internet connection and try again.",
            vm.uiState.value.errorMessage
        )
    }
}
