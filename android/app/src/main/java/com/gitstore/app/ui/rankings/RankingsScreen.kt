package com.gitstore.app.ui.rankings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.gitstore.app.data.repository.AppStoreRepository
import com.gitstore.app.domain.model.RankedAppSummary
import com.gitstore.app.domain.model.RankingType
import com.gitstore.app.ui.components.EmptyStateView
import com.gitstore.app.ui.components.ErrorStateView
import com.gitstore.app.ui.components.LoadingStateView
import com.gitstore.app.ui.components.RankedAppCard
import com.gitstore.app.ui.components.formatRelativeDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private data class CategoryOption(val id: String, val label: String)

private val DefaultCategories = listOf(
    CategoryOption("", "全部"),
    CategoryOption("tools", "效率工具"),
    CategoryOption("media", "影音娱乐"),
    CategoryOption("reading", "阅读漫画"),
    CategoryOption("clients", "第三方客户端"),
    CategoryOption("privacy", "隐私安全"),
    CategoryOption("dev", "开发调试"),
)

data class RankingsUiState(
    val selectedType: RankingType = RankingType.TOP_STARS,
    val selectedCategory: String = "",
    val items: List<RankedAppSummary> = emptyList(),
    val page: Int = 1,
    val hasMore: Boolean = false,
    val source: String = "",
    val cachedAt: String = "",
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val errorMessage: String? = null,
)

class RankingsViewModel(
    private val repository: AppStoreRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(RankingsUiState())
    val uiState: StateFlow<RankingsUiState> = _uiState.asStateFlow()

    init {
        fetchRankings(page = 1, append = false, isRefresh = false)
    }

    fun selectType(type: RankingType) {
        if (_uiState.value.selectedType == type && _uiState.value.items.isNotEmpty()) return
        _uiState.update { it.copy(selectedType = type) }
        fetchRankings(page = 1, append = false, isRefresh = false)
    }

    private fun normalizeCategoryId(categoryId: String): String =
        if (categoryId.equals("all", ignoreCase = true)) "" else categoryId.trim()

    fun selectCategory(categoryId: String) {
        val normalized = normalizeCategoryId(categoryId)
        if (_uiState.value.selectedCategory == normalized && _uiState.value.items.isNotEmpty()) return
        _uiState.update { it.copy(selectedCategory = normalized) }
        fetchRankings(page = 1, append = false, isRefresh = false)
    }

    fun applyFilter(type: RankingType? = null, categoryId: String? = null) {
        val nextType = type ?: _uiState.value.selectedType
        val nextCategory = categoryId?.let(::normalizeCategoryId) ?: _uiState.value.selectedCategory
        val unchanged = nextType == _uiState.value.selectedType && nextCategory == _uiState.value.selectedCategory
        _uiState.update { it.copy(selectedType = nextType, selectedCategory = nextCategory) }
        if (!unchanged || _uiState.value.items.isEmpty()) {
            fetchRankings(page = 1, append = false, isRefresh = false)
        }
    }

    fun refresh() {
        fetchRankings(page = 1, append = false, isRefresh = true)
    }

    fun loadMore() {
        val current = _uiState.value
        if (current.isLoading || current.isLoadingMore || !current.hasMore) return
        fetchRankings(page = current.page + 1, append = true, isRefresh = false)
    }

    private fun fetchRankings(page: Int, append: Boolean, isRefresh: Boolean) {
        val snapshot = _uiState.value
        viewModelScope.launch {
            _uiState.update {
                when {
                    append -> it.copy(isLoadingMore = true, errorMessage = null)
                    isRefresh -> it.copy(isRefreshing = true, errorMessage = null)
                    else -> it.copy(isLoading = true, errorMessage = null)
                }
            }
            repository.getRankings(
                type = snapshot.selectedType,
                category = snapshot.selectedCategory,
                page = page,
            )
                .onSuccess { resp ->
                    _uiState.update {
                        val merged = if (append) {
                            (it.items + resp.items).distinctBy { item -> item.fullName }
                        } else {
                            resp.items
                        }
                        it.copy(
                            items = merged,
                            page = resp.page,
                            hasMore = resp.hasMore,
                            source = resp.source,
                            cachedAt = resp.cachedAt,
                            isLoading = false,
                            isRefreshing = false,
                            isLoadingMore = false,
                            errorMessage = null,
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            isLoadingMore = false,
                            errorMessage = err.message ?: "获取榜单失败",
                        )
                    }
                }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RankingsScreen(
    viewModel: RankingsViewModel,
    initialType: RankingType? = null,
    initialCategory: String? = null,
    onFilterConsumed: () -> Unit = {},
    onOpenAppDetail: (owner: String, repo: String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(initialType, initialCategory) {
        if (initialType != null || initialCategory != null) {
            viewModel.applyFilter(type = initialType, categoryId = initialCategory)
            onFilterConsumed()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "应用榜单",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                },
                actions = {
                    IconButton(onClick = { viewModel.refresh() }) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "刷新榜单",
                        )
                    }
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
            // Segmented Tabs: TOP_STARS / RISING / RECENT
            val rankingTypes = RankingType.entries
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                rankingTypes.forEachIndexed { index, type ->
                    SegmentedButton(
                        selected = state.selectedType == type,
                        onClick = { viewModel.selectType(type) },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = rankingTypes.size,
                        ),
                        label = {
                            Text(
                                text = type.label,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                            )
                        },
                    )
                }
            }

            // Category Filter Chips
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(DefaultCategories, key = { it.id }) { cat ->
                    FilterChip(
                        selected = state.selectedCategory == cat.id,
                        onClick = { viewModel.selectCategory(cat.id) },
                        label = { Text(cat.label) },
                    )
                }
            }

            // Meta source line
            if (state.source.isNotBlank() || state.cachedAt.isNotBlank()) {
                val sourceText = when (state.source) {
                    "cache" -> "缓存数据"
                    "curated_fallback" -> "精选离线榜单"
                    else -> "GitHub 实时榜单"
                }
                val timeText = state.cachedAt.takeIf { it.isNotBlank() }?.let { " · ${formatRelativeDate(it)}" }.orEmpty()
                Text(
                    text = "$sourceText$timeText",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                )
            }

            PullToRefreshBox(
                isRefreshing = state.isRefreshing,
                onRefresh = { viewModel.refresh() },
                modifier = Modifier.fillMaxSize(),
            ) {
                when {
                    state.isLoading && state.items.isEmpty() -> {
                        LoadingStateView(message = "正在加载${state.selectedType.label}...")
                    }

                    state.errorMessage != null && state.items.isEmpty() -> {
                        ErrorStateView(
                            message = state.errorMessage.orEmpty(),
                            onRetry = { viewModel.refresh() },
                        )
                    }

                    state.items.isEmpty() -> {
                        EmptyStateView(
                            title = "该分类暂无上榜应用",
                            description = "可以切换其他分类或下拉刷新重试。",
                            actionLabel = "查看全部",
                            onAction = { viewModel.selectCategory("") },
                        )
                    }

                    else -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 8.dp,
                                bottom = 24.dp,
                            ),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(state.items, key = { "${state.selectedType.apiValue}_${it.fullName}" }) { app ->
                                RankedAppCard(
                                    app = app,
                                    onClick = { onOpenAppDetail(app.owner, app.name) },
                                )
                            }

                            if (state.hasMore) {
                                item(key = "load_more") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp),
                                        horizontalArrangement = Arrangement.Center,
                                    ) {
                                        OutlinedButton(
                                            onClick = { viewModel.loadMore() },
                                            enabled = !state.isLoadingMore,
                                        ) {
                                            if (state.isLoadingMore) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier
                                                        .size(16.dp)
                                                        .padding(end = 6.dp),
                                                    strokeWidth = 2.dp,
                                                )
                                            }
                                            Text(if (state.isLoadingMore) "加载中..." else "加载更多")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
