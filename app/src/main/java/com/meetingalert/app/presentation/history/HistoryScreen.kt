package com.meetingalert.app.presentation.history

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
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
import com.meetingalert.app.domain.model.MeetingPlatform
import com.meetingalert.app.domain.model.MeetingSession
import com.meetingalert.app.domain.model.MentionEvent
import com.meetingalert.app.domain.model.MonitoringStatus
import com.meetingalert.app.domain.repository.AuthRepository
import com.meetingalert.app.domain.repository.MeetingSessionRepository
import com.meetingalert.app.domain.repository.MentionEventRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import javax.inject.Inject

enum class HistoryFilter { ALL, TODAY, UNRESOLVED }

private fun MeetingPlatform.displayLabel(): String = when (this) {
    MeetingPlatform.GOOGLE_MEET -> "Google Meet"
    MeetingPlatform.MICROSOFT_TEAMS -> "Microsoft Teams"
    MeetingPlatform.ZOOM -> "Zoom"
    MeetingPlatform.SIMULATOR -> "Simulator"
    MeetingPlatform.OTHER -> "Other"
}

private fun MonitoringStatus.displayLabel(): String = when (this) {
    MonitoringStatus.EXTENSION_NOT_INSTALLED -> "Extension not installed"
    MonitoringStatus.NOT_CONNECTED -> "Not connected"
    MonitoringStatus.EXTENSION_CONNECTED -> "Extension connected"
    MonitoringStatus.MONITORING_ACTIVE -> "Monitoring active"
    MonitoringStatus.MONITORING_PAUSED -> "Monitoring paused"
    MonitoringStatus.CAPTIONS_UNAVAILABLE -> "Captions unavailable"
    MonitoringStatus.SYNC_PENDING -> "Sync pending"
    MonitoringStatus.CONNECTION_ERROR -> "Connection error"
}

private fun String.toTitleLabel(): String =
    replace('_', ' ')
        .lowercase(Locale.ROOT)
        .replaceFirstChar { it.titlecase(Locale.ROOT) }

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HistoryViewModel @Inject constructor(
    authRepository: AuthRepository,
    sessionRepository: MeetingSessionRepository
) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query

    private val _filter = MutableStateFlow(HistoryFilter.ALL)
    val filter: StateFlow<HistoryFilter> = _filter

    private val _allSessions = authRepository.currentUser
        .filterNotNull()
        .flatMapLatest { user -> sessionRepository.observeSessions(user.userId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val totalCount: StateFlow<Int> = _allSessions
        .combine(_filter) { list, _ -> list.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val sessions: StateFlow<List<MeetingSession>> = _allSessions
        .combine(_query) { list, q ->
            if (q.isBlank()) list else list.filter {
                it.meetingTitle.contains(q.trim(), ignoreCase = true) ||
                    it.profileName.contains(q.trim(), ignoreCase = true)
            }
        }
        .combine(_filter) { list, f ->
            when (f) {
                HistoryFilter.ALL -> list
                HistoryFilter.TODAY -> {
                    val startOfDay = Calendar.getInstance().apply {
                        set(Calendar.HOUR_OF_DAY, 0)
                        set(Calendar.MINUTE, 0)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }.timeInMillis
                    list.filter { it.startedAtEpochMs >= startOfDay }
                }
                HistoryFilter.UNRESOLVED -> list.filter { it.mentionCount > it.resolvedCount }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun onQueryChange(value: String) {
        _query.value = value
    }

    fun clearFilters() {
        _query.value = ""
        _filter.value = HistoryFilter.ALL
    }

    fun onFilterChange(filter: HistoryFilter) {
        _filter.value = filter
    }
}

@HiltViewModel
class SessionDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    sessionRepository: MeetingSessionRepository,
    eventRepository: MentionEventRepository
) : ViewModel() {
    private val sessionId: String = checkNotNull(savedStateHandle["sessionId"])

    val session: StateFlow<MeetingSession?> = sessionRepository.observeSession(sessionId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val events: StateFlow<List<MentionEvent>> = eventRepository.observeEventsForSession(sessionId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HistoryScreen(
    @Suppress("UNUSED_PARAMETER") onBack: () -> Unit,
    onOpenSession: (String) -> Unit,
    viewModel: HistoryViewModel = hiltViewModel()
) {
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val totalCount by viewModel.totalCount.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val activeFilter by viewModel.filter.collectAsStateWithLifecycle()
    val dateFormat = remember { SimpleDateFormat("MMM d, yyyy • HH:mm", Locale.getDefault()) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Meeting History",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        if (totalCount > 0) {
                            Text(
                                text = "$totalCount session${if (totalCount == 1) "" else "s"} recorded",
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
            OutlinedTextField(
                value = query,
                onValueChange = viewModel::onQueryChange,
                placeholder = { Text("Search by meeting or profile...") },
                leadingIcon = {
                    Icon(
                        Icons.Outlined.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { viewModel.onQueryChange("") }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(MeetingAlertSpacing.Xs))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(MeetingAlertSpacing.Xs)) {
                HistoryFilter.entries.forEach { f ->
                    FilterChip(
                        selected = activeFilter == f,
                        onClick = { viewModel.onFilterChange(f) },
                        label = {
                            Text(
                                when (f) {
                                    HistoryFilter.ALL -> "All"
                                    HistoryFilter.TODAY -> "Today"
                                    HistoryFilter.UNRESOLVED -> "Unresolved"
                                }
                            )
                        }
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
                            icon = Icons.Outlined.History,
                            title = "No Meeting History Yet",
                            message = "Completed and simulated meeting sessions will appear here with their mention timelines."
                        )
                    }
                }
                sessions.isEmpty() -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center
                    ) {
                        EmptyStateCard(
                            icon = Icons.Outlined.SearchOff,
                            title = "No Matching Sessions",
                            message = "No sessions match your current search or filter.",
                            actionLabel = "Clear Filters",
                            onAction = viewModel::clearFilters
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = MeetingAlertSpacing.Xl),
                        verticalArrangement = Arrangement.spacedBy(MeetingAlertSpacing.Sm)
                    ) {
                        items(sessions, key = { it.sessionId }) { session ->
                            SessionHistoryCard(
                                session = session,
                                dateLabel = dateFormat.format(Date(session.startedAtEpochMs)),
                                onOpen = { onOpenSession(session.sessionId) }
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
private fun SessionHistoryCard(
    session: MeetingSession,
    dateLabel: String,
    onOpen: () -> Unit
) {
    val isActive = session.endedAtEpochMs == null
    val durationLabel = session.endedAtEpochMs?.let { end ->
        val mins = ((end - session.startedAtEpochMs) / 60_000L).coerceAtLeast(1)
        "${mins}m"
    } ?: "Active"

    Card(
        onClick = onOpen,
        shape = RoundedCornerShape(16.dp),
        border = subtleCardBorder(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(MeetingAlertSpacing.Md)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = session.meetingTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(MeetingAlertSpacing.Xs))
                StatusDotPill(
                    label = if (isActive) "Active" else "Ended",
                    color = if (isActive) MeetingAlertColors.InfoBlue else MeetingAlertColors.PriorityLow
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SessionMetaPill(session.platform.displayLabel())
                SessionMetaPill(session.profileName)
                SessionMetaPill(durationLabel)
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "$dateLabel • ${session.monitoringHealth.displayLabel()}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(MeetingAlertSpacing.Sm))
            HorizontalDivider(color = MeetingAlertColors.ObsidianDivider)
            Spacer(modifier = Modifier.height(MeetingAlertSpacing.Xs))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(MeetingAlertSpacing.Md)) {
                    MiniStat("Mentions", session.mentionCount)
                    MiniStat("Ack", session.acknowledgedCount)
                    MiniStat("Resolved", session.resolvedCount)
                }
                Icon(
                    imageVector = Icons.Outlined.ChevronRight,
                    contentDescription = "Open session details",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SessionDetailScreen(
    onBack: () -> Unit,
    viewModel: SessionDetailViewModel = hiltViewModel()
) {
    val session by viewModel.session.collectAsStateWithLifecycle()
    val events by viewModel.events.collectAsStateWithLifecycle()
    val dateFormat = remember { SimpleDateFormat("MMM d, yyyy • HH:mm", Locale.getDefault()) }
    val timeFormat = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = session?.meetingTitle ?: "Session Details",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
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
            session?.let { s ->
                item {
                    val isActive = s.endedAtEpochMs == null
                    val durationLabel = s.endedAtEpochMs?.let { end ->
                        val mins = ((end - s.startedAtEpochMs) / 60_000L).coerceAtLeast(1)
                        "${mins}m"
                    } ?: "Active"

                    Card(
                        shape = RoundedCornerShape(16.dp),
                        border = subtleCardBorder(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(MeetingAlertSpacing.Md)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = s.platform.displayLabel(),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MeetingAlertColors.LavenderAccent
                                )
                                StatusDotPill(
                                    label = if (isActive) "Active" else "Completed",
                                    color = if (isActive) MeetingAlertColors.InfoBlue else MeetingAlertColors.SuccessGreen
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = s.meetingTitle,
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "${dateFormat.format(Date(s.startedAtEpochMs))} • $durationLabel",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(MeetingAlertSpacing.Xs))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                SessionMetaPill(s.profileName)
                                SessionMetaPill(s.monitoringHealth.displayLabel())
                            }
                            Spacer(modifier = Modifier.height(MeetingAlertSpacing.Md))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(MeetingAlertSpacing.Xs)
                            ) {
                                StatTile("Mentions", events.size, MeetingAlertColors.PrimaryViolet, Modifier.weight(1f))
                                StatTile("Ack", s.acknowledgedCount, MeetingAlertColors.InfoBlue, Modifier.weight(1f))
                                StatTile("Resolved", s.resolvedCount, MeetingAlertColors.SuccessGreen, Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(MeetingAlertSpacing.Xxs))
                SectionHeader(title = "Mention Timeline")
            }

            if (events.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Outlined.NotificationsNone,
                        title = "No Mentions Recorded",
                        message = "No matching keywords were detected during this session."
                    )
                }
            } else {
                items(events, key = { it.eventId }) { event ->
                    SessionEventCard(
                        event = event,
                        timestampLabel = timeFormat.format(Date(event.detectedAtEpochMs))
                    )
                }
            }
        }
    }
}

@Composable
private fun SessionEventCard(
    event: MentionEvent,
    timestampLabel: String
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        border = subtleCardBorder(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(modifier = Modifier.height(IntrinsicSize.Min)) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(event.priority.color())
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(MeetingAlertSpacing.Md),
                verticalArrangement = Arrangement.spacedBy(4.dp)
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
                event.captionContext?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = "${event.category.name.toTitleLabel()} • ${event.confidenceScore}% confidence • $timestampLabel",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SessionMetaPill(label: String) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun MiniStat(label: String, count: Int) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
