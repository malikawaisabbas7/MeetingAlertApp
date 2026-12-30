package com.meetingalert.app.presentation.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.functions.FirebaseFunctionsException
import com.meetingalert.app.BuildConfig
import com.meetingalert.app.core.common.AppResult
import com.meetingalert.app.core.designsystem.ConfirmActionDialog
import com.meetingalert.app.core.designsystem.ErrorStateBanner
import com.meetingalert.app.core.designsystem.MeetingAlertColors
import com.meetingalert.app.core.designsystem.MeetingAlertSpacing
import com.meetingalert.app.core.designsystem.SettingsGroupCard
import com.meetingalert.app.core.designsystem.SettingsRow
import com.meetingalert.app.core.designsystem.StatusDotPill
import com.meetingalert.app.data.session.SessionLifecycleCoordinator
import com.meetingalert.app.domain.model.ConnectedDevice
import com.meetingalert.app.domain.model.ThemeMode
import com.meetingalert.app.domain.model.UserAccount
import com.meetingalert.app.domain.repository.AuthRepository
import com.meetingalert.app.domain.repository.DeviceRepository
import com.meetingalert.app.domain.repository.PreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AccountActionUiState(
    val isProcessing: Boolean = false,
    val requiresReauth: Boolean = false,
    val errorMessage: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val preferencesRepository: PreferencesRepository,
    private val sessionLifecycleCoordinator: SessionLifecycleCoordinator,
    deviceRepository: DeviceRepository
) : ViewModel() {

    val currentUser: StateFlow<UserAccount?> = authRepository.currentUser
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val themeMode: StateFlow<ThemeMode> = preferencesRepository.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ThemeMode.SYSTEM)

    val devices: StateFlow<List<ConnectedDevice>> = authRepository.currentUser
        .filterNotNull()
        .flatMapLatest { user -> deviceRepository.observeDevices(user.userId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _accountActionState = MutableStateFlow(AccountActionUiState())
    val accountActionState: StateFlow<AccountActionUiState> = _accountActionState.asStateFlow()

    fun clearAccountMessages() {
        _accountActionState.update { it.copy(errorMessage = null, requiresReauth = false) }
    }

    fun setTheme(mode: ThemeMode) {
        viewModelScope.launch { preferencesRepository.setThemeMode(mode) }
    }

    fun signOut(onSignedOut: () -> Unit) {
        viewModelScope.launch {
            _accountActionState.update { it.copy(isProcessing = true, errorMessage = null) }
            sessionLifecycleCoordinator.signOut()
            _accountActionState.update { it.copy(isProcessing = false) }
            onSignedOut()
        }
    }

    fun deleteAccount(onDeleted: () -> Unit) {
        viewModelScope.launch {
            _accountActionState.update { it.copy(isProcessing = true, errorMessage = null) }
            when (val result = sessionLifecycleCoordinator.deleteAccount()) {
                is AppResult.Success -> {
                    _accountActionState.update { AccountActionUiState() }
                    onDeleted()
                }
                is AppResult.Error -> {
                    val needsReauth = result.throwable is FirebaseAuthRecentLoginRequiredException ||
                        (result.throwable as? FirebaseFunctionsException)?.code == FirebaseFunctionsException.Code.UNAUTHENTICATED
                    _accountActionState.update {
                        it.copy(
                            isProcessing = false,
                            requiresReauth = needsReauth,
                            errorMessage = if (needsReauth) null else result.message
                        )
                    }
                }
            }
        }
    }

    fun reauthenticateAndDelete(password: String, onDeleted: () -> Unit) {
        if (password.isBlank()) {
            _accountActionState.update { it.copy(errorMessage = "Enter your current password to continue.") }
            return
        }
        viewModelScope.launch {
            _accountActionState.update { it.copy(isProcessing = true, errorMessage = null) }
            when (val result = sessionLifecycleCoordinator.reauthenticateAndDeleteAccount(password)) {
                is AppResult.Success -> {
                    _accountActionState.update { AccountActionUiState() }
                    onDeleted()
                }
                is AppResult.Error -> {
                    _accountActionState.update {
                        it.copy(isProcessing = false, errorMessage = result.message)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onSignedOut: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val user by viewModel.currentUser.collectAsStateWithLifecycle()
    val devices by viewModel.devices.collectAsStateWithLifecycle()
    val accountActionState by viewModel.accountActionState.collectAsStateWithLifecycle()
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var reauthPassword by remember { mutableStateOf("") }
    var reauthPasswordVisible by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = MeetingAlertSpacing.Md)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(MeetingAlertSpacing.Sm)
        ) {
            if (accountActionState.errorMessage != null) {
                ErrorStateBanner(
                    message = accountActionState.errorMessage!!,
                    onDismiss = viewModel::clearAccountMessages
                )
            }

            // Account group
            SettingsSectionLabel("Account")
            SettingsGroupCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(MeetingAlertSpacing.Md),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val initials = remember(user?.email) {
                        extractInitials(null, user?.email)
                    }
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(MeetingAlertColors.IrisContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = initials,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MeetingAlertColors.LavenderAccent
                        )
                    }
                    Spacer(modifier = Modifier.width(MeetingAlertSpacing.Sm))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (user?.isLocalDevSession == true) "Local Dev Account"
                            else "Signed-in Account",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = user?.email ?: "Not signed in",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (user?.isLocalDevSession == true) {
                            Spacer(modifier = Modifier.height(6.dp))
                            StatusDotPill(
                                label = "Local dev session",
                                color = MeetingAlertColors.WarningAmber
                            )
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SettingsRow(
                    icon = Icons.Outlined.Person,
                    title = "User Profile & Identifiers",
                    subtitle = "Name, roll number, employee ID, and aliases",
                    onClick = onOpenProfile
                )
            }

            // Preferences group (permanent dark theme — no Light/Dark/System selector)
            SettingsSectionLabel("Preferences")
            SettingsGroupCard {
                SettingsRow(
                    icon = Icons.Outlined.Notifications,
                    title = "Notification & Smart Alarm Policy",
                    subtitle = "Sound, vibration, quiet hours, and repetitions",
                    onClick = onOpenNotificationSettings
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SettingsRow(
                    icon = Icons.Outlined.DarkMode,
                    title = "Appearance",
                    subtitle = "Obsidian & Luminous Iris (Dark)",
                    showChevron = false
                )
            }

            // Connected devices group (SET-02 honest empty state + structured rows)
            SettingsSectionLabel("Connected Devices")
            SettingsGroupCard {
                if (devices.isEmpty()) {
                    SettingsRow(
                        icon = Icons.Outlined.Devices,
                        title = "No devices synced yet",
                        subtitle = "This device registers automatically when you sign in.",
                        iconTint = MeetingAlertColors.PriorityLow,
                        showChevron = false
                    )
                } else {
                    devices.forEachIndexed { index, device ->
                        if (index > 0) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                        val isDesktop = device.deviceType.contains("chrome", ignoreCase = true) ||
                            device.deviceType.contains("desktop", ignoreCase = true) ||
                            device.deviceType.contains("extension", ignoreCase = true)
                        val pushStatus = if (device.fcmToken.isNullOrBlank()) "Push unavailable" else "Push ready"
                        val typeLabel = device.deviceType
                            .lowercase()
                            .replaceFirstChar { it.uppercase() }
                            .replace("_", " ")
                        SettingsRow(
                            icon = if (isDesktop) Icons.Outlined.Computer else Icons.Outlined.PhoneAndroid,
                            title = device.deviceName.ifBlank { typeLabel },
                            subtitle = "$typeLabel • $pushStatus",
                            iconTint = if (device.isCurrentDevice) MeetingAlertColors.PrimaryViolet
                            else MeetingAlertColors.LavenderAccent,
                            showChevron = false,
                            trailing = if (device.isCurrentDevice) {
                                {
                                    StatusDotPill(
                                        label = "This device",
                                        color = MeetingAlertColors.SuccessGreen
                                    )
                                }
                            } else null
                        )
                    }
                }
            }

            // Data & Privacy group
            SettingsSectionLabel("Data & Privacy")
            SettingsGroupCard {
                SettingsRow(
                    icon = Icons.Outlined.PrivacyTip,
                    title = "Privacy Guarantee",
                    subtitle = "No microphone recording or hidden caption scraping on Android.",
                    iconTint = MeetingAlertColors.SuccessGreen,
                    showChevron = false
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SettingsRow(
                    icon = Icons.Outlined.Info,
                    title = "Version",
                    subtitle = "Meeting Alert v${BuildConfig.VERSION_NAME} (${BuildConfig.BUILD_TYPE})",
                    iconTint = MeetingAlertColors.PriorityLow,
                    showChevron = false
                )
            }

            // Session actions
            SettingsSectionLabel("Session")
            OutlinedButton(
                onClick = { viewModel.signOut(onSignedOut) },
                enabled = !accountActionState.isProcessing,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(MeetingAlertSpacing.MinTouchTarget)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.Logout,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Sign Out", fontWeight = FontWeight.SemiBold)
            }

            // Visually distinct danger zone
            Card(
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MeetingAlertColors.PriorityCritical.copy(alpha = 0.35f)),
                colors = CardDefaults.cardColors(
                    containerColor = MeetingAlertColors.PriorityCritical.copy(alpha = 0.08f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(MeetingAlertSpacing.Md),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Danger Zone",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MeetingAlertColors.PriorityCritical
                    )
                    Text(
                        text = "Permanently deletes your account, cloud sync data, and local records on this device.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = { showDeleteConfirm = true },
                        enabled = !accountActionState.isProcessing,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MeetingAlertColors.PriorityCritical,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(MeetingAlertSpacing.MinTouchTarget)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Delete Account & Local Data", fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(MeetingAlertSpacing.Md))
        }
    }

    if (showDeleteConfirm) {
        ConfirmActionDialog(
            title = "Delete Account",
            message = "This permanently deletes your Firebase account, cloud data, and local device records. Continue?",
            confirmLabel = "Delete",
            onConfirm = {
                showDeleteConfirm = false
                viewModel.deleteAccount(onSignedOut)
            },
            onDismiss = { showDeleteConfirm = false }
        )
    }

    if (accountActionState.requiresReauth) {
        AlertDialog(
            onDismissRequest = {
                reauthPassword = ""
                reauthPasswordVisible = false
                viewModel.clearAccountMessages()
            },
            containerColor = MeetingAlertColors.ObsidianSurfaceElevated,
            title = { Text("Confirm Password") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "For security, please re-enter your password to delete your account.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = reauthPassword,
                        onValueChange = { reauthPassword = it },
                        label = { Text("Password") },
                        singleLine = true,
                        visualTransformation = if (reauthPasswordVisible) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(onClick = { reauthPasswordVisible = !reauthPasswordVisible }) {
                                Icon(
                                    imageVector = if (reauthPasswordVisible) {
                                        Icons.Outlined.VisibilityOff
                                    } else {
                                        Icons.Outlined.Visibility
                                    },
                                    contentDescription = if (reauthPasswordVisible) {
                                        "Hide password"
                                    } else {
                                        "Show password"
                                    }
                                )
                            }
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val pwd = reauthPassword
                        reauthPassword = ""
                        reauthPasswordVisible = false
                        viewModel.reauthenticateAndDelete(pwd, onSignedOut)
                    },
                    enabled = !accountActionState.isProcessing,
                    colors = ButtonDefaults.buttonColors(containerColor = MeetingAlertColors.PriorityCritical)
                ) {
                    Text("Verify & Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    reauthPassword = ""
                    reauthPasswordVisible = false
                    viewModel.clearAccountMessages()
                }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SettingsSectionLabel(title: String) {
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MeetingAlertColors.LavenderAccent,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = MeetingAlertSpacing.Xs, start = 4.dp)
    )
}

private fun extractInitials(displayName: String?, email: String?): String {
    val source = displayName?.takeIf { it.isNotBlank() }
        ?: email?.substringBefore("@")?.takeIf { it.isNotBlank() }
        ?: "MA"
    val parts = source.trim().split(Regex("\\s+|[._-]+")).filter { it.isNotBlank() }
    return when {
        parts.size >= 2 -> "${parts[0].first()}${parts[1].first()}".uppercase()
        parts.size == 1 && parts[0].length >= 2 -> parts[0].take(2).uppercase()
        else -> parts.firstOrNull()?.take(1)?.uppercase() ?: "MA"
    }
}
