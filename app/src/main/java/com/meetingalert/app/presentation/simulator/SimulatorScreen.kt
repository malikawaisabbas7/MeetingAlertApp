package com.meetingalert.app.presentation.simulator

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.meetingalert.app.core.designsystem.MeetingAlertColors
import com.meetingalert.app.core.designsystem.MeetingAlertSpacing
import com.meetingalert.app.core.designsystem.StatusDotPill
import com.meetingalert.app.core.designsystem.subtleCardBorder
import com.meetingalert.app.domain.detection.CaptionDetectionEngine
import com.meetingalert.app.domain.model.AlertPriority
import com.meetingalert.app.domain.model.AlertStatus
import com.meetingalert.app.domain.model.EventSource
import com.meetingalert.app.domain.model.Keyword
import com.meetingalert.app.domain.model.KeywordCategory
import com.meetingalert.app.domain.model.MatchingMode
import com.meetingalert.app.domain.model.MeetingPlatform
import com.meetingalert.app.domain.model.MeetingSession
import com.meetingalert.app.domain.model.MentionEvent
import com.meetingalert.app.domain.model.MonitoringStatus
import com.meetingalert.app.domain.repository.AlertSettingsRepository
import com.meetingalert.app.domain.repository.AuthRepository
import com.meetingalert.app.domain.repository.MeetingProfileRepository
import com.meetingalert.app.domain.repository.MeetingSessionRepository
import com.meetingalert.app.domain.repository.MentionEventRepository
import com.meetingalert.app.domain.usecase.EvaluateCaptionUseCase
import com.meetingalert.app.notifications.AlertNotificationManager
import com.meetingalert.app.notifications.AlertRepetitionScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

data class SimulatorScenario(
    val id: Int,
    val title: String,
    val caption: String,
    val expectedNote: String
)

@HiltViewModel
class SimulatorViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val meetingProfileRepository: MeetingProfileRepository,
    private val sessionRepository: MeetingSessionRepository,
    private val eventRepository: MentionEventRepository,
    private val settingsRepository: AlertSettingsRepository,
    private val evaluateCaption: EvaluateCaptionUseCase,
    private val notificationManager: AlertNotificationManager,
    private val repetitionScheduler: AlertRepetitionScheduler
) : ViewModel() {

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage

    val scenarios = listOf(
        SimulatorScenario(1, "User's Name Mentioned", "I think Awais worked on that module.", "Name match"),
        SimulatorScenario(2, "Roll Number Mentioned", "Roll number 12345, please verify your submission.", "Identifier match"),
        SimulatorScenario(3, "Presentation Topic Discussed", "Next up is Android Application Development.", "Topic discussion"),
        SimulatorScenario(4, "Direct Request to Speak", "Awais, please explain your Android application development project.", "CRITICAL direct request"),
        SimulatorScenario(5, "Irrelevant Keyword", "Let's schedule lunch after the standup.", "Should produce 0 matches"),
        SimulatorScenario(6, "Duplicate Caption", "Awais, please explain your Android application development project.", "Deduped if triggered within 15s"),
        SimulatorScenario(7, "Multiple Mentions", "Awais and roll number 12345 on Project Explanation.", "Multiple keyword outcomes"),
        SimulatorScenario(8, "High-Priority Event", "Can you share an update on Project Explanation?", "HIGH priority"),
        SimulatorScenario(9, "Medium-Priority Event", "Android architecture is evolving quickly.", "MEDIUM priority"),
        SimulatorScenario(10, "Low-Priority Event", "General notes about sprint backlog.", "LOW priority")
    )

    private val sampleKeywords = listOf(
        Keyword("sim_kw_1", "sim_prof", "Awais", KeywordCategory.NAME, MatchingMode.FUZZY, AlertPriority.HIGH),
        Keyword("sim_kw_2", "sim_prof", "12345", KeywordCategory.IDENTIFIER, MatchingMode.EXACT, AlertPriority.HIGH),
        Keyword("sim_kw_3", "sim_prof", "Android Application Development", KeywordCategory.TOPIC, MatchingMode.CASE_INSENSITIVE, AlertPriority.MEDIUM),
        Keyword("sim_kw_4", "sim_prof", "Project Explanation", KeywordCategory.PHRASE, MatchingMode.PHRASE, AlertPriority.HIGH),
        Keyword("sim_kw_5", "sim_prof", "Android", KeywordCategory.TECHNICAL_TERM, MatchingMode.CASE_INSENSITIVE, AlertPriority.MEDIUM),
        Keyword("sim_kw_6", "sim_prof", "sprint backlog", KeywordCategory.CUSTOM, MatchingMode.CASE_INSENSITIVE, AlertPriority.LOW)
    )

    fun runCaption(caption: String) {
        viewModelScope.launch {
            val user = authRepository.currentUser.filterNotNull().first()
            val activeProfile = meetingProfileRepository.observeActiveProfile(user.userId).first()
            if (activeProfile == null) {
                _statusMessage.value = "No active meeting profile selected. Select and enable a profile to simulate alerts."
                return@launch
            }
            if (!activeProfile.isEnabled) {
                _statusMessage.value = "Monitoring is paused for '${activeProfile.name}'. Enable the profile to simulate alerts."
                return@launch
            }
            val profileKeywords = meetingProfileRepository.observeKeywords(activeProfile.profileId).first()
            val keywordsToUse = profileKeywords.ifEmpty { sampleKeywords }
            val usingActiveProfile = profileKeywords.isNotEmpty()

            val outcomes = evaluateCaption(caption, keywordsToUse)
            if (outcomes.isEmpty()) {
                _statusMessage.value = "No new match (irrelevant or duplicate within 15s window)."
                return@launch
            }

            val profileId = if (usingActiveProfile) activeProfile.profileId else "sim_prof"
            val profileName = if (usingActiveProfile) activeProfile.name else "Simulator Sample Profile"
            val sessionId = "sim_session_${user.userId}"
            val existingSession = sessionRepository.observeSession(sessionId).first()
            sessionRepository.saveSession(
                existingSession?.copy(
                    profileId = profileId,
                    profileName = profileName
                ) ?: MeetingSession(
                    sessionId = sessionId,
                    userId = user.userId,
                    profileId = profileId,
                    profileName = profileName,
                    meetingTitle = "Simulated Meeting Session",
                    platform = MeetingPlatform.SIMULATOR,
                    startedAtEpochMs = System.currentTimeMillis(),
                    monitoringHealth = MonitoringStatus.EXTENSION_NOT_INSTALLED
                )
            )

            val settings = settingsRepository.getSettings(user.userId)
            outcomes.forEach { outcome ->
                val event = MentionEvent(
                    eventId = "sim_evt_${UUID.randomUUID()}",
                    userId = user.userId,
                    sessionId = sessionId,
                    profileId = profileId,
                    platform = MeetingPlatform.SIMULATOR,
                    matchedKeyword = outcome.keyword.value,
                    category = outcome.category,
                    priority = outcome.priority,
                    confidenceScore = outcome.confidenceScore,
                    captionContext = if (settings.retainCaptionContext) caption else null,
                    status = AlertStatus.ALERTING,
                    source = EventSource.ANDROID_SIMULATOR
                )
                eventRepository.recordEvent(event)
                notificationManager.showMentionAlert(event, settings, attempt = 1)
                repetitionScheduler.scheduleNextRepetition(event.eventId, settings.repeatIntervalSeconds)
            }
            val sourceLabel = if (usingActiveProfile) "active profile '${activeProfile.name}'" else "sample keywords"
            _statusMessage.value = "Generated ${outcomes.size} alert(s) using $sourceLabel."
        }
    }

    fun consumeMessage() {
        _statusMessage.value = null
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SimulatorScreen(
    onBack: () -> Unit,
    viewModel: SimulatorViewModel = hiltViewModel()
) {
    val message by viewModel.statusMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var customCaption by remember { mutableStateOf("") }

    LaunchedEffect(message) {
        message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeMessage()
        }
    }

    Scaffold(
        containerColor = MeetingAlertColors.ObsidianBg,
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(MeetingAlertSpacing.Xs)
                    ) {
                        Text(
                            text = "Event Simulator",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        StatusDotPill(
                            label = "Debug",
                            color = MeetingAlertColors.WarningAmber
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Back",
                            tint = MeetingAlertColors.ObsidianTextPrimary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MeetingAlertColors.ObsidianBg,
                    titleContentColor = MeetingAlertColors.ObsidianTextPrimary
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = MeetingAlertSpacing.Md),
            verticalArrangement = Arrangement.spacedBy(MeetingAlertSpacing.Sm)
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MeetingAlertColors.WarningAmber.copy(alpha = 0.35f)),
                    colors = CardDefaults.cardColors(
                        containerColor = MeetingAlertColors.WarningAmber.copy(alpha = 0.08f)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.BugReport,
                            contentDescription = null,
                            tint = MeetingAlertColors.WarningAmber,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Debug-Only Testing Tool: Simulates caption input through the domain detection engine. Not real Google Meet monitoring.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MeetingAlertColors.ObsidianTextPrimary
                        )
                    }
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    border = subtleCardBorder(),
                    colors = CardDefaults.cardColors(containerColor = MeetingAlertColors.ObsidianSurface)
                ) {
                    Column(
                        modifier = Modifier.padding(MeetingAlertSpacing.Md),
                        verticalArrangement = Arrangement.spacedBy(MeetingAlertSpacing.Sm)
                    ) {
                        Text(
                            text = "CUSTOM CAPTION",
                            style = MaterialTheme.typography.labelSmall,
                            color = MeetingAlertColors.LavenderAccent,
                            fontWeight = FontWeight.Bold
                        )
                        OutlinedTextField(
                            value = customCaption,
                            onValueChange = { customCaption = it },
                            label = { Text("Custom Simulated Caption") },
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MeetingAlertColors.ObsidianSurfaceElevated,
                                unfocusedContainerColor = MeetingAlertColors.ObsidianSurfaceElevated,
                                focusedBorderColor = MeetingAlertColors.PrimaryViolet,
                                unfocusedBorderColor = MeetingAlertColors.ObsidianBorder,
                                focusedLabelColor = MeetingAlertColors.LavenderAccent,
                                unfocusedLabelColor = MeetingAlertColors.ObsidianTextSecondary,
                                cursorColor = MeetingAlertColors.PrimaryViolet
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = { viewModel.runCaption(customCaption) },
                            enabled = customCaption.isNotBlank(),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MeetingAlertColors.PrimaryViolet,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(MeetingAlertSpacing.MinTouchTarget)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Evaluate Custom Caption", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            item {
                Text(
                    text = "TEST SCENARIOS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MeetingAlertColors.LavenderAccent,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = MeetingAlertSpacing.Xxs, start = 4.dp)
                )
            }

            items(viewModel.scenarios, key = { it.id }) { scenario ->
                val accentColor = when {
                    scenario.expectedNote.contains("CRITICAL", ignoreCase = true) -> MeetingAlertColors.PriorityCritical
                    scenario.expectedNote.contains("HIGH", ignoreCase = true) -> MeetingAlertColors.PriorityHigh
                    scenario.expectedNote.contains("MEDIUM", ignoreCase = true) -> MeetingAlertColors.PriorityMedium
                    scenario.expectedNote.contains("LOW", ignoreCase = true) -> MeetingAlertColors.PriorityLow
                    scenario.expectedNote.contains("0 matches", ignoreCase = true) -> MeetingAlertColors.ObsidianTextSecondary
                    else -> MeetingAlertColors.LavenderAccent
                }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    border = subtleCardBorder(),
                    colors = CardDefaults.cardColors(containerColor = MeetingAlertColors.ObsidianSurface)
                ) {
                    Column(
                        modifier = Modifier.padding(MeetingAlertSpacing.Md),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "${scenario.id}. ${scenario.title}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MeetingAlertColors.ObsidianTextPrimary
                        )
                        Text(
                            text = "\"${scenario.caption}\"",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MeetingAlertColors.ObsidianTextSecondary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SimulatorExpectedPill(
                                label = scenario.expectedNote,
                                color = accentColor,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            OutlinedButton(
                                onClick = { viewModel.runCaption(scenario.caption) },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MeetingAlertColors.ObsidianBorder)
                            ) {
                                Text(
                                    text = "Trigger",
                                    color = MeetingAlertColors.LavenderAccent,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(MeetingAlertSpacing.Md)) }
        }
    }
}

@Composable
private fun SimulatorExpectedPill(
    label: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    // Allows long expected-note labels (e.g. Scenario 6) to wrap cleanly without clipping at narrow widths.
    Surface(
        modifier = modifier,
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.30f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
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
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
