package com.meetingalert.app.presentation.alerts

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Snooze
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.meetingalert.app.core.designsystem.AlertStatusChip
import com.meetingalert.app.core.designsystem.EmptyStateCard
import com.meetingalert.app.core.designsystem.MeetingAlertColors
import com.meetingalert.app.core.designsystem.MeetingAlertSpacing
import com.meetingalert.app.core.designsystem.PriorityBadge
import com.meetingalert.app.core.designsystem.color
import com.meetingalert.app.core.designsystem.displayLabel
import com.meetingalert.app.core.designsystem.subtleCardBorder
import com.meetingalert.app.domain.model.AlertStatus
import com.meetingalert.app.domain.model.MentionEvent
import com.meetingalert.app.domain.repository.AuthRepository
import com.meetingalert.app.domain.repository.MentionEventRepository
import com.meetingalert.app.domain.usecase.AcknowledgeMentionUseCase
import com.meetingalert.app.domain.usecase.DismissMentionUseCase
import com.meetingalert.app.domain.usecase.ResolveMentionUseCase
import com.meetingalert.app.domain.usecase.SnoozeMentionUseCase
import com.meetingalert.app.notifications.AlertNotificationManager
import com.meetingalert.app.notifications.AlertRepetitionScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

private fun AlertStatus.filterLabel(): String = when (this) {
    AlertStatus.ALERTING, AlertStatus.DETECTED -> "Active"
    AlertStatus.ACKNOWLEDGED -> "Acknowledged"
    AlertStatus.SNOOZED -> "Snoozed"
    AlertStatus.RESOLVED -> "Resolved"
    AlertStatus.DISMISSED -> "Dismissed"
    AlertStatus.EXPIRED -> "Expired"
}

private fun String.toTitleLabel(): String =
    replace('_', ' ')
        .lowercase(Locale.ROOT)
        .replaceFirstChar { it.titlecase(Locale.ROOT) }

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AlertsViewModel @Inject constructor(
    authRepository: AuthRepository,
    private val eventRepository: MentionEventRepository,
    private val acknowledgeMention: AcknowledgeMentionUseCase,
    private val snoozeMention: SnoozeMentionUseCase,
    private val resolveMention: ResolveMentionUseCase,
    private val dismissMention: DismissMentionUseCase,
    private val notificationManager: AlertNotificationManager,
    private val repetitionScheduler: AlertRepetitionScheduler
) : ViewModel() {

    private val _statusFilter = MutableStateFlow<AlertStatus?>(null)
    val statusFilter: StateFlow<AlertStatus?> = _statusFilter

    private val _allEvents = authRepository.currentUser
        .filterNotNull()
        .flatMapLatest { user -> eventRepository.observeEvents(user.userId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val totalCount: StateFlow<Int> = _allEvents
        .combine(_statusFilter) { list, _ -> list.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val events: StateFlow<List<MentionEvent>> = _allEvents
        .combine(_statusFilter) { list, filter ->
            when (filter) {
                null -> list
                AlertStatus.ALERTING -> list.filter { it.status == AlertStatus.ALERTING || it.status == AlertStatus.DETECTED }
                else -> list.filter { it.status == filter }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _busyEventIds = MutableStateFlow<Set<String>>(emptySet())
    val busyEventIds: StateFlow<Set<String>> = _busyEventIds.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    fun setFilter(status: AlertStatus?) {
        _statusFilter.value = status
    }

    fun consumeFeedback() {
        _feedbackMessage.value = null
    }

    fun acknowledge(eventId: String) = performAction(eventId, "Alert acknowledged.") {
        acknowledgeMention(eventId)
        repetitionScheduler.cancelRepetitions(eventId)
        notificationManager.cancelAlertNotification(eventId)
    }

    fun snooze(eventId: String, minutes: Int = 2) = performAction(eventId, "Snoozed for $minutes minute(s).") {
        snoozeMention(eventId, minutes)
        repetitionScheduler.scheduleNextRepetition(eventId, minutes * 60)
        notificationManager.cancelAlertNotification(eventId)
    }

    fun resolve(eventId: String) = performAction(eventId, "Alert resolved.") {
        resolveMention(eventId)
        repetitionScheduler.cancelRepetitions(eventId)
        notificationManager.cancelAlertNotification(eventId)
    }

    fun dismiss(eventId: String) = performAction(eventId, "Alert dismissed.") {
        dismissMention(eventId)
        repetitionScheduler.cancelRepetitions(eventId)
        notificationManager.cancelAlertNotification(eventId)
    }

    private fun performAction(eventId: String, successMessage: String, block: suspend () -> Unit) {
        if (eventId in _busyEventIds.value) return
        viewModelScope.launch {
            _busyEventIds.update { it + eventId }
            try {
                block()
                _feedbackMessage.value = successMessage
            } finally {
                _busyEventIds.update { it - eventId }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlertsScreen(
    @Suppress("UNUSED_PARAMETER") onBack: () -> Unit,
    deepLinkEventId: String? = null,
    onDeepLinkConsumed: () -> Unit = {},
    viewModel: AlertsViewModel = hiltViewModel()
) {
    val events by viewModel.events.collectAsStateWithLifecycle()
    val totalCount by viewModel.totalCount.collectAsStateWithLifecycle()
    val filter by viewModel.statusFilter.collectAsStateWithLifecycle()
    val busyIds by viewModel.busyEventIds.collectAsStateWithLifecycle()
    val feedback by viewModel.feedbackMessage.collectAsStateWithLifecycle()
    var selectedEvent by remember { mutableStateOf<MentionEvent?>(null) }
    val dateFormat = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }
    val detailDateFormat = remember { SimpleDateFormat("MMM d, yyyy • HH:mm:ss", Locale.getDefault()) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(feedback) {
        feedback?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeFeedback()
        }
    }

    LaunchedEffect(deepLinkEventId, events) {
        if (deepLinkEventId != null) {
            val match = events.find { it.eventId == deepLinkEventId }
            if (match != null) {
                selectedEvent = match
                onDeepLinkConsumed()
            } else if (events.isNotEmpty()) {
                onDeepLinkConsumed()
            }
        }
    }

    // Keep detail sheet synced with live status updates
    LaunchedEffect(events, selectedEvent?.eventId) {
        val currentId = selectedEvent?.eventId ?: return@LaunchedEffect
        val updated = events.find { it.eventId == currentId }
        if (updated != null) {
            selectedEvent = updated
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Alert Center",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        if (totalCount > 0) {
                            Text(
                                text = "$totalCount mention${if (totalCount == 1) "" else "s"} recorded",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = MeetingAlertSpacing.Md)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(MeetingAlertSpacing.Xs)
            ) {
                FilterChip(
                    selected = filter == null,
                    onClick = { viewModel.setFilter(null) },
                    label = { Text("All") }
                )
                listOf(
                    AlertStatus.ALERTING,
                    AlertStatus.ACKNOWLEDGED,
                    AlertStatus.SNOOZED,
                    AlertStatus.RESOLVED
                ).forEach { st ->
                    FilterChip(
                        selected = filter == st,
                        onClick = { viewModel.setFilter(if (filter == st) null else st) },
                        label = { Text(st.filterLabel()) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(MeetingAlertSpacing.Sm))

            when {
                totalCount == 0 -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center
                    ) {
                        EmptyStateCard(
                            icon = Icons.Outlined.NotificationsNone,
                            title = "No Alerts Yet",
                            message = "When your keywords are detected in meetings, you can acknowledge, snooze, resolve, or dismiss them here."
                        )
                    }
                }
                events.isEmpty() && filter != null -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center
                    ) {
                        EmptyStateCard(
                            icon = Icons.Outlined.NotificationsNone,
                            title = "No ${filter!!.filterLabel()} Alerts",
                            message = "There are no alerts matching this filter right now.",
                            actionLabel = "Show All Alerts",
                            onAction = { viewModel.setFilter(null) }
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = MeetingAlertSpacing.Xl),
                        verticalArrangement = Arrangement.spacedBy(MeetingAlertSpacing.Sm)
                    ) {
                        items(events, key = { it.eventId }) { event ->
                            AlertItemCard(
                                event = event,
                                timestampLabel = dateFormat.format(Date(event.detectedAtEpochMs)),
                                isBusy = event.eventId in busyIds,
                                onOpenDetail = { selectedEvent = event },
                                onAcknowledge = { viewModel.acknowledge(event.eventId) },
                                onSnooze = { viewModel.snooze(event.eventId) },
                                onResolve = { viewModel.resolve(event.eventId) },
                                onDismiss = { viewModel.dismiss(event.eventId) }
                            )
                        }
                    }
                }
            }
        }
    }

    selectedEvent?.let { event ->
        ModalBottomSheet(
            onDismissRequest = { selectedEvent = null },
            containerColor = MeetingAlertColors.ObsidianSurfaceElevated
        ) {
            AlertDetailSheetContent(
                event = event,
                timestampLabel = detailDateFormat.format(Date(event.detectedAtEpochMs)),
                isBusy = event.eventId in busyIds,
                onAcknowledge = { viewModel.acknowledge(event.eventId) },
                onSnooze = { viewModel.snooze(event.eventId) },
                onResolve = { viewModel.resolve(event.eventId) },
                onDismiss = {
                    viewModel.dismiss(event.eventId)
                    selectedEvent = null
                }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AlertItemCard(
    event: MentionEvent,
    timestampLabel: String,
    isBusy: Boolean,
    onOpenDetail: () -> Unit,
    onAcknowledge: () -> Unit,
    onSnooze: () -> Unit,
    onResolve: () -> Unit,
    onDismiss: () -> Unit
) {
    Card(
        onClick = onOpenDetail,
        shape = RoundedCornerShape(16.dp),
        border = subtleCardBorder(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
    ) {
        Row(modifier = Modifier.height(IntrinsicSize.Min)) {
            if (!event.status.isTerminal) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .fillMaxHeight()
                        .background(event.priority.color())
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(MeetingAlertSpacing.Md)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "\"${event.matchedKeyword}\"",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(MeetingAlertSpacing.Xs))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PriorityBadge(event.priority)
                        AlertStatusChip(event.status)
                    }
                }

                if (!event.captionContext.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = event.captionContext,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "${event.category.name.toTitleLabel()} • ${event.confidenceScore}% confidence • $timestampLabel",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (!event.status.isTerminal) {
                    Spacer(modifier = Modifier.height(MeetingAlertSpacing.Sm))
                    HorizontalDivider(color = MeetingAlertColors.ObsidianDivider)
                    Spacer(modifier = Modifier.height(MeetingAlertSpacing.Xs))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(MeetingAlertSpacing.Xs),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (event.status != AlertStatus.ACKNOWLEDGED) {
                            Button(
                                onClick = onAcknowledge,
                                enabled = !isBusy,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MeetingAlertColors.PrimaryViolet,
                                    contentColor = MeetingAlertColors.ObsidianBg
                                )
                            ) {
                                Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Acknowledge", style = MaterialTheme.typography.labelLarge)
                            }
                            OutlinedButton(
                                onClick = onSnooze,
                                enabled = !isBusy,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                border = subtleCardBorder()
                            ) {
                                Icon(Icons.Outlined.Snooze, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Snooze", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                        OutlinedButton(
                            onClick = onResolve,
                            enabled = !isBusy,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            border = subtleCardBorder()
                        ) {
                            Icon(Icons.Outlined.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Resolve", style = MaterialTheme.typography.labelLarge)
                        }
                        TextButton(
                            onClick = onDismiss,
                            enabled = !isBusy,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                "Dismiss",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AlertDetailSheetContent(
    event: MentionEvent,
    timestampLabel: String,
    isBusy: Boolean,
    onAcknowledge: () -> Unit,
    onSnooze: () -> Unit,
    onResolve: () -> Unit,
    onDismiss: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = MeetingAlertSpacing.Xl, vertical = MeetingAlertSpacing.Xs),
        verticalArrangement = Arrangement.spacedBy(MeetingAlertSpacing.Sm)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Alert Details",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            PriorityBadge(event.priority)
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(MeetingAlertSpacing.Xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AlertStatusChip(event.status)
            Text(
                text = timestampLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (!event.captionContext.isNullOrBlank()) {
            Text(
                text = "Transcript Context",
                style = MaterialTheme.typography.labelLarge,
                color = MeetingAlertColors.LavenderAccent
            )
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = subtleCardBorder(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "\"${event.captionContext}\"",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(MeetingAlertSpacing.Md)
                )
            }
        }

        Text(
            text = "Why did you receive this alert?",
            style = MaterialTheme.typography.labelLarge,
            color = MeetingAlertColors.LavenderAccent
        )
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface,
            border = subtleCardBorder(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(MeetingAlertSpacing.Md),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DetailRow("Matched keyword", "\"${event.matchedKeyword}\"")
                DetailRow("Context type", event.category.name.toTitleLabel())
                DetailRow("Confidence", "${event.confidenceScore}%")
                DetailRow("Urgency", event.priority.displayLabel())
                DetailRow("Platform", event.platform.name.toTitleLabel())
                DetailRow("Source", event.source.name.toTitleLabel())
                DetailRow("Repetitions sent", event.repetitionCount.toString())
            }
        }

        if (!event.status.isTerminal) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(MeetingAlertSpacing.Xs),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (event.status != AlertStatus.ACKNOWLEDGED) {
                    Button(
                        onClick = onAcknowledge,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MeetingAlertColors.PrimaryViolet,
                            contentColor = MeetingAlertColors.ObsidianBg
                        )
                    ) {
                        Text("Acknowledge")
                    }
                    OutlinedButton(
                        onClick = onSnooze,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(10.dp),
                        border = subtleCardBorder()
                    ) {
                        Text("Snooze")
                    }
                }
                OutlinedButton(
                    onClick = onResolve,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(10.dp),
                    border = subtleCardBorder()
                ) {
                    Text("Resolve")
                }
                TextButton(onClick = onDismiss, enabled = !isBusy) {
                    Text("Dismiss", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        Spacer(modifier = Modifier.height(MeetingAlertSpacing.Xl))
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
