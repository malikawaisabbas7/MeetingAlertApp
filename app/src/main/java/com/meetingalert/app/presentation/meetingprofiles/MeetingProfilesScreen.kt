package com.meetingalert.app.presentation.meetingprofiles

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderSpecial
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.meetingalert.app.core.designsystem.ConfirmActionDialog
import com.meetingalert.app.core.designsystem.EmptyStateCard
import com.meetingalert.app.core.designsystem.MeetingAlertColors
import com.meetingalert.app.core.designsystem.MeetingAlertSpacing
import com.meetingalert.app.core.designsystem.PriorityBadge
import com.meetingalert.app.core.designsystem.StatusDotPill
import com.meetingalert.app.core.designsystem.subtleCardBorder
import com.meetingalert.app.domain.model.AlertPriority
import com.meetingalert.app.domain.model.Keyword
import com.meetingalert.app.domain.model.KeywordCategory
import com.meetingalert.app.domain.model.MatchingMode
import com.meetingalert.app.domain.model.MeetingProfile
import com.meetingalert.app.domain.repository.AuthRepository
import com.meetingalert.app.domain.repository.MeetingProfileRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MeetingProfilesViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val repository: MeetingProfileRepository
) : ViewModel() {

    val profiles: StateFlow<List<MeetingProfile>> = authRepository.currentUser
        .filterNotNull()
        .flatMapLatest { user -> repository.observeProfiles(user.userId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    fun saveProfile(
        existing: MeetingProfile?,
        name: String,
        description: String,
        topic: String,
        participantName: String,
        aliases: List<String>,
        identifier: String,
        expectedContribution: String,
        priority: AlertPriority
    ) {
        if (name.isBlank()) {
            _error.value = "Profile name is required."
            return
        }
        viewModelScope.launch {
            val user = authRepository.currentUser.filterNotNull().first()
            val profile = (existing ?: MeetingProfile(
                profileId = "prof_${UUID.randomUUID()}",
                userId = user.userId,
                name = name.trim()
            )).copy(
                name = name.trim(),
                description = description.trim(),
                meetingTopic = topic.trim(),
                participantName = participantName.trim(),
                aliases = aliases,
                identifier = identifier.trim(),
                expectedContribution = expectedContribution.trim(),
                defaultPriority = priority
            )
            repository.saveProfile(profile)
        }
    }

    fun activate(profile: MeetingProfile) {
        viewModelScope.launch {
            repository.setActiveProfile(profile.userId, profile.profileId)
        }
    }

    fun clearActive(profile: MeetingProfile) {
        viewModelScope.launch {
            repository.clearActiveProfile(profile.userId)
        }
    }

    fun toggleEnabled(profile: MeetingProfile, enabled: Boolean) {
        viewModelScope.launch {
            repository.setProfileEnabled(profile.profileId, enabled)
        }
    }

    fun duplicate(profile: MeetingProfile) {
        viewModelScope.launch {
            repository.duplicateProfile(profile.profileId)
        }
    }

    fun delete(profile: MeetingProfile) {
        viewModelScope.launch {
            repository.deleteProfile(profile.profileId)
        }
    }

    fun createFromPreset(preset: ProfilePreset) {
        viewModelScope.launch {
            val user = authRepository.currentUser.filterNotNull().first()
            val profileId = "prof_${UUID.randomUUID()}"
            val profile = MeetingProfile(
                profileId = profileId,
                userId = user.userId,
                name = preset.name,
                description = preset.description,
                meetingTopic = preset.topic,
                expectedContribution = preset.contribution,
                defaultPriority = preset.priority,
                isEnabled = true,
                isActive = true
            )
            repository.saveProfile(profile)
            repository.setActiveProfile(user.userId, profileId)
            preset.keywords.forEach { (value, category, mode, priority) ->
                repository.saveKeyword(
                    Keyword(
                        keywordId = "kw_${UUID.randomUUID()}",
                        profileId = profileId,
                        value = value,
                        category = category,
                        matchingMode = mode,
                        priority = priority
                    )
                )
            }
        }
    }
}

data class ProfilePreset(
    val name: String,
    val description: String,
    val topic: String,
    val contribution: String,
    val priority: AlertPriority,
    val keywords: List<PresetKeyword>
)

data class PresetKeyword(
    val value: String,
    val category: KeywordCategory,
    val mode: MatchingMode,
    val priority: AlertPriority
)

private val starterPresets = listOf(
    ProfilePreset(
        name = "University Presentation",
        description = "Lectures, viva, and project presentations",
        topic = "Android Application Development",
        contribution = "Present project demo and answer questions",
        priority = AlertPriority.CRITICAL,
        keywords = listOf(
            PresetKeyword("next presenter", KeywordCategory.PHRASE, MatchingMode.PHRASE, AlertPriority.HIGH),
            PresetKeyword("please explain", KeywordCategory.PHRASE, MatchingMode.PHRASE, AlertPriority.CRITICAL),
            PresetKeyword("Android", KeywordCategory.TOPIC, MatchingMode.CASE_INSENSITIVE, AlertPriority.MEDIUM)
        )
    ),
    ProfilePreset(
        name = "Software Team Standup",
        description = "Sprint planning, standups, and engineering reviews",
        topic = "Sprint Tasks & Blockers",
        contribution = "Share progress update and blockers",
        priority = AlertPriority.HIGH,
        keywords = listOf(
            PresetKeyword("status update", KeywordCategory.PHRASE, MatchingMode.PHRASE, AlertPriority.HIGH),
            PresetKeyword("assigned to", KeywordCategory.PHRASE, MatchingMode.PHRASE, AlertPriority.HIGH),
            PresetKeyword("blocker", KeywordCategory.TECHNICAL_TERM, MatchingMode.CASE_INSENSITIVE, AlertPriority.MEDIUM)
        )
    ),
    ProfilePreset(
        name = "Client Discussion",
        description = "Client syncs and deliverable reviews",
        topic = "Project Deliverables",
        contribution = "Clarify requirements and timelines",
        priority = AlertPriority.HIGH,
        keywords = listOf(
            PresetKeyword("deliverable", KeywordCategory.PROJECT, MatchingMode.CASE_INSENSITIVE, AlertPriority.HIGH),
            PresetKeyword("timeline", KeywordCategory.TOPIC, MatchingMode.CASE_INSENSITIVE, AlertPriority.MEDIUM),
            PresetKeyword("question for", KeywordCategory.PHRASE, MatchingMode.PHRASE, AlertPriority.HIGH)
        )
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MeetingProfilesScreen(
    @Suppress("UNUSED_PARAMETER") onBack: () -> Unit,
    onOpenKeywords: (String) -> Unit,
    viewModel: MeetingProfilesViewModel = hiltViewModel()
) {
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    var editingProfile by remember { mutableStateOf<MeetingProfile?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var deletingProfile by remember { mutableStateOf<MeetingProfile?>(null) }
    var clearingProfile by remember { mutableStateOf<MeetingProfile?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    var pendingFeedback by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(pendingFeedback) {
        pendingFeedback?.let {
            snackbarHostState.showSnackbar(it)
            pendingFeedback = null
        }
    }

    LaunchedEffect(error) {
        error?.let { snackbarHostState.showSnackbar(it) }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Meeting Profiles",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                },
                actions = {
                    IconButton(
                        onClick = {
                            editingProfile = null
                            showEditor = true
                        },
                        modifier = Modifier.padding(end = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = "New Profile",
                            tint = MeetingAlertColors.LavenderAccent
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->
        if (profiles.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = MeetingAlertSpacing.Md, vertical = MeetingAlertSpacing.Sm),
                verticalArrangement = Arrangement.Center
            ) {
                EmptyStateCard(
                    icon = Icons.Outlined.FolderSpecial,
                    title = "No Meeting Profiles Yet",
                    message = "Start with a 1-tap template below or create a custom profile.",
                    actionLabel = "Create Custom Profile",
                    onAction = {
                        editingProfile = null
                        showEditor = true
                    }
                )
                Spacer(modifier = Modifier.height(MeetingAlertSpacing.Lg))
                Text(
                    text = "1-Tap Starter Templates",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(MeetingAlertSpacing.Xs))
                starterPresets.forEach { preset ->
                    Card(
                        onClick = { viewModel.createFromPreset(preset) },
                        shape = RoundedCornerShape(16.dp),
                        border = subtleCardBorder(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        Column(modifier = Modifier.padding(MeetingAlertSpacing.Md)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(preset.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                PriorityBadge(preset.priority)
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                preset.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(
                    start = MeetingAlertSpacing.Md,
                    end = MeetingAlertSpacing.Md,
                    top = MeetingAlertSpacing.Xs,
                    bottom = MeetingAlertSpacing.Lg
                ),
                verticalArrangement = Arrangement.spacedBy(MeetingAlertSpacing.Sm)
            ) {
                items(profiles, key = { it.profileId }) { profile ->
                    MeetingProfileCard(
                        profile = profile,
                        onActivate = { viewModel.activate(profile) },
                        onClearActive = { clearingProfile = profile },
                        onToggleEnabled = { viewModel.toggleEnabled(profile, it) },
                        onManageKeywords = { onOpenKeywords(profile.profileId) },
                        onEdit = {
                            editingProfile = profile
                            showEditor = true
                        },
                        onDuplicate = { viewModel.duplicate(profile) },
                        onDelete = { deletingProfile = profile }
                    )
                }
            }
        }
    }

    if (showEditor) {
        ProfileEditorDialog(
            initial = editingProfile,
            onDismiss = { showEditor = false },
            onSave = { name, desc, topic, participant, aliases, id, contrib, priority ->
                viewModel.saveProfile(editingProfile, name, desc, topic, participant, aliases, id, contrib, priority)
                showEditor = false
            }
        )
    }

    clearingProfile?.let { target ->
        ConfirmActionDialog(
            title = "Clear Active Profile",
            message = "Deselect \"${target.name}\" from the Dashboard? The profile, its enabled setting, and all its keywords will be preserved.",
            confirmLabel = "Clear Active",
            onConfirm = {
                viewModel.clearActive(target)
                clearingProfile = null
                pendingFeedback = "Active profile cleared. Keywords are preserved."
            },
            onDismiss = { clearingProfile = null }
        )
    }

    deletingProfile?.let { target ->
        ConfirmActionDialog(
            title = "Delete Profile",
            message = "Delete \"${target.name}\" and all its keywords?",
            confirmLabel = "Delete",
            onConfirm = {
                viewModel.delete(target)
                deletingProfile = null
            },
            onDismiss = { deletingProfile = null }
        )
    }
}

@Composable
private fun MeetingProfileCard(
    profile: MeetingProfile,
    onActivate: () -> Unit,
    onClearActive: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onManageKeywords: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    val (stateLabel, stateColor, cardBorder) = when {
        profile.isActive && profile.isEnabled -> Triple(
            "Active",
            MeetingAlertColors.SuccessGreen,
            BorderStroke(1.dp, MeetingAlertColors.PrimaryViolet.copy(alpha = 0.50f))
        )
        profile.isActive && !profile.isEnabled -> Triple(
            "Active • Paused",
            MeetingAlertColors.WarningAmber,
            BorderStroke(1.dp, MeetingAlertColors.WarningAmber.copy(alpha = 0.45f))
        )
        !profile.isActive && profile.isEnabled -> Triple(
            "Ready",
            MeetingAlertColors.InfoBlue,
            subtleCardBorder()
        )
        else -> Triple(
            "Paused",
            MeetingAlertColors.PriorityLow,
            subtleCardBorder()
        )
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        border = cardBorder,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(MeetingAlertSpacing.Md)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusDotPill(label = stateLabel, color = stateColor)
                Switch(
                    checked = profile.isEnabled,
                    onCheckedChange = onToggleEnabled
                )
            }

            Spacer(modifier = Modifier.height(MeetingAlertSpacing.Xs))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = profile.name,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(MeetingAlertSpacing.Xs))
                PriorityBadge(profile.defaultPriority)
            }

            if (profile.meetingTopic.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Topic: ${profile.meetingTopic}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (profile.expectedContribution.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Expected: ${profile.expectedContribution}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(MeetingAlertSpacing.Sm))
            HorizontalDivider(color = MeetingAlertColors.ObsidianDivider)
            Spacer(modifier = Modifier.height(MeetingAlertSpacing.Xs))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(MeetingAlertSpacing.Xxs)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onManageKeywords,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        border = subtleCardBorder()
                    ) {
                        Icon(
                            Icons.Outlined.Tag,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MeetingAlertColors.LavenderAccent
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Keywords", style = MaterialTheme.typography.labelLarge)
                    }

                    if (profile.isActive) {
                        TextButton(
                            onClick = onClearActive,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                Icons.Outlined.RemoveCircleOutline,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                "Clear Active",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        TextButton(
                            onClick = onActivate,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                Icons.Outlined.CheckCircle,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MeetingAlertColors.PrimaryViolet
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                "Set Active",
                                style = MaterialTheme.typography.labelLarge,
                                color = MeetingAlertColors.PrimaryViolet
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onEdit, modifier = Modifier.size(40.dp)) {
                        Icon(
                            Icons.Outlined.Edit,
                            contentDescription = "Edit profile",
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDuplicate, modifier = Modifier.size(40.dp)) {
                        Icon(
                            Icons.Outlined.ContentCopy,
                            contentDescription = "Duplicate profile",
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(40.dp)) {
                        Icon(
                            Icons.Outlined.Delete,
                            contentDescription = "Delete profile",
                            modifier = Modifier.size(18.dp),
                            tint = MeetingAlertColors.PriorityCritical.copy(alpha = 0.90f)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileEditorDialog(
    initial: MeetingProfile?,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, List<String>, String, String, AlertPriority) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var description by remember { mutableStateOf(initial?.description.orEmpty()) }
    var topic by remember { mutableStateOf(initial?.meetingTopic.orEmpty()) }
    var participant by remember { mutableStateOf(initial?.participantName.orEmpty()) }
    var aliases by remember { mutableStateOf(initial?.aliases ?: emptyList()) }
    var aliasInput by remember { mutableStateOf("") }
    var identifier by remember { mutableStateOf(initial?.identifier.orEmpty()) }
    var contribution by remember { mutableStateOf(initial?.expectedContribution.orEmpty()) }
    var priority by remember { mutableStateOf(initial?.defaultPriority ?: AlertPriority.HIGH) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New Meeting Profile" else "Edit Meeting Profile") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Profile Name *") }, singleLine = true)
                OutlinedTextField(value = topic, onValueChange = { topic = it }, label = { Text("Meeting Topic") }, singleLine = true)
                OutlinedTextField(value = participant, onValueChange = { participant = it }, label = { Text("Participant Name") }, singleLine = true)
                val addPendingAlias = {
                    val clean = aliasInput.trim()
                    if (clean.isNotBlank() && aliases.none { it.equals(clean, ignoreCase = true) }) {
                        aliases = aliases + clean
                    }
                    aliasInput = ""
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = aliasInput,
                        onValueChange = { aliasInput = it },
                        label = { Text("Add Alias") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { addPendingAlias() }),
                        modifier = Modifier.weight(1f)
                    )
                    FilledTonalIconButton(onClick = addPendingAlias) {
                        Icon(Icons.Outlined.Add, contentDescription = "Add alias")
                    }
                }
                if (aliases.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        aliases.forEach { alias ->
                            InputChip(
                                selected = false,
                                onClick = { aliases = aliases - alias },
                                label = { Text(alias) },
                                trailingIcon = { Icon(Icons.Outlined.Close, contentDescription = "Remove") }
                            )
                        }
                    }
                }
                OutlinedTextField(value = identifier, onValueChange = { identifier = it }, label = { Text("Roll No / Employee ID") }, singleLine = true)
                OutlinedTextField(value = contribution, onValueChange = { contribution = it }, label = { Text("Expected Contribution") })
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Description") })
                Text("Default Priority", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AlertPriority.entries.forEach { p ->
                        FilterChip(
                            selected = priority == p,
                            onClick = { priority = p },
                            label = { Text(p.name) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val clean = aliasInput.trim()
                    val finalAliases = if (clean.isNotBlank() && aliases.none { it.equals(clean, ignoreCase = true) }) {
                        aliases + clean
                    } else {
                        aliases
                    }
                    onSave(name, description, topic, participant, finalAliases, identifier, contribution, priority)
                },
                enabled = name.isNotBlank()
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
