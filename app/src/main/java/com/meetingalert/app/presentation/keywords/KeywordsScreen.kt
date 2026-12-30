package com.meetingalert.app.presentation.keywords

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.meetingalert.app.core.common.AppResult
import com.meetingalert.app.core.designsystem.ConfirmActionDialog
import com.meetingalert.app.core.designsystem.EmptyStateCard
import com.meetingalert.app.core.designsystem.MeetingAlertColors
import com.meetingalert.app.core.designsystem.MeetingAlertSpacing
import com.meetingalert.app.core.designsystem.PriorityBadge
import com.meetingalert.app.core.designsystem.displayLabel
import com.meetingalert.app.core.designsystem.subtleCardBorder
import com.meetingalert.app.domain.model.AlertPriority
import com.meetingalert.app.domain.model.Keyword
import com.meetingalert.app.domain.model.KeywordCategory
import com.meetingalert.app.domain.model.MatchingMode
import com.meetingalert.app.domain.repository.MeetingProfileRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID
import javax.inject.Inject

private fun KeywordCategory.displayLabel(): String =
    name.replace('_', ' ')
        .lowercase(Locale.ROOT)
        .replaceFirstChar { it.titlecase(Locale.ROOT) }

private fun MatchingMode.displayLabel(): String =
    name.replace('_', ' ')
        .lowercase(Locale.ROOT)
        .replaceFirstChar { it.titlecase(Locale.ROOT) }

@HiltViewModel
class KeywordsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: MeetingProfileRepository
) : ViewModel() {

    val profileId: String = checkNotNull(savedStateHandle["profileId"])

    val profile = repository.observeProfile(profileId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query

    private val _allKeywords = repository.observeKeywords(profileId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val totalCount: StateFlow<Int> = _allKeywords
        .combine(_query) { list, _ -> list.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val activeCount: StateFlow<Int> = _allKeywords
        .combine(_query) { list, _ -> list.count { it.isEnabled } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val keywords: StateFlow<List<Keyword>> = _allKeywords
        .combine(_query) { list, q ->
            if (q.isBlank()) list else list.filter { it.value.contains(q.trim(), ignoreCase = true) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    fun onQueryChange(value: String) {
        _query.value = value
    }

    fun clearQuery() {
        _query.value = ""
    }

    fun consumeFeedback() {
        _feedbackMessage.value = null
    }

    fun isDuplicate(value: String, excludeKeywordId: String? = null): Boolean {
        val clean = value.trim()
        return _allKeywords.value.any {
            it.keywordId != excludeKeywordId && it.value.equals(clean, ignoreCase = true)
        }
    }

    fun addKeyword(
        value: String,
        category: KeywordCategory,
        matchingMode: MatchingMode,
        priority: AlertPriority
    ) = saveKeyword(existing = null, value = value, category = category, matchingMode = matchingMode, priority = priority)

    fun saveKeyword(
        existing: Keyword?,
        value: String,
        category: KeywordCategory,
        matchingMode: MatchingMode,
        priority: AlertPriority
    ) {
        if (_isSaving.value) return
        val clean = value.trim()
        if (clean.isBlank() || isDuplicate(clean, existing?.keywordId)) return
        viewModelScope.launch {
            _isSaving.value = true
            val keyword = (existing ?: Keyword(
                keywordId = "kw_${UUID.randomUUID()}",
                profileId = profileId,
                value = clean,
                isEnabled = true
            )).copy(
                value = clean,
                category = category,
                matchingMode = matchingMode,
                priority = priority
            )
            when (val result = repository.saveKeyword(keyword)) {
                is AppResult.Success -> _feedbackMessage.value =
                    if (existing == null) "Keyword added." else "Keyword updated."
                is AppResult.Error -> _feedbackMessage.value = result.message
            }
            _isSaving.value = false
        }
    }

    fun toggleKeyword(keyword: Keyword, enabled: Boolean) {
        viewModelScope.launch {
            val result = repository.setKeywordEnabled(keyword.keywordId, enabled)
            if (result is AppResult.Error) {
                _feedbackMessage.value = result.message
            }
        }
    }

    fun deleteKeyword(keyword: Keyword) {
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            when (val result = repository.deleteKeyword(keyword.keywordId)) {
                is AppResult.Success -> _feedbackMessage.value = "Keyword deleted."
                is AppResult.Error -> _feedbackMessage.value = result.message
            }
            _isSaving.value = false
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KeywordsScreen(
    onBack: () -> Unit,
    viewModel: KeywordsViewModel = hiltViewModel()
) {
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val keywords by viewModel.keywords.collectAsStateWithLifecycle()
    val totalCount by viewModel.totalCount.collectAsStateWithLifecycle()
    val activeCount by viewModel.activeCount.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val feedback by viewModel.feedbackMessage.collectAsStateWithLifecycle()

    var editingKeyword by remember { mutableStateOf<Keyword?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var deletingKeyword by remember { mutableStateOf<Keyword?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(feedback) {
        feedback?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeFeedback()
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
                            text = "Keywords",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        profile?.name?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingKeyword = null
                    showEditor = true
                },
                containerColor = MeetingAlertColors.PrimaryViolet,
                contentColor = MeetingAlertColors.ObsidianBg
            ) {
                Icon(Icons.Outlined.Add, contentDescription = "Add Keyword")
            }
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
                placeholder = { Text("Search keywords...") },
                leadingIcon = {
                    Icon(
                        Icons.Outlined.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = viewModel::clearQuery) {
                            Icon(
                                Icons.Outlined.Close,
                                contentDescription = "Clear search"
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            if (totalCount > 0) {
                Spacer(modifier = Modifier.height(MeetingAlertSpacing.Xs))
                Text(
                    text = "$totalCount keyword${if (totalCount == 1) "" else "s"} • $activeCount enabled",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = MeetingAlertSpacing.Xxs)
                )
            }

            Spacer(modifier = Modifier.height(MeetingAlertSpacing.Sm))

            when {
                totalCount == 0 -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center
                    ) {
                        EmptyStateCard(
                            icon = Icons.Outlined.Tag,
                            title = "No Keywords Configured",
                            message = "Add names, roll numbers, topics, or phrases to detect during meetings.",
                            actionLabel = "Add Keyword",
                            onAction = {
                                editingKeyword = null
                                showEditor = true
                            }
                        )
                    }
                }
                keywords.isEmpty() -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center
                    ) {
                        EmptyStateCard(
                            icon = Icons.Outlined.SearchOff,
                            title = "No Matching Keywords",
                            message = "No keywords match \"${query.trim()}\". Try a different term or clear your search.",
                            actionLabel = "Clear Search",
                            onAction = viewModel::clearQuery
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(MeetingAlertSpacing.Sm)
                    ) {
                        items(keywords, key = { it.keywordId }) { keyword ->
                            KeywordCard(
                                keyword = keyword,
                                onEdit = {
                                    editingKeyword = keyword
                                    showEditor = true
                                },
                                onToggleEnabled = { viewModel.toggleKeyword(keyword, it) },
                                onDelete = { deletingKeyword = keyword }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showEditor) {
        KeywordEditorDialog(
            initial = editingKeyword,
            isSaving = isSaving,
            isDuplicate = { value -> viewModel.isDuplicate(value, editingKeyword?.keywordId) },
            onDismiss = { if (!isSaving) showEditor = false },
            onSave = { value, category, mode, priority ->
                viewModel.saveKeyword(editingKeyword, value, category, mode, priority)
                showEditor = false
            }
        )
    }

    deletingKeyword?.let { target ->
        ConfirmActionDialog(
            title = "Delete Keyword",
            message = "Remove \"${target.value}\" from this meeting profile?",
            confirmLabel = "Delete",
            onConfirm = {
                viewModel.deleteKeyword(target)
                deletingKeyword = null
            },
            onDismiss = { deletingKeyword = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KeywordCard(
    keyword: Keyword,
    onEdit: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    Card(
        onClick = onEdit,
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(MeetingAlertSpacing.Xs),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = keyword.value,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (keyword.isEnabled) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    PriorityBadge(keyword.priority)
                }
                Switch(
                    checked = keyword.isEnabled,
                    onCheckedChange = onToggleEnabled
                )
            }

            Spacer(modifier = Modifier.height(MeetingAlertSpacing.Xs))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MetadataPill(keyword.category.displayLabel())
                MetadataPill(keyword.matchingMode.displayLabel())
                if (!keyword.isEnabled) {
                    MetadataPill("Disabled")
                }
            }

            Spacer(modifier = Modifier.height(MeetingAlertSpacing.Xs))
            HorizontalDivider(color = MeetingAlertColors.ObsidianDivider)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onEdit, modifier = Modifier.size(40.dp)) {
                    Icon(
                        Icons.Outlined.Edit,
                        contentDescription = "Edit keyword",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(40.dp)) {
                    Icon(
                        Icons.Outlined.Delete,
                        contentDescription = "Delete keyword",
                        modifier = Modifier.size(18.dp),
                        tint = MeetingAlertColors.PriorityCritical.copy(alpha = 0.90f)
                    )
                }
            }
        }
    }
}

@Composable
private fun MetadataPill(label: String) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KeywordEditorDialog(
    initial: Keyword?,
    isSaving: Boolean,
    isDuplicate: (String) -> Boolean,
    onDismiss: () -> Unit,
    onSave: (String, KeywordCategory, MatchingMode, AlertPriority) -> Unit
) {
    var value by remember(initial) { mutableStateOf(initial?.value.orEmpty()) }
    var category by remember(initial) { mutableStateOf(initial?.category ?: KeywordCategory.NAME) }
    var mode by remember(initial) { mutableStateOf(initial?.matchingMode ?: MatchingMode.FUZZY) }
    var priority by remember(initial) { mutableStateOf(initial?.priority ?: AlertPriority.HIGH) }
    var showAdvanced by remember(initial) { mutableStateOf(false) }
    val duplicate = value.isNotBlank() && isDuplicate(value)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MeetingAlertColors.ObsidianSurfaceElevated,
        shape = RoundedCornerShape(20.dp),
        title = {
            Text(
                text = if (initial == null) "Add Keyword" else "Edit Keyword",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(MeetingAlertSpacing.Sm)
            ) {
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    label = { Text("Keyword or Phrase *") },
                    isError = duplicate,
                    enabled = !isSaving,
                    supportingText = if (duplicate) {
                        { Text("This keyword already exists in this profile.") }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Category", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    KeywordCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            enabled = !isSaving,
                            onClick = {
                                category = cat
                                mode = when (cat) {
                                    KeywordCategory.NAME, KeywordCategory.ALIAS -> MatchingMode.FUZZY
                                    KeywordCategory.PHRASE -> MatchingMode.PHRASE
                                    KeywordCategory.IDENTIFIER -> MatchingMode.EXACT
                                    else -> MatchingMode.CASE_INSENSITIVE
                                }
                            },
                            label = { Text(cat.displayLabel()) }
                        )
                    }
                }
                Text("Priority", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AlertPriority.entries.forEach { p ->
                        FilterChip(
                            selected = priority == p,
                            enabled = !isSaving,
                            onClick = { priority = p },
                            label = { Text(p.displayLabel()) }
                        )
                    }
                }
                TextButton(
                    onClick = { showAdvanced = !showAdvanced },
                    enabled = !isSaving,
                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (showAdvanced) "Hide Matching Mode" else "Matching Mode: ${mode.displayLabel()} (Change)",
                        color = MeetingAlertColors.LavenderAccent
                    )
                }
                if (showAdvanced) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        MatchingMode.entries.forEach { m ->
                            FilterChip(
                                selected = mode == m,
                                enabled = !isSaving,
                                onClick = { mode = m },
                                label = { Text(m.displayLabel()) }
                            )
                        }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = subtleCardBorder(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Preview: ${mode.displayLabel()} matching • ${priority.displayLabel()} priority",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(MeetingAlertSpacing.Sm)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(value, category, mode, priority) },
                enabled = value.isNotBlank() && !duplicate && !isSaving,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MeetingAlertColors.PrimaryViolet,
                    contentColor = MeetingAlertColors.ObsidianBg
                )
            ) {
                Text(if (initial == null) "Add" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) {
                Text("Cancel")
            }
        }
    )
}
