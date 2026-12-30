package com.meetingalert.app.presentation.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meetingalert.app.BuildConfig
import com.meetingalert.app.core.designsystem.MeetingAlertColors
import com.meetingalert.app.core.designsystem.MeetingAlertSpacing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SignInScreen(
    onAuthenticated: () -> Unit,
    onNavigateToRegister: () -> Unit,
    onNavigateToForgotPassword: () -> Unit,
    viewModel: AuthViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val focusManager = LocalFocusManager.current

    AuthScreenContainer(
        topBar = {
            TopAppBar(
                title = {},
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MeetingAlertColors.ObsidianBg
                )
            )
        }
    ) {
        AuthBrandHeader(
            title = "Welcome back",
            subtitle = "Sign in to manage your meeting profiles and real-time mention alerts."
        )
        Spacer(modifier = Modifier.height(MeetingAlertSpacing.Xl))

        if (state.errorMessage != null) {
            AuthErrorMessage(message = state.errorMessage!!, onDismiss = viewModel::clearMessages)
            Spacer(modifier = Modifier.height(MeetingAlertSpacing.Sm))
        }

        AuthenticationTextField(
            value = state.email,
            onValueChange = viewModel::onEmailChange,
            label = "Email address",
            placeholder = "you@example.com",
            leadingIcon = Icons.Outlined.Email,
            enabled = !state.isLoading,
            errorMessage = state.emailError,
            keyboardType = KeyboardType.Email,
            imeAction = ImeAction.Next,
            keyboardActions = KeyboardActions(
                onNext = { focusManager.moveFocus(FocusDirection.Down) }
            )
        )
        Spacer(modifier = Modifier.height(MeetingAlertSpacing.Sm))

        PasswordTextField(
            value = state.password,
            onValueChange = viewModel::onPasswordChange,
            label = "Password",
            isVisible = state.isPasswordVisible,
            onToggleVisibility = viewModel::togglePasswordVisibility,
            enabled = !state.isLoading,
            errorMessage = state.passwordError,
            imeAction = ImeAction.Done,
            keyboardActions = KeyboardActions(
                onDone = {
                    focusManager.clearFocus()
                    viewModel.signIn(onAuthenticated)
                }
            )
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(
                onClick = onNavigateToForgotPassword,
                enabled = !state.isLoading
            ) {
                Text(
                    text = "Forgot Password?",
                    color = MeetingAlertColors.LavenderAccent,
                    fontWeight = FontWeight.Medium
                )
            }
        }
        Spacer(modifier = Modifier.height(MeetingAlertSpacing.Xs))

        PrimaryAuthButton(
            text = "Sign In",
            loadingText = "Signing in…",
            isLoading = state.isLoading,
            onClick = {
                focusManager.clearFocus()
                viewModel.signIn(onAuthenticated)
            }
        )

        Spacer(modifier = Modifier.height(MeetingAlertSpacing.Sm))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Don't have an account?",
                style = MaterialTheme.typography.bodyMedium,
                color = MeetingAlertColors.ObsidianTextSecondary
            )
            TextButton(
                onClick = onNavigateToRegister,
                enabled = !state.isLoading
            ) {
                Text(
                    text = "Register",
                    color = MeetingAlertColors.LavenderAccent,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        if (BuildConfig.DEBUG) {
            Spacer(modifier = Modifier.height(MeetingAlertSpacing.Lg))
            LocalDevModeCard(
                isFirebaseConfigured = state.isFirebaseConfigured,
                isLoading = state.isLoading,
                onContinueLocalDev = { viewModel.continueInLocalDevMode(onAuthenticated) }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegisterScreen(
    onAuthenticated: () -> Unit,
    onBackToSignIn: () -> Unit,
    viewModel: AuthViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val focusManager = LocalFocusManager.current

    AuthScreenContainer(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(
                        onClick = onBackToSignIn,
                        enabled = !state.isLoading
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Back to Sign In",
                            tint = MeetingAlertColors.ObsidianTextPrimary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MeetingAlertColors.ObsidianBg
                )
            )
        }
    ) {
        AuthBrandHeader(
            title = if (state.needsProfileRetry) "Finish account setup" else "Create your account",
            subtitle = if (state.needsProfileRetry) {
                "Your login was created. Tap Retry Setup to finish saving your profile."
            } else {
                "Set up a new Meeting Alert password to sync your profiles across devices."
            }
        )
        Spacer(modifier = Modifier.height(MeetingAlertSpacing.Xl))

        if (state.errorMessage != null) {
            AuthErrorMessage(message = state.errorMessage!!, onDismiss = viewModel::clearMessages)
            Spacer(modifier = Modifier.height(MeetingAlertSpacing.Sm))
        }

        AuthenticationTextField(
            value = state.fullName,
            onValueChange = viewModel::onFullNameChange,
            label = "Full Name",
            placeholder = "Awais Abbas",
            leadingIcon = Icons.Outlined.Person,
            enabled = !state.isLoading,
            errorMessage = state.fullNameError,
            keyboardType = KeyboardType.Text,
            capitalization = KeyboardCapitalization.Words,
            imeAction = if (state.needsProfileRetry) ImeAction.Done else ImeAction.Next,
            keyboardActions = KeyboardActions(
                onNext = { focusManager.moveFocus(FocusDirection.Down) },
                onDone = {
                    focusManager.clearFocus()
                    viewModel.register(onAuthenticated)
                }
            )
        )
        Spacer(modifier = Modifier.height(MeetingAlertSpacing.Sm))

        AuthenticationTextField(
            value = state.email,
            onValueChange = viewModel::onEmailChange,
            label = "Email address",
            placeholder = "you@example.com",
            leadingIcon = Icons.Outlined.Email,
            enabled = !state.isLoading && !state.needsProfileRetry,
            errorMessage = state.emailError,
            keyboardType = KeyboardType.Email,
            imeAction = ImeAction.Next,
            keyboardActions = KeyboardActions(
                onNext = { focusManager.moveFocus(FocusDirection.Down) }
            )
        )
        Spacer(modifier = Modifier.height(MeetingAlertSpacing.Sm))

        PasswordTextField(
            value = state.password,
            onValueChange = viewModel::onPasswordChange,
            label = "Create password",
            supportingHint = if (state.needsProfileRetry) null else "Use at least 6 characters. Do not enter your email password.",
            isVisible = state.isPasswordVisible,
            onToggleVisibility = viewModel::togglePasswordVisibility,
            enabled = !state.isLoading && !state.needsProfileRetry,
            errorMessage = state.passwordError,
            imeAction = ImeAction.Done,
            keyboardActions = KeyboardActions(
                onDone = {
                    focusManager.clearFocus()
                    viewModel.register(onAuthenticated)
                }
            )
        )
        Spacer(modifier = Modifier.height(MeetingAlertSpacing.Lg))

        PrimaryAuthButton(
            text = if (state.needsProfileRetry) "Retry Setup" else "Create Account",
            loadingText = if (state.needsProfileRetry) "Finishing setup…" else "Creating account…",
            isLoading = state.isLoading,
            onClick = {
                focusManager.clearFocus()
                viewModel.register(onAuthenticated)
            }
        )

        Spacer(modifier = Modifier.height(MeetingAlertSpacing.Sm))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Already have an account?",
                style = MaterialTheme.typography.bodyMedium,
                color = MeetingAlertColors.ObsidianTextSecondary
            )
            TextButton(
                onClick = onBackToSignIn,
                enabled = !state.isLoading
            ) {
                Text(
                    text = "Sign In",
                    color = MeetingAlertColors.LavenderAccent,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForgotPasswordScreen(
    onBackToSignIn: () -> Unit,
    viewModel: AuthViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val focusManager = LocalFocusManager.current

    AuthScreenContainer(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(
                        onClick = onBackToSignIn,
                        enabled = !state.isLoading
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Back to Sign In",
                            tint = MeetingAlertColors.ObsidianTextPrimary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MeetingAlertColors.ObsidianBg
                )
            )
        }
    ) {
        AuthBrandHeader(
            title = "Forgot Password?",
            subtitle = "Enter your registered email address and we'll send a secure link to reset your password."
        )
        Spacer(modifier = Modifier.height(MeetingAlertSpacing.Xl))

        if (state.errorMessage != null) {
            AuthErrorMessage(message = state.errorMessage!!, onDismiss = viewModel::clearMessages)
            Spacer(modifier = Modifier.height(MeetingAlertSpacing.Sm))
        }

        if (state.infoMessage != null) {
            AuthInfoBanner(message = state.infoMessage!!)
            Spacer(modifier = Modifier.height(MeetingAlertSpacing.Sm))
        }

        if (BuildConfig.DEBUG && BuildConfig.USE_FIREBASE_EMULATOR) {
            AuthInfoBanner(
                message = "Emulator mode is active: Firebase Auth Emulator does not send real emails. View the reset link in the Emulator UI at http://127.0.0.1:4000."
            )
            Spacer(modifier = Modifier.height(MeetingAlertSpacing.Sm))
        }

        AuthenticationTextField(
            value = state.email,
            onValueChange = viewModel::onEmailChange,
            label = "Email address",
            placeholder = "you@example.com",
            leadingIcon = Icons.Outlined.Email,
            enabled = !state.isLoading,
            errorMessage = state.emailError,
            keyboardType = KeyboardType.Email,
            imeAction = ImeAction.Done,
            keyboardActions = KeyboardActions(
                onDone = {
                    focusManager.clearFocus()
                    viewModel.sendPasswordReset()
                }
            )
        )
        Spacer(modifier = Modifier.height(MeetingAlertSpacing.Lg))

        PrimaryAuthButton(
            text = if (state.isResetSent) "Send Reset Link Again" else "Send Reset Link",
            loadingText = "Sending link…",
            isLoading = state.isLoading,
            onClick = {
                focusManager.clearFocus()
                viewModel.sendPasswordReset()
            }
        )

        Spacer(modifier = Modifier.height(MeetingAlertSpacing.Sm))
        TextButton(
            onClick = onBackToSignIn,
            enabled = !state.isLoading,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Back to Sign In",
                color = MeetingAlertColors.LavenderAccent,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
