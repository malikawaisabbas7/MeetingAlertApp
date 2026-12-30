package com.meetingalert.app.presentation.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meetingalert.app.BuildConfig
import com.meetingalert.app.core.common.AppResult
import com.meetingalert.app.domain.model.UserAccount
import com.meetingalert.app.domain.model.UserProfile
import com.meetingalert.app.domain.repository.AuthRepository
import com.meetingalert.app.domain.repository.UserProfileRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

object AuthValidators {
    private val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
    const val MIN_NAME_LENGTH = 2
    const val MAX_NAME_LENGTH = 80
    const val MIN_PASSWORD_LENGTH = 6

    const val PASSWORD_RESET_CONFIRMATION =
        "If an account exists for this email address, password reset instructions will be sent shortly. Please check your inbox and spam folder."

    fun validateEmail(raw: String): String? {
        val email = raw.trim()
        return when {
            email.isEmpty() -> "Email address is required."
            !EMAIL_REGEX.matches(email) -> "Please enter a valid email address."
            else -> null
        }
    }

    fun validateFullName(raw: String): String? {
        val name = raw.trim()
        return when {
            name.isEmpty() -> "Full name is required."
            name.length < MIN_NAME_LENGTH -> "Name must be at least $MIN_NAME_LENGTH characters."
            name.length > MAX_NAME_LENGTH -> "Name must be $MAX_NAME_LENGTH characters or fewer."
            else -> null
        }
    }

    fun validatePassword(raw: String): String? = when {
        raw.isEmpty() -> "Password is required."
        raw.length < MIN_PASSWORD_LENGTH -> "Password must be at least $MIN_PASSWORD_LENGTH characters."
        else -> null
    }
}

data class AuthUiState(
    val fullName: String = "",
    val email: String = "",
    val password: String = "",
    val isPasswordVisible: Boolean = false,
    val fullNameError: String? = null,
    val emailError: String? = null,
    val passwordError: String? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val infoMessage: String? = null,
    val isResetSent: Boolean = false,
    val pendingProfileSetupUser: UserAccount? = null,
    val isFirebaseConfigured: Boolean = false
) {
    val needsProfileRetry: Boolean get() = pendingProfileSetupUser != null
}

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val userProfileRepository: UserProfileRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        AuthUiState(isFirebaseConfigured = authRepository.isFirebaseConfigured)
    )
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    fun onFullNameChange(value: String) = _uiState.update {
        it.copy(fullName = value, fullNameError = null, errorMessage = null)
    }

    fun onEmailChange(value: String) = _uiState.update {
        it.copy(email = value, emailError = null, errorMessage = null, isResetSent = false, infoMessage = null)
    }

    fun onPasswordChange(value: String) = _uiState.update {
        it.copy(password = value, passwordError = null, errorMessage = null)
    }

    fun togglePasswordVisibility() = _uiState.update {
        it.copy(isPasswordVisible = !it.isPasswordVisible)
    }

    fun clearMessages() = _uiState.update {
        it.copy(errorMessage = null, infoMessage = null)
    }

    fun signIn(onAuthenticated: () -> Unit) {
        val state = _uiState.value
        if (state.isLoading) return

        val emailError = AuthValidators.validateEmail(state.email)
        val passwordError = AuthValidators.validatePassword(state.password)
        if (emailError != null || passwordError != null) {
            _uiState.update {
                it.copy(emailError = emailError, passwordError = passwordError, errorMessage = null)
            }
            return
        }

        val cleanEmail = state.email.trim()
        val password = state.password
        viewModelScope.launch {
            _uiState.update {
                it.copy(isLoading = true, emailError = null, passwordError = null, errorMessage = null, infoMessage = null)
            }
            when (val result = authRepository.signInWithEmail(cleanEmail, password)) {
                is AppResult.Success -> {
                    _uiState.update { it.copy(isLoading = false, password = "", isPasswordVisible = false) }
                    onAuthenticated()
                }
                is AppResult.Error -> {
                    _uiState.update { it.copy(isLoading = false, errorMessage = result.message) }
                }
            }
        }
    }

    fun register(onAuthenticated: () -> Unit) {
        val state = _uiState.value
        if (state.isLoading) return

        val cleanName = state.fullName.trim()
        val nameError = AuthValidators.validateFullName(cleanName)
        val existingPendingUser = state.pendingProfileSetupUser

        if (existingPendingUser != null) {
            if (nameError != null) {
                _uiState.update { it.copy(fullNameError = nameError, errorMessage = null) }
                return
            }
            viewModelScope.launch {
                _uiState.update { it.copy(isLoading = true, fullNameError = null, errorMessage = null) }
                completeProfileSetup(existingPendingUser, cleanName, onAuthenticated)
            }
            return
        }

        val emailError = AuthValidators.validateEmail(state.email)
        val passwordError = AuthValidators.validatePassword(state.password)
        if (nameError != null || emailError != null || passwordError != null) {
            _uiState.update {
                it.copy(
                    fullNameError = nameError,
                    emailError = emailError,
                    passwordError = passwordError,
                    errorMessage = null
                )
            }
            return
        }

        val cleanEmail = state.email.trim()
        val password = state.password
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    fullNameError = null,
                    emailError = null,
                    passwordError = null,
                    errorMessage = null,
                    infoMessage = null
                )
            }
            when (val authResult = authRepository.registerWithEmail(cleanEmail, password)) {
                is AppResult.Success -> {
                    val user = authResult.data
                    _uiState.update { it.copy(pendingProfileSetupUser = user) }
                    completeProfileSetup(user, cleanName, onAuthenticated)
                }
                is AppResult.Error -> {
                    _uiState.update { it.copy(isLoading = false, errorMessage = authResult.message) }
                }
            }
        }
    }

    private suspend fun completeProfileSetup(
        user: UserAccount,
        cleanName: String,
        onAuthenticated: () -> Unit
    ) {
        val displayNameResult = authRepository.updateDisplayName(cleanName)
        if (displayNameResult is AppResult.Error) {
            _uiState.update {
                it.copy(
                    isLoading = false,
                    pendingProfileSetupUser = user,
                    errorMessage = displayNameResult.message
                )
            }
            return
        }

        val profile = UserProfile(
            userId = user.userId,
            fullName = cleanName,
            email = user.email.ifBlank { _uiState.value.email.trim() }
        )
        when (val profileResult = userProfileRepository.saveUserProfile(profile)) {
            is AppResult.Success -> {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        password = "",
                        isPasswordVisible = false,
                        pendingProfileSetupUser = null,
                        errorMessage = null
                    )
                }
                onAuthenticated()
            }
            is AppResult.Error -> {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        pendingProfileSetupUser = user,
                        errorMessage = "Your account was created, but we couldn't finish saving your profile. Please tap Retry Setup."
                    )
                }
            }
        }
    }

    fun sendPasswordReset() {
        val state = _uiState.value
        if (state.isLoading) return

        val emailError = AuthValidators.validateEmail(state.email)
        if (emailError != null) {
            _uiState.update { it.copy(emailError = emailError, errorMessage = null, infoMessage = null) }
            return
        }

        val cleanEmail = state.email.trim()
        viewModelScope.launch {
            _uiState.update {
                it.copy(isLoading = true, emailError = null, errorMessage = null, infoMessage = null, isResetSent = false)
            }
            when (val result = authRepository.sendPasswordReset(cleanEmail)) {
                is AppResult.Success -> _uiState.update {
                    it.copy(
                        isLoading = false,
                        isResetSent = true,
                        infoMessage = AuthValidators.PASSWORD_RESET_CONFIRMATION
                    )
                }
                is AppResult.Error -> _uiState.update {
                    it.copy(isLoading = false, errorMessage = result.message)
                }
            }
        }
    }

    fun continueInLocalDevMode(onAuthenticated: () -> Unit) {
        if (!BuildConfig.DEBUG || _uiState.value.isLoading) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val email = _uiState.value.email.trim().ifBlank { "awais.dev@meetingalert.local" }
            when (val result = authRepository.signInLocalDev(email)) {
                is AppResult.Success -> {
                    _uiState.update { it.copy(isLoading = false, password = "", isPasswordVisible = false) }
                    onAuthenticated()
                }
                is AppResult.Error -> {
                    _uiState.update { it.copy(isLoading = false, errorMessage = result.message) }
                }
            }
        }
    }
}
