package com.gitstore.app.ui.search

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.gitstore.app.data.local.PreferencesStore
import com.gitstore.app.data.repository.AppStoreRepository
import com.gitstore.app.domain.model.AppSummary
import com.gitstore.app.domain.model.ParsedGitHubInput
import com.gitstore.app.domain.model.SearchKind
import com.gitstore.app.domain.parser.GitHubInputParser
import com.gitstore.app.ui.components.AppSummaryCard
import com.gitstore.app.ui.components.EmptyStateView
import com.gitstore.app.ui.components.ErrorStateView
import com.gitstore.app.ui.components.LoadingStateView
import com.gitstore.app.ui.theme.GitStoreTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class SearchMode(val apiValue: String, val label: String) {
    AUTO("auto", "智能识别"),
    REPO("repo", "搜仓库"),
    AUTHOR("author", "搜作者"),
}

data class SearchUiState(
    val query: String = "",
    val mode: SearchMode = SearchMode.AUTO,
    val isLoading: Boolean = false,
    val hasSearched: Boolean = false,
    val resultKind: SearchKind? = null,
    val resolvedOwner: String? = null,
    val resolvedRepo: String? = null,
    val items: List<AppSummary> = emptyList(),
    val totalCount: Int = 0,
    val errorMessage: String? = null,
    val history: List<String> = emptyList(),
)

class SearchViewModel(
    private val repository: AppStoreRepository,
    private val preferencesStore: PreferencesStore,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            preferencesStore.settingsFlow.collect { settings ->
                _uiState.update { it.copy(history = settings.searchHistory) }
            }
        }
    }

    fun onQueryChange(newQuery: String) {
        _uiState.update {
            it.copy(
                query = newQuery,
                errorMessage = null,
            )
        }
    }

    fun onModeChange(newMode: SearchMode) {
        _uiState.update { it.copy(mode = newMode) }
        if (_uiState.value.query.isNotBlank()) {
            submitSearch()
        }
    }

    fun searchAuthor(owner: String) {
        val clean = owner.trim().removePrefix("@")
        if (clean.isEmpty()) return
        _uiState.update {
            it.copy(
                query = "@$clean",
                mode = SearchMode.AUTHOR,
            )
        }
        submitSearch()
    }

    fun submitSearch(explicitQuery: String? = null) {
        val currentQuery = (explicitQuery ?: _uiState.value.query).trim()
        if (currentQuery.isEmpty()) return
        val mode = _uiState.value.mode

        _uiState.update {
            it.copy(
                query = currentQuery,
                isLoading = true,
                hasSearched = true,
                errorMessage = null,
            )
        }

        viewModelScope.launch {
            preferencesStore.addSearchHistory(currentQuery)
            repository.search(query = currentQuery, mode = mode.apiValue, page = 1)
                .onSuccess { resp ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            resultKind = resp.kind,
                            resolvedOwner = resp.owner,
                            resolvedRepo = resp.repo,
                            items = resp.items,
                            totalCount = resp.totalCount,
                            errorMessage = null,
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            items = emptyList(),
                            errorMessage = err.message ?: "搜索失败，请稍后重试",
                        )
                    }
                }
        }
    }

    fun removeHistoryItem(query: String) {
        viewModelScope.launch {
            preferencesStore.removeSearchHistoryItem(query)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            preferencesStore.clearSearchHistory()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    viewModel: SearchViewModel,
    initialAuthor: String? = null,
    onAuthorConsumed: () -> Unit = {},
    onOpenAppDetail: (owner: String, repo: String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(initialAuthor) {
        if (!initialAuthor.isNullOrBlank()) {
            viewModel.searchAuthor(initialAuthor)
            onAuthorConsumed()
        }
    }

    val liveParsed = remember(state.query, state.mode) {
        GitHubInputParser.parse(state.query, state.mode.apiValue)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "搜索与直达",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            // Smart Omnibox
            OutlinedTextField(
                value = state.query,
                onValueChange = viewModel::onQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                placeholder = {
                    Text(
                        text = "粘贴 GitHub 链接、owner/repo、@作者或关键词",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                    )
                },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (state.query.isNotEmpty()) {
                            IconButton(onClick = { viewModel.onQueryChange("") }) {
                                Icon(
                                    imageVector = Icons.Rounded.Clear,
                                    contentDescription = "清除",
                                )
                            }
                        } else {
                            IconButton(
                                onClick = {
                                    val clip = clipboard.getText()?.text?.trim().orEmpty()
                                    if (clip.isNotEmpty()) {
                                        viewModel.onQueryChange(clip)
                                        viewModel.submitSearch(clip)
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentPaste,
                                    contentDescription = "粘贴剪贴板",
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        keyboard?.hide()
                        viewModel.submitSearch()
                    }
                ),
            )

            // Mode Switch Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SearchMode.entries.forEach { mode ->
                    FilterChip(
                        selected = state.mode == mode,
                        onClick = { viewModel.onModeChange(mode) },
                        label = { Text(mode.label) },
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                Button(
                    onClick = {
                        keyboard?.hide()
                        viewModel.submitSearch()
                    },
                    enabled = state.query.isNotBlank() && !state.isLoading,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Text("搜索")
                }
            }

            // Instant Direct Repo Action Card when user pastes a GitHub URL or owner/repo
            if (liveParsed is ParsedGitHubInput.RepoTarget) {
                DirectRepoActionCard(
                    owner = liveParsed.owner,
                    repo = liveParsed.repo,
                    releaseTag = liveParsed.releaseTag,
                    onClick = {
                        keyboard?.hide()
                        onOpenAppDetail(liveParsed.owner, liveParsed.repo)
                    },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }

            when {
                state.isLoading -> {
                    LoadingStateView(message = "正在查询 GitHub...")
                }

                state.errorMessage != null -> {
                    ErrorStateView(
                        message = state.errorMessage.orEmpty(),
                        onRetry = { viewModel.submitSearch() },
                    )
                }

                !state.hasSearched || state.query.isBlank() -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        if (state.history.isNotEmpty()) {
                            item(key = "history") {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.History,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            Text(
                                                text = "最近搜索",
                                                style = MaterialTheme.typography.titleSmall,
                                            )
                                        }
                                        TextButton(onClick = { viewModel.clearHistory() }) {
                                            Text("清空")
                                        }
                                    }
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        state.history.forEach { item ->
                                            InputChip(
                                                selected = false,
                                                onClick = { viewModel.submitSearch(item) },
                                                label = {
                                                    Text(
                                                        text = item,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                },
                                                trailingIcon = {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Close,
                                                        contentDescription = "删除历史",
                                                        modifier = Modifier
                                                            .size(16.dp)
                                                            .clickable { viewModel.removeHistoryItem(item) },
                                                    )
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        item(key = "tips") {
                            SearchTipsCard(
                                onTryExample = { example ->
                                    viewModel.onQueryChange(example)
                                    viewModel.submitSearch(example)
                                }
                            )
                        }
                    }
                }

                state.items.isEmpty() -> {
                    EmptyStateView(
                        title = "未找到相关仓库",
                        description = if (state.mode == SearchMode.AUTHOR) {
                            "请确认作者用户名是否正确，或切换为智能识别模式。"
                        } else {
                            "试试粘贴完整 GitHub 仓库链接，或更换关键词。"
                        },
                    )
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (state.resultKind == SearchKind.AUTHOR && !state.resolvedOwner.isNullOrBlank()) {
                            item(key = "author_banner") {
                                AuthorHeaderBanner(
                                    owner = state.resolvedOwner.orEmpty(),
                                    repoCount = state.items.size,
                                )
                            }
                        } else if (state.resultKind == SearchKind.SEARCH && state.totalCount > 0) {
                            item(key = "result_count") {
                                Text(
                                    text = "共找到约 ${state.totalCount} 个相关仓库（点击进入详情检查 APK 适配）",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        items(state.items, key = { it.fullName }) { app ->
                            AppSummaryCard(
                                app = app,
                                onClick = { onOpenAppDetail(app.owner, app.name) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DirectRepoActionCard(
    owner: String,
    repo: String,
    releaseTag: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = GitStoreTheme.semantic
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = semantic.successContainer,
        border = BorderStroke(1.dp, semantic.success.copy(alpha = 0.45f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = semantic.success.copy(alpha = 0.16f),
                modifier = Modifier.size(42.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Android,
                        contentDescription = null,
                        tint = semantic.success,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "直达仓库检查 APK",
                    style = MaterialTheme.typography.labelLarge,
                    color = semantic.success,
                )
                Text(
                    text = if (!releaseTag.isNullOrBlank()) "$owner/$repo · $releaseTag" else "$owner/$repo",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                tint = semantic.success,
            )
        }
    }
}

@Composable
private fun AuthorHeaderBanner(
    owner: String,
    repoCount: Int,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Person,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "@$owner 的开源仓库",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Text(
                    text = "已展示 $repoCount 个项目，点击任意仓库检测 Release APK",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchTipsCard(
    onTryExample: (String) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Link,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "支持多种智能检索方式",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Text(
                text = "• 粘贴 GitHub 链接（如 https://github.com/JunkFood02/Seal）\n" +
                    "• 输入 owner/repo 快速定位仓库并检查 APK\n" +
                    "• 输入 @作者名 查看该开发者的全部公开仓库\n" +
                    "• 输入关键词搜索开源 Android 应用",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "试试看：",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf("JunkFood02/Seal", "@TeamNewPipe", "mihon", "localsend/localsend").forEach { ex ->
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { onTryExample(ex) },
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Text(
                            text = ex,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
            }
        }
    }
}
