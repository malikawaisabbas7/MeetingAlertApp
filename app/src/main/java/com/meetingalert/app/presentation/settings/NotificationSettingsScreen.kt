package com.meetingalert.app.presentation.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PriorityHigh
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.meetingalert.app.core.designsystem.MeetingAlertColors
import com.meetingalert.app.core.designsystem.MeetingAlertSpacing
import com.meetingalert.app.core.designsystem.SettingsGroupCard
import com.meetingalert.app.core.designsystem.SettingsRow
import com.meetingalert.app.core.designsystem.StatusDotPill
import com.meetingalert.app.domain.model.AlertSettings
import com.meetingalert.app.domain.repository.AlertSettingsRepository
import com.meetingalert.app.domain.repository.AuthRepository
import com.meetingalert.app.notifications.AlertNotificationManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.roundToInt

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class NotificationSettingsViewModel @Inject constructor(
    authRepository: AuthRepository,
    private val settingsRepository: AlertSettingsRepository,
    private val notificationManager: AlertNotificationManager
) : ViewModel() {

    val settings: StateFlow<AlertSettings> = authRepository.currentUser
        .filterNotNull()
        .flatMapLatest { user -> settingsRepository.observeSettings(user.userId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AlertSettings(userId = ""))

    fun hasNotificationPermission(): Boolean = notificationManager.hasNotificationPermission()

    fun updateSettings(transform: (AlertSettings) -> AlertSettings) {
        val current = settings.value
        if (current.userId.isBlank()) return
        viewModelScope.launch {
            settingsRepository.saveSettings(transform(current))
        }
    }

    fun sendTestNotification() {
        notificationManager.showTestNotification()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationSettingsScreen(
    onBack: () -> Unit,
    viewModel: NotificationSettingsViewModel = hiltViewModel()
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    var permissionGranted by remember { mutableStateOf(viewModel.hasNotificationPermission()) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionGranted = granted
    }

    // NSET-01 fix: keep local draft values during slider drag and persist only on release.
    var repeatIntervalDraft by remember(settings.repeatIntervalSeconds) {
        mutableFloatStateOf(settings.repeatIntervalSeconds.toFloat().coerceIn(15f, 120f))
    }
    var maxRepetitionsDraft by remember(settings.maxRepetitions) {
        mutableFloatStateOf(settings.maxRepetitions.toFloat().coerceIn(1f, 10f))
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Notification Settings",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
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
            // Permission & Test card
            NotificationSectionLabel("Permission & Diagnostics")
            SettingsGroupCard {
                SettingsRow(
                    icon = Icons.Outlined.NotificationsActive,
                    title = "Notifications",
                    subtitle = if (permissionGranted) {
                        "Ready to deliver mention alerts on this device"
                    } else {
                        "Permission required to display incoming alerts"
                    },
                    iconTint = if (permissionGranted) MeetingAlertColors.SuccessGreen
                    else MeetingAlertColors.WarningAmber,
                    showChevron = false,
                    trailing = {
                        StatusDotPill(
                            label = if (permissionGranted) "Enabled" else "Needed",
                            color = if (permissionGranted) MeetingAlertColors.SuccessGreen
                            else MeetingAlertColors.WarningAmber
                        )
                    }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(modifier = Modifier.padding(MeetingAlertSpacing.Md)) {
                    if (!permissionGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        OutlinedButton(
                            onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(MeetingAlertSpacing.MinTouchTarget)
                        ) {
                            Text("Grant Notification Permission", fontWeight = FontWeight.SemiBold)
                        }
                    } else {
                        Button(
                            onClick = viewModel::sendTestNotification,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MeetingAlertColors.PrimaryViolet,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(MeetingAlertSpacing.MinTouchTarget)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.NotificationsActive,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Send Test Notification", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // Alert Behavior group
            NotificationSectionLabel("Alert Behavior")
            SettingsGroupCard {
                NotificationToggleRow(
                    icon = Icons.Outlined.GraphicEq,
                    title = "Alert Sound",
                    subtitle = "Play notification tone when your name is detected",
                    checked = settings.soundEnabled,
                    onCheckedChange = { checked ->
                        viewModel.updateSettings { it.copy(soundEnabled = checked) }
                    }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                NotificationToggleRow(
                    icon = Icons.Outlined.Vibration,
                    title = "Vibration",
                    subtitle = "Use haptic pattern for incoming mention alerts",
                    checked = settings.vibrationEnabled,
                    onCheckedChange = { checked ->
                        viewModel.updateSettings { it.copy(vibrationEnabled = checked) }
                    }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                NotificationToggleRow(
                    icon = Icons.Outlined.PriorityHigh,
                    title = "Alert Escalation",
                    subtitle = "Escalate repeated unacknowledged high-priority alerts",
                    checked = settings.escalationEnabled,
                    onCheckedChange = { checked ->
                        viewModel.updateSettings { it.copy(escalationEnabled = checked) }
                    }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                NotificationToggleRow(
                    icon = Icons.Outlined.Bedtime,
                    title = "Quiet Hours",
                    subtitle = "Mute non-critical alerts from 22:00 to 07:00",
                    checked = settings.quietHoursEnabled,
                    onCheckedChange = { checked ->
                        viewModel.updateSettings { it.copy(quietHoursEnabled = checked) }
                    }
                )
            }

            // Smart Alarm Repetition group (NSET-01 fixed)
            NotificationSectionLabel("Smart Alarm Repetition")
            SettingsGroupCard {
                PolicySliderBlock(
                    icon = Icons.Outlined.Timer,
                    title = "Repeat Interval",
                    subtitle = "Delay before re-alerting an unacknowledged mention",
                    valueLabel = "${repeatIntervalDraft.roundToInt()}s",
                    value = repeatIntervalDraft,
                    valueRange = 15f..120f,
                    minLabel = "15s",
                    maxLabel = "120s",
                    onValueChange = { repeatIntervalDraft = it },
                    onValueChangeFinished = {
                        val committed = repeatIntervalDraft.roundToInt()
                        if (committed != settings.repeatIntervalSeconds) {
                            viewModel.updateSettings { it.copy(repeatIntervalSeconds = committed) }
                        }
                    }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                PolicySliderBlock(
                    icon = Icons.Outlined.Repeat,
                    title = "Max Repetitions",
                    subtitle = "Maximum reminder alerts sent per mention event",
                    valueLabel = "${maxRepetitionsDraft.roundToInt()}×",
                    value = maxRepetitionsDraft,
                    valueRange = 1f..10f,
                    minLabel = "1×",
                    maxLabel = "10×",
                    onValueChange = { maxRepetitionsDraft = it },
                    onValueChangeFinished = {
                        val committed = maxRepetitionsDraft.roundToInt()
                        if (committed != settings.maxRepetitions) {
                            viewModel.updateSettings { it.copy(maxRepetitions = committed) }
                        }
                    }
                )
            }

            Text(
                text = "Changes to sliders are saved when you release the handle.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
            Spacer(modifier = Modifier.height(MeetingAlertSpacing.Md))
        }
    }
}

@Composable
private fun NotificationSectionLabel(title: String) {
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MeetingAlertColors.LavenderAccent,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = MeetingAlertSpacing.Xs, start = 4.dp)
    )
}

@Composable
private fun NotificationToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    SettingsRow(
        icon = icon,
        title = title,
        subtitle = subtitle,
        showChevron = false,
        trailing = {
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                    checkedTrackColor = MeetingAlertColors.PrimaryViolet,
                    uncheckedThumbColor = MeetingAlertColors.ObsidianTextSecondary,
                    uncheckedTrackColor = MeetingAlertColors.ObsidianSurfaceElevated,
                    uncheckedBorderColor = MeetingAlertColors.ObsidianBorder
                )
            )
        }
    )
}

@Composable
private fun PolicySliderBlock(
    icon: ImageVector,
    title: String,
    subtitle: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    minLabel: String,
    maxLabel: String,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(MeetingAlertSpacing.Md)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MeetingAlertColors.LavenderAccent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            StatusDotPill(
                label = valueLabel,
                color = MeetingAlertColors.PrimaryViolet
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Slider(
            value = value,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = MeetingAlertColors.PrimaryViolet,
                activeTrackColor = MeetingAlertColors.PrimaryViolet,
                inactiveTrackColor = MeetingAlertColors.ObsidianSurfaceHighest
            )
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = minLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = maxLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
