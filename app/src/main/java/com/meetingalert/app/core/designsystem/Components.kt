package com.meetingalert.app.core.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.meetingalert.app.domain.model.AlertPriority
import com.meetingalert.app.domain.model.AlertStatus
import com.meetingalert.app.domain.model.MonitoringStatus

fun AlertPriority.color(): Color = when (this) {
    AlertPriority.CRITICAL -> MeetingAlertColors.PriorityCritical
    AlertPriority.HIGH -> MeetingAlertColors.PriorityHigh
    AlertPriority.MEDIUM -> MeetingAlertColors.PriorityMedium
    AlertPriority.LOW -> MeetingAlertColors.PriorityLow
}

@Composable
fun subtleCardBorder(): BorderStroke =
    BorderStroke(1.dp, MaterialTheme.colorScheme.outline)

fun AlertPriority.displayLabel(): String = when (this) {
    AlertPriority.CRITICAL -> "Critical"
    AlertPriority.HIGH -> "High"
    AlertPriority.MEDIUM -> "Medium"
    AlertPriority.LOW -> "Low"
}

fun AlertStatus.displayLabel(): String = when (this) {
    AlertStatus.DETECTED -> "Detected"
    AlertStatus.ALERTING -> "Alerting"
    AlertStatus.ACKNOWLEDGED -> "Acknowledged"
    AlertStatus.SNOOZED -> "Snoozed"
    AlertStatus.RESOLVED -> "Resolved"
    AlertStatus.DISMISSED -> "Dismissed"
    AlertStatus.EXPIRED -> "Expired"
}

@Composable
fun PriorityBadge(priority: AlertPriority, modifier: Modifier = Modifier) {
    val badgeColor = priority.color()
    StatusDotPill(
        label = priority.displayLabel(),
        color = badgeColor,
        modifier = modifier
    )
}

@Composable
fun AlertStatusChip(status: AlertStatus, modifier: Modifier = Modifier) {
    val color = when (status) {
        AlertStatus.ALERTING, AlertStatus.DETECTED -> MeetingAlertColors.PriorityCritical
        AlertStatus.SNOOZED -> MeetingAlertColors.WarningAmber
        AlertStatus.ACKNOWLEDGED -> MeetingAlertColors.InfoBlue
        AlertStatus.RESOLVED -> MeetingAlertColors.SuccessGreen
        AlertStatus.DISMISSED, AlertStatus.EXPIRED -> MeetingAlertColors.PriorityLow
    }
    Surface(
        modifier = modifier,
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(999.dp)
    ) {
        Text(
            text = status.displayLabel(),
            color = color,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun StatusDotPill(
    label: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.30f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Text(
                text = label,
                color = color,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            fontWeight = FontWeight.SemiBold
        )
        if (actionLabel != null && onAction != null) {
            TextButton(onClick = onAction) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MeetingAlertColors.LavenderAccent
                )
            }
        }
    }
}

@Composable
fun SettingsGroupCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        border = subtleCardBorder(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        content = { Column(content = content) }
    )
}

@Composable
fun SettingsRow(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    iconTint: Color = MeetingAlertColors.LavenderAccent,
    showChevron: Boolean = true,
    trailing: @Composable (() -> Unit)? = null,
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = MeetingAlertSpacing.Md, vertical = MeetingAlertSpacing.Sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(iconTint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.width(MeetingAlertSpacing.Sm))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        when {
            trailing != null -> trailing()
            showChevron && onClick != null -> Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
fun StatTile(
    label: String,
    value: Int,
    accentColor: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    Surface(
        modifier = modifier
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = subtleCardBorder()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = MeetingAlertSpacing.Sm, vertical = MeetingAlertSpacing.Sm),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value.toString(),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = accentColor
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
fun ConnectedEcosystemCard(
    status: MonitoringStatus,
    notificationsEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val (desktopLabel, desktopTint) = when (status) {
        MonitoringStatus.EXTENSION_NOT_INSTALLED,
        MonitoringStatus.NOT_CONNECTED -> "Extension not connected" to MeetingAlertColors.PriorityLow
        MonitoringStatus.EXTENSION_CONNECTED -> "Extension connected" to MeetingAlertColors.PriorityMedium
        MonitoringStatus.MONITORING_ACTIVE -> "Monitoring active" to MeetingAlertColors.SuccessGreen
        MonitoringStatus.MONITORING_PAUSED -> "Monitoring paused" to MeetingAlertColors.WarningAmber
        MonitoringStatus.CAPTIONS_UNAVAILABLE -> "Captions unavailable" to MeetingAlertColors.WarningAmber
        MonitoringStatus.SYNC_PENDING -> "Sync pending" to MeetingAlertColors.PriorityMedium
        MonitoringStatus.CONNECTION_ERROR -> "Connection error" to MeetingAlertColors.PriorityCritical
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        border = subtleCardBorder(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Connected Devices", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Surface(
                    color = desktopTint.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(desktopTint)
                        )
                        Text(desktopLabel, style = MaterialTheme.typography.labelMedium, color = desktopTint)
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Outlined.Computer, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Desktop / Chrome Extension", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Text(
                        text = if (status == MonitoringStatus.MONITORING_ACTIVE) "Live Google Meet captions active"
                        else "Desktop monitoring activates when Chrome Extension is connected",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Outlined.PhoneAndroid, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Android Device", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Text(
                        text = if (notificationsEnabled) "Notifications ready" else "Notification permission needed",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (notificationsEnabled) MeetingAlertColors.SuccessGreen else MeetingAlertColors.WarningAmber
                    )
                }
            }
        }
    }
}

@Composable
fun MonitoringStatusBanner(
    status: MonitoringStatus,
    modifier: Modifier = Modifier
) {
    val (title, subtitle, tint, icon) = when (status) {
        MonitoringStatus.EXTENSION_NOT_INSTALLED,
        MonitoringStatus.NOT_CONNECTED -> Quad(
            "Desktop extension not connected",
            "Android manages profiles & alerts. Live Google Meet captioning requires the Chrome Extension.",
            MeetingAlertColors.PriorityLow,
            Icons.Outlined.CloudOff
        )
        MonitoringStatus.EXTENSION_CONNECTED -> Quad(
            "Desktop extension connected",
            "Ready to receive live meeting mention alerts via Firebase.",
            MeetingAlertColors.PriorityMedium,
            Icons.Outlined.Info
        )
        MonitoringStatus.MONITORING_ACTIVE -> Quad(
            "Monitoring active",
            "Receiving real-time mention alerts from your desktop session.",
            MeetingAlertColors.SuccessGreen,
            Icons.Outlined.NotificationsActive
        )
        MonitoringStatus.MONITORING_PAUSED -> Quad(
            "Monitoring paused",
            "Desktop extension monitoring is currently paused.",
            MeetingAlertColors.WarningAmber,
            Icons.Outlined.Info
        )
        MonitoringStatus.CAPTIONS_UNAVAILABLE -> Quad(
            "Captions unavailable",
            "Turn on captions in Google Meet for detection.",
            MeetingAlertColors.WarningAmber,
            Icons.Outlined.ErrorOutline
        )
        MonitoringStatus.SYNC_PENDING -> Quad(
            "Synchronization pending",
            "Local changes will sync when connectivity is restored.",
            MeetingAlertColors.PriorityMedium,
            Icons.Outlined.Info
        )
        MonitoringStatus.CONNECTION_ERROR -> Quad(
            "Connection error",
            "Unable to reach sync backend. Local features remain available.",
            MeetingAlertColors.PriorityCritical,
            Icons.Outlined.ErrorOutline
        )
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = tint.copy(alpha = 0.10f)),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.35f)),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(text = title, style = MaterialTheme.typography.titleMedium, color = tint, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(2.dp))
                Text(text = subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    message: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        border = subtleCardBorder(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(40.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(text = title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(16.dp))
                Button(onClick = onAction) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
fun LoadingStateView(message: String = "Loading...", modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator()
            Spacer(modifier = Modifier.height(12.dp))
            Text(text = message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun ErrorStateBanner(message: String, onDismiss: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MeetingAlertColors.PriorityCritical.copy(alpha = 0.12f)),
        border = BorderStroke(1.dp, MeetingAlertColors.PriorityCritical.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = MeetingAlertColors.PriorityCritical)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MeetingAlertColors.PriorityCritical,
                modifier = Modifier.weight(1f)
            )
            if (onDismiss != null) {
                TextButton(onClick = onDismiss) { Text("Dismiss") }
            }
        }
    }
}

@Composable
fun ConfirmActionDialog(
    title: String,
    message: String,
    confirmLabel: String = "Confirm",
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            Button(onClick = onConfirm) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
