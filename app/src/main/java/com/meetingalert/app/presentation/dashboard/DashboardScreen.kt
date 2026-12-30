package com.meetingalert.app.presentation.dashboard

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.meetingalert.app.BuildConfig
import com.meetingalert.app.core.designsystem.AlertStatusChip
import com.meetingalert.app.core.designsystem.EmptyStateCard
import com.meetingalert.app.core.designsystem.MeetingAlertColors
import com.meetingalert.app.core.designsystem.MeetingAlertSpacing
import com.meetingalert.app.core.designsystem.PriorityBadge
import com.meetingalert.app.core.designsystem.SectionHeader
import com.meetingalert.app.core.designsystem.StatTile
import com.meetingalert.app.core.designsystem.StatusDotPill
import com.meetingalert.app.core.designsystem.color
import com.meetingalert.app.core.designsystem.subtleCardBorder
import com.meetingalert.app.domain.model.AlertPriority
import com.meetingalert.app.domain.model.AlertStatus
import com.meetingalert.app.domain.model.MeetingProfile
import com.meetingalert.app.domain.model.MentionEvent
import com.meetingalert.app.domain.model.MonitoringStatus
import com.meetingalert.app.domain.model.UserProfile
import com.meetingalert.app.domain.repository.AuthRepository
import com.meetingalert.app.domain.repository.MeetingProfileRepository
import com.meetingalert.app.domain.repository.MentionEventRepository
import com.meetingalert.app.domain.repository.PreferencesRepository
import com.meetingalert.app.domain.repository.UserProfileRepository
import com.meetingalert.app.domain.usecase.AcknowledgeMentionUseCase
import com.meetingalert.app.notifications.AlertNotificationManager
import com.meetingalert.app.notifications.AlertRepetitionScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import javax.inject.Inject

data class DashboardUiState(
    val greetingName: String = "User",
    val initials: String = "U",
    val activeProfile: MeetingProfile? = null,
    val activeKeywordCount: Int = 0,
    val monitoringStatus: MonitoringStatus = MonitoringStatus.EXTENSION_NOT_INSTALLED,
    val notificationsEnabled: Boolean = true,
    val todayAlertsCount: Int = 0,
    val highPriorityTodayCount: Int = 0,
    val resolvedTodayCount: Int = 0,
    val unacknowledgedCount: Int = 0,
    val recentAlerts: List<MentionEvent> = emptyList()
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class DashboardViewModel @Inject constructor(
    authRepository: AuthRepository,
    userProfileRepository: UserProfileRepository,
    meetingProfileRepository: MeetingProfileRepository,
    mentionEventRepository: MentionEventRepository,
    preferencesRepository: PreferencesRepository,
    private val acknowledgeMention: AcknowledgeMentionUseCase,
    private val notificationManager: AlertNotificationManager,
    private val repetitionScheduler: AlertRepetitionScheduler
) : ViewModel() {

    val uiState: StateFlow<DashboardUiState> = authRepository.currentUser
        .filterNotNull()
        .flatMapLatest { user ->
            val activeProfileFlow = meetingProfileRepository.observeActiveProfile(user.userId)
            val activeKeywordCountFlow = activeProfileFlow.flatMapLatest { profile ->
                if (profile == null) flowOf(0)
                else meetingProfileRepository.observeKeywords(profile.profileId)
                    .combine(flowOf(Unit)) { list, _ -> list.count { it.isEnabled } }
            }

            combine(
                userProfileRepository.observeUserProfile(user.userId),
                activeProfileFlow,
                activeKeywordCountFlow,
                preferencesRepository.monitoringStatus,
                mentionEventRepository.observeEvents(user.userId),
                mentionEventRepository.observeUnacknowledgedCount(user.userId)
            ) { values ->
                val profile = values[0] as UserProfile?
                val activeProfile = values[1] as MeetingProfile?
                val keywordCount = values[2] as Int
                val monitoring = values[3] as MonitoringStatus
                @Suppress("UNCHECKED_CAST")
                val events = values[4] as List<MentionEvent>
                val unack = values[5] as Int

                val startOfDay = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis

                val todayEvents = events.filter { it.detectedAtEpochMs >= startOfDay }
                val name = profile?.preferredName?.takeIf { it.isNotBlank() }
                    ?: profile?.fullName?.takeIf { it.isNotBlank() }
                    ?: user.email.substringBefore("@").ifBlank { "User" }
                val initials = name.split(" ")
                    .filter { it.isNotBlank() }
                    .take(2)
                    .joinToString("") { it.first().uppercaseChar().toString() }
                    .ifBlank { "U" }

                DashboardUiState(
                    greetingName = name,
                    initials = initials,
                    activeProfile = activeProfile,
                    activeKeywordCount = keywordCount,
                    monitoringStatus = monitoring,
                    notificationsEnabled = notificationManager.hasNotificationPermission(),
                    todayAlertsCount = todayEvents.size,
                    highPriorityTodayCount = todayEvents.count {
                        it.priority == AlertPriority.CRITICAL || it.priority == AlertPriority.HIGH
                    },
                    resolvedTodayCount = todayEvents.count { it.status == AlertStatus.RESOLVED },
                    unacknowledgedCount = unack,
                    recentAlerts = events.take(4)
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DashboardUiState())

    fun quickAcknowledge(eventId: String) {
        viewModelScope.launch {
            acknowledgeMention(eventId)
            repetitionScheduler.cancelRepetitions(eventId)
            notificationManager.cancelAlertNotification(eventId)
        }
    }
}

@Composable
fun DashboardScreen(
    onOpenProfile: () -> Unit,
    onOpenMeetingProfiles: () -> Unit,
    onOpenAlerts: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenSimulator: () -> Unit,
    viewModel: DashboardViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val todayLabel = remember {
        SimpleDateFormat("EEEE, MMM d", Locale.getDefault()).format(Date())
    }
    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val timeGreeting = remember {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        when {
            hour < 12 -> "Good morning"
            hour < 17 -> "Good afternoon"
            else -> "Good evening"
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(
                start = MeetingAlertSpacing.Md,
                end = MeetingAlertSpacing.Md,
                top = MeetingAlertSpacing.Xs,
                bottom = MeetingAlertSpacing.Xl
            ),
            verticalArrangement = Arrangement.spacedBy(MeetingAlertSpacing.Sm)
        ) {
            item {
                DashboardHeader(
                    dateLabel = todayLabel,
                    greeting = timeGreeting,
                    userName = state.greetingName,
                    initials = state.initials,
                    onOpenNotifications = onOpenNotificationSettings,
                    onOpenProfile = onOpenProfile
                )
            }

            item {
                ActiveProfileHeroCard(
                    activeProfile = state.activeProfile,
                    keywordCount = state.activeKeywordCount,
                    monitoringStatus = state.monitoringStatus,
                    notificationsEnabled = state.notificationsEnabled,
                    onManageProfiles = onOpenMeetingProfiles,
                    onOpenNotifications = onOpenNotificationSettings
                )
            }

            item {
                AlertSummaryStrip(
                    todayCount = state.todayAlertsCount,
                    unresolvedCount = state.unacknowledgedCount,
                    resolvedCount = state.resolvedTodayCount,
                    highPriorityTodayCount = state.highPriorityTodayCount,
                    onOpenAlerts = onOpenAlerts
                )
            }

            item {
                QuickActionsRow(
                    onOpenProfiles = onOpenMeetingProfiles,
                    onOpenAlerts = onOpenAlerts,
                    onOpenAlarmSettings = onOpenNotificationSettings
                )
            }

            if (BuildConfig.DEBUG) {
                item {
                    Surface(
                        onClick = onOpenSimulator,
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = subtleCardBorder(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = MeetingAlertSpacing.MinTouchTarget)
                                .padding(horizontal = MeetingAlertSpacing.Md, vertical = MeetingAlertSpacing.Sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.BugReport,
                                contentDescription = null,
                                tint = MeetingAlertColors.LavenderAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(MeetingAlertSpacing.Sm))
                            Text(
                                text = "Dev Event Simulator",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "Debug",
                                style = MaterialTheme.typography.labelSmall,
                                color = MeetingAlertColors.ObsidianTextSecondary
                            )
                            Spacer(modifier = Modifier.width(MeetingAlertSpacing.Xxs))
                            Icon(
                                imageVector = Icons.Outlined.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            item {
                SectionHeader(
                    title = "Recent Activity",
                    actionLabel = if (state.recentAlerts.isNotEmpty()) "View all" else null,
                    onAction = if (state.recentAlerts.isNotEmpty()) onOpenAlerts else null
                )
            }

            if (state.recentAlerts.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Outlined.Notifications,
                        title = "No Mentions Yet",
                        message = if (BuildConfig.DEBUG) {
                            "Trigger a sample caption with the Dev Event Simulator to test alerts and acknowledgement."
                        } else {
                            "Alerts triggered by your connected Chrome Extension will appear here."
                        }
                    )
                }
            } else {
                items(state.recentAlerts, key = { it.eventId }) { event ->
                    RecentAlertCard(
                        event = event,
                        timestampLabel = timeFormat.format(Date(event.detectedAtEpochMs)),
                        onOpen = onOpenAlerts,
                        onAcknowledge = { viewModel.quickAcknowledge(event.eventId) }
                    )
                }
            }
        }
    }
}

@Composable
private fun DashboardHeader(
    dateLabel: String,
    greeting: String,
    userName: String,
    initials: String,
    onOpenNotifications: () -> Unit,
    onOpenProfile: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = MeetingAlertSpacing.Xxs),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            val platformLocale = LocalLocale.current.platformLocale
            Text(
                text = "${dateLabel.uppercase(platformLocale)} • $greeting",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = userName,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(MeetingAlertSpacing.Sm))
        Row(
            horizontalArrangement = Arrangement.spacedBy(MeetingAlertSpacing.Xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                onClick = onOpenNotifications,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                border = subtleCardBorder(),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Notifications,
                        contentDescription = "Notification Settings",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Surface(
                onClick = onOpenProfile,
                shape = CircleShape,
                color = MeetingAlertColors.IrisContainer,
                border = BorderStroke(1.dp, MeetingAlertColors.PrimaryViolet.copy(alpha = 0.45f)),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = initials,
                        style = MaterialTheme.typography.labelLarge,
                        color = MeetingAlertColors.OnIrisContainer,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun ActiveProfileHeroCard(
    activeProfile: MeetingProfile?,
    keywordCount: Int,
    monitoringStatus: MonitoringStatus,
    notificationsEnabled: Boolean,
    onManageProfiles: () -> Unit,
    onOpenNotifications: () -> Unit
) {
    val (statusLabel, statusTint) = when {
        activeProfile != null && !activeProfile.isEnabled -> "Profile paused" to MeetingAlertColors.WarningAmber
        !notificationsEnabled -> "Permission needed" to MeetingAlertColors.WarningAmber
        monitoringStatus == MonitoringStatus.MONITORING_ACTIVE -> "Monitoring active" to MeetingAlertColors.SuccessGreen
        monitoringStatus == MonitoringStatus.EXTENSION_CONNECTED -> "Extension connected" to MeetingAlertColors.InfoBlue
        monitoringStatus == MonitoringStatus.MONITORING_PAUSED -> "Paused" to MeetingAlertColors.WarningAmber
        monitoringStatus == MonitoringStatus.CAPTIONS_UNAVAILABLE -> "Captions off" to MeetingAlertColors.WarningAmber
        monitoringStatus == MonitoringStatus.CONNECTION_ERROR -> "Sync error" to MeetingAlertColors.PriorityCritical
        else -> "Desktop offline" to MeetingAlertColors.PriorityLow
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MeetingAlertColors.PrimaryViolet.copy(alpha = 0.32f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(MeetingAlertSpacing.Md)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "ACTIVE PROFILE",
                    style = MaterialTheme.typography.labelSmall,
                    color = MeetingAlertColors.LavenderAccent,
                    fontWeight = FontWeight.SemiBold
                )
                StatusDotPill(label = statusLabel, color = statusTint)
            }

            Spacer(modifier = Modifier.height(MeetingAlertSpacing.Sm))

            if (activeProfile == null) {
                Text(
                    text = "No active profile yet",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Create or activate a meeting profile so your keywords and alert priority are ready.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(MeetingAlertSpacing.Md))
                Button(
                    onClick = onManageProfiles,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MeetingAlertColors.PrimaryViolet,
                        contentColor = MeetingAlertColors.ObsidianBg
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Set Up Profile", fontWeight = FontWeight.SemiBold)
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activeProfile.name,
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        val subtitle = buildString {
                            append("$keywordCount active keyword")
                            if (keywordCount != 1) append("s")
                            if (activeProfile.meetingTopic.isNotBlank()) {
                                append(" • ")
                                append(activeProfile.meetingTopic)
                            }
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(MeetingAlertSpacing.Xs))
                    PriorityBadge(activeProfile.defaultPriority)
                }

                Spacer(modifier = Modifier.height(MeetingAlertSpacing.Xxs))

                TextButton(
                    onClick = onManageProfiles,
                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Text(
                        text = "Manage or switch profile",
                        style = MaterialTheme.typography.labelLarge,
                        color = MeetingAlertColors.LavenderAccent
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = null,
                        tint = MeetingAlertColors.LavenderAccent,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(MeetingAlertSpacing.Xxs))
            HorizontalDivider(color = MeetingAlertColors.ObsidianDivider)
            Spacer(modifier = Modifier.height(MeetingAlertSpacing.Xs))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onOpenNotifications)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PhoneAndroid,
                        contentDescription = null,
                        tint = if (notificationsEnabled) MeetingAlertColors.SuccessGreen else MeetingAlertColors.WarningAmber,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = if (notificationsEnabled) "Phone alerts ready" else "Enable notifications",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Computer,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = if (monitoringStatus == MonitoringStatus.MONITORING_ACTIVE) "Extension live" else "Extension off",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun AlertSummaryStrip(
    todayCount: Int,
    unresolvedCount: Int,
    resolvedCount: Int,
    highPriorityTodayCount: Int,
    onOpenAlerts: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(MeetingAlertSpacing.Xs)) {
        SectionHeader(
            title = "Alert Summary",
            actionLabel = "Alerts",
            onAction = onOpenAlerts
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(MeetingAlertSpacing.Xs)
        ) {
            StatTile(
                label = "Today",
                value = todayCount,
                accentColor = MeetingAlertColors.PrimaryViolet,
                onClick = onOpenAlerts,
                modifier = Modifier.weight(1f)
            )
            StatTile(
                label = "Unresolved",
                value = unresolvedCount,
                accentColor = if (unresolvedCount > 0) MeetingAlertColors.PriorityCritical else MeetingAlertColors.ObsidianTextSecondary,
                onClick = onOpenAlerts,
                modifier = Modifier.weight(1f)
            )
            StatTile(
                label = "Resolved",
                value = resolvedCount,
                accentColor = MeetingAlertColors.SuccessGreen,
                onClick = onOpenAlerts,
                modifier = Modifier.weight(1f)
            )
        }
        if (highPriorityTodayCount > 0) {
            AnimatedContent(targetState = highPriorityTodayCount, label = "high_priority_note") { count ->
                Text(
                    text = "$count high or critical mention${if (count == 1) "" else "s"} today",
                    style = MaterialTheme.typography.labelMedium,
                    color = MeetingAlertColors.PriorityHigh,
                    modifier = Modifier.padding(start = MeetingAlertSpacing.Xxs)
                )
            }
        }
    }
}

@Composable
private fun QuickActionsRow(
    onOpenProfiles: () -> Unit,
    onOpenAlerts: () -> Unit,
    onOpenAlarmSettings: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(MeetingAlertSpacing.Xs)
    ) {
        QuickActionPill(
            icon = Icons.Outlined.Groups,
            label = "Profiles",
            onClick = onOpenProfiles,
            modifier = Modifier.weight(1f)
        )
        QuickActionPill(
            icon = Icons.Outlined.NotificationsActive,
            label = "Alerts",
            onClick = onOpenAlerts,
            modifier = Modifier.weight(1f)
        )
        QuickActionPill(
            icon = Icons.Outlined.Alarm,
            label = "Alarm",
            onClick = onOpenAlarmSettings,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun QuickActionPill(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = subtleCardBorder(),
        modifier = modifier.heightIn(min = MeetingAlertSpacing.MinTouchTarget)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = MeetingAlertSpacing.Sm, vertical = MeetingAlertSpacing.Sm),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MeetingAlertColors.LavenderAccent,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun RecentAlertCard(
    event: MentionEvent,
    timestampLabel: String,
    onOpen: () -> Unit,
    onAcknowledge: () -> Unit
) {
    val accentColor = event.priority.color()
    val needsAck = event.status == AlertStatus.ALERTING || event.status == AlertStatus.DETECTED

    Card(
        onClick = onOpen,
        shape = RoundedCornerShape(16.dp),
        border = subtleCardBorder(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(accentColor)
            )
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = MeetingAlertSpacing.Md, vertical = MeetingAlertSpacing.Sm),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(MeetingAlertSpacing.Xs)
                    ) {
                        Text(
                            text = "\"${event.matchedKeyword}\"",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Text(
                            text = timestampLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    val platformLocale = LocalLocale.current.platformLocale
                    Text(
                        text = event.captionContext ?: event.category.name.replace('_', ' ').lowercase(platformLocale)
                            .replaceFirstChar { it.titlecase(platformLocale) },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(MeetingAlertSpacing.Sm))
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    PriorityBadge(event.priority)
                    if (needsAck) {
                        TextButton(
                            onClick = onAcknowledge,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Check,
                                contentDescription = null,
                                tint = MeetingAlertColors.LavenderAccent,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Ack",
                                style = MaterialTheme.typography.labelMedium,
                                color = MeetingAlertColors.LavenderAccent
                            )
                        }
                    } else {
                        AlertStatusChip(event.status)
                    }
                }
            }
        }
    }
}
