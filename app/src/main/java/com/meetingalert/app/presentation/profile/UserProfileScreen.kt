package com.meetingalert.app.presentation.profile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Numbers
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.meetingalert.app.core.common.AppResult
import com.meetingalert.app.core.designsystem.MeetingAlertColors
import com.meetingalert.app.core.designsystem.MeetingAlertSpacing
import com.meetingalert.app.core.designsystem.SettingsGroupCard
import com.meetingalert.app.domain.model.UserProfile
import com.meetingalert.app.domain.repository.AuthRepository
import com.meetingalert.app.domain.repository.UserProfileRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class UserProfileUiState(
    val userId: String = "",
    val fullName: String = "",
    val preferredName: String = "",
    val aliases: List<String> = emptyList(),
    val rollNumber: String = "",
    val employeeId: String = "",
    val email: String = "",
    val isSaving: Boolean = false,
    val message: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class UserProfileViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val userProfileRepository: UserProfileRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(UserProfileUiState())
    val uiState: StateFlow<UserProfileUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val account = authRepository.currentUser.filterNotNull().first()
            _uiState.update { it.copy(userId = account.userId, email = account.email) }
            userProfileRepository.observeUserProfile(account.userId).collect { profile ->
                if (profile != null) {
                    _uiState.update {
                        it.copy(
                            fullName = profile.fullName,
                            preferredName = profile.preferredName,
                            aliases = profile.aliases,
                            rollNumber = profile.rollNumber,
                            employeeId = profile.employeeId,
                            email = profile.email.ifBlank { account.email }
                        )
                    }
                }
            }
        }
    }

    fun updateFullName(v: String) = _uiState.update { it.copy(fullName = v) }
    fun updatePreferredName(v: String) = _uiState.update { it.copy(preferredName = v) }
    fun updateRollNumber(v: String) = _uiState.update { it.copy(rollNumber = v) }
    fun updateEmployeeId(v: String) = _uiState.update { it.copy(employeeId = v) }
    fun updateEmail(v: String) = _uiState.update { it.copy(email = v) }

    fun addAlias(alias: String) {
        val clean = alias.trim()
        if (clean.isBlank()) return
        _uiState.update { state ->
            if (state.aliases.any { it.equals(clean, ignoreCase = true) }) state
            else state.copy(aliases = state.aliases + clean)
        }
    }

    fun removeAlias(alias: String) {
        _uiState.update { it.copy(aliases = it.aliases - alias) }
    }

    fun save() {
        val state = _uiState.value
        if (state.fullName.isBlank()) {
            _uiState.update { it.copy(message = "Full name is required.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            val profile = UserProfile(
                userId = state.userId,
                fullName = state.fullName.trim(),
                preferredName = state.preferredName.trim(),
                aliases = state.aliases,
                rollNumber = state.rollNumber.trim(),
                employeeId = state.employeeId.trim(),
                email = state.email.trim()
            )
            when (val res = userProfileRepository.saveUserProfile(profile)) {
                is AppResult.Success -> _uiState.update { it.copy(isSaving = false, message = "Profile saved.") }
                is AppResult.Error -> _uiState.update { it.copy(isSaving = false, message = res.message) }
            }
        }
    }

    fun clearOptionalFields() {
        _uiState.update {
            it.copy(preferredName = "", aliases = emptyList(), rollNumber = "", employeeId = "")
        }
    }

    fun consumeMessage() = _uiState.update { it.copy(message = null) }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun UserProfileScreen(
    onBack: () -> Unit,
    viewModel: UserProfileViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var aliasInput by remember { mutableStateOf("") }
    var attemptedSave by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeMessage()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "User Profile",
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
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = MeetingAlertSpacing.Md)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(MeetingAlertSpacing.Sm)
        ) {
            // Obsidian Profile Header Card with Iris initials avatar
            SettingsGroupCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(MeetingAlertSpacing.Md),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val initials = remember(state.fullName, state.email) {
                        profileInitials(state.fullName, state.email)
                    }
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(MeetingAlertColors.IrisContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = initials,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MeetingAlertColors.LavenderAccent
                        )
                    }
                    Spacer(modifier = Modifier.width(MeetingAlertSpacing.Md))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.fullName.ifBlank { "Complete your profile" },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = state.email.ifBlank { "Add your personal identifiers below" },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Identity section
            ProfileSectionLabel("Identity")
            SettingsGroupCard {
                Column(
                    modifier = Modifier.padding(MeetingAlertSpacing.Md),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = state.fullName,
                        onValueChange = {
                            viewModel.updateFullName(it)
                            if (it.isNotBlank()) attemptedSave = false
                        },
                        label = { Text("Full Name *") },
                        leadingIcon = { Icon(Icons.Outlined.Person, contentDescription = null) },
                        isError = attemptedSave && state.fullName.isBlank(),
                        supportingText = if (attemptedSave && state.fullName.isBlank()) {
                            { Text("Full name is required.") }
                        } else null,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = state.preferredName,
                        onValueChange = viewModel::updatePreferredName,
                        label = { Text("Preferred Name / First Name") },
                        supportingText = { Text("Optional shorter name spoken in meetings") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = state.email,
                        onValueChange = viewModel::updateEmail,
                        label = { Text("Email") },
                        leadingIcon = { Icon(Icons.Outlined.Email, contentDescription = null) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Meeting identifiers section
            ProfileSectionLabel("Meeting Identifiers")
            SettingsGroupCard {
                Column(
                    modifier = Modifier.padding(MeetingAlertSpacing.Md),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Only fill identifiers you want monitored during meetings.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = state.rollNumber,
                        onValueChange = viewModel::updateRollNumber,
                        label = { Text("Roll Number (Optional)") },
                        leadingIcon = { Icon(Icons.Outlined.Numbers, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = state.employeeId,
                        onValueChange = viewModel::updateEmployeeId,
                        label = { Text("Employee ID (Optional)") },
                        leadingIcon = { Icon(Icons.Outlined.Badge, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Aliases section
            ProfileSectionLabel("Aliases & Nicknames")
            SettingsGroupCard {
                Column(
                    modifier = Modifier.padding(MeetingAlertSpacing.Md),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Add nicknames or alternate spellings people use to address you.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = aliasInput,
                            onValueChange = { aliasInput = it },
                            label = { Text("Add Alias / Nickname") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    if (aliasInput.isNotBlank()) {
                                        viewModel.addAlias(aliasInput)
                                        aliasInput = ""
                                    }
                                }
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalIconButton(
                            onClick = {
                                viewModel.addAlias(aliasInput)
                                aliasInput = ""
                            },
                            enabled = aliasInput.isNotBlank(),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MeetingAlertColors.IrisContainer,
                                contentColor = MeetingAlertColors.LavenderAccent
                            ),
                            modifier = Modifier.size(MeetingAlertSpacing.MinTouchTarget)
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = "Add alias")
                        }
                    }

                    if (state.aliases.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            state.aliases.forEach { alias ->
                                InputChip(
                                    selected = false,
                                    onClick = { viewModel.removeAlias(alias) },
                                    label = { Text(alias) },
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = "Remove alias",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    colors = InputChipDefaults.inputChipColors(
                                        containerColor = MeetingAlertColors.ObsidianSurfaceElevated,
                                        labelColor = MaterialTheme.colorScheme.onSurface,
                                        trailingIconColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    border = BorderStroke(1.dp, MeetingAlertColors.ObsidianBorder)
                                )
                            }
                        }
                    } else {
                        Text(
                            text = "No aliases added yet.",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = {
                    attemptedSave = true
                    viewModel.save()
                },
                enabled = !state.isSaving,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MeetingAlertColors.PrimaryViolet,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(MeetingAlertSpacing.MinTouchTarget)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Save,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (state.isSaving) "Saving..." else "Save Profile",
                    fontWeight = FontWeight.SemiBold
                )
            }
            OutlinedButton(
                onClick = viewModel::clearOptionalFields,
                enabled = !state.isSaving,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(MeetingAlertSpacing.MinTouchTarget)
            ) {
                Text("Clear Optional Identifiers", fontWeight = FontWeight.Medium)
            }
            Spacer(modifier = Modifier.height(MeetingAlertSpacing.Md))
        }
    }
}

@Composable
private fun ProfileSectionLabel(title: String) {
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MeetingAlertColors.LavenderAccent,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = MeetingAlertSpacing.Xs, start = 4.dp)
    )
}

private fun profileInitials(fullName: String, email: String): String {
    val source = fullName.takeIf { it.isNotBlank() }
        ?: email.substringBefore("@").takeIf { it.isNotBlank() }
        ?: "MA"
    val parts = source.trim().split(Regex("\\s+|[._-]+")).filter { it.isNotBlank() }
    return when {
        parts.size >= 2 -> "${parts[0].first()}${parts[1].first()}".uppercase()
        parts.size == 1 && parts[0].length >= 2 -> parts[0].take(2).uppercase()
        else -> parts.firstOrNull()?.take(1)?.uppercase() ?: "MA"
    }
}
