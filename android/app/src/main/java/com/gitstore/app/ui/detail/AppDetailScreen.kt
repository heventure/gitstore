package com.gitstore.app.ui.detail

import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.gitstore.app.data.download.ApkDownloadManager
import com.gitstore.app.data.repository.AppStoreRepository
import com.gitstore.app.domain.model.ApkAsset
import com.gitstore.app.domain.model.ApkCompatibility
import com.gitstore.app.domain.model.ApkStatus
import com.gitstore.app.domain.model.DownloadState
import com.gitstore.app.domain.model.DownloadTask
import com.gitstore.app.domain.model.ReleaseSummary
import com.gitstore.app.domain.model.RepoInspectResponse
import com.gitstore.app.ui.components.AbiPillBadge
import com.gitstore.app.ui.components.ErrorStateView
import com.gitstore.app.ui.components.LoadingStateView
import com.gitstore.app.ui.components.PillBadge
import com.gitstore.app.ui.components.ReleaseNotesView
import com.gitstore.app.ui.components.RepoAvatar
import com.gitstore.app.ui.components.VersionBadge
import com.gitstore.app.ui.components.compatibilityLabel
import com.gitstore.app.ui.components.formatBytes
import com.gitstore.app.ui.components.formatCount
import com.gitstore.app.ui.components.formatRelativeDate
import com.gitstore.app.ui.components.safeOpenUrl
import com.gitstore.app.ui.theme.GitStoreTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AppDetailUiState(
    val isLoading: Boolean = true,
    val inspect: RepoInspectResponse? = null,
    val errorMessage: String? = null,
    val deviceAbis: List<String> = emptyList(),
)

class AppDetailViewModel(
    private val owner: String,
    private val repo: String,
    private val repository: AppStoreRepository,
    val downloadManager: ApkDownloadManager,
    deviceAbis: List<String>,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AppDetailUiState(deviceAbis = deviceAbis))
    val uiState: StateFlow<AppDetailUiState> = _uiState.asStateFlow()

    val tasks: StateFlow<Map<String, DownloadTask>> = downloadManager.tasks

    init {
        loadInspect()
    }

    fun loadInspect() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            repository.inspectRepo(owner = owner, repo = repo)
                .onSuccess { response ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            inspect = response,
                            errorMessage = null,
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = err.message ?: "无法检查该仓库的 Release 信息",
                        )
                    }
                }
        }
    }

    fun downloadAsset(asset: ApkAsset, appFullName: String) {
        downloadManager.enqueueDownload(asset = asset, appFullName = appFullName)
    }

    fun cancelAssetDownload(asset: ApkAsset) {
        downloadManager.cancelDownload(downloadManager.taskKeyFor(asset))
    }

    fun taskFor(tasks: Map<String, DownloadTask>, asset: ApkAsset): DownloadTask? =
        tasks[downloadManager.taskKeyFor(asset)]
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AppDetailScreen(
    viewModel: AppDetailViewModel,
    onBack: () -> Unit,
    onOpenAuthorSearch: (owner: String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val taskMap by viewModel.tasks.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var expandAllReleases by remember { mutableStateOf(false) }
    var expandIncompatibleApks by remember { mutableStateOf(false) }
    var pendingUnknownSourceIntent by remember { mutableStateOf<Intent?>(null) }

    fun handleInstall(filePath: String) {
        if (!viewModel.downloadManager.canRequestPackageInstalls(context)) {
            pendingUnknownSourceIntent = viewModel.downloadManager.createUnknownSourcesSettingsIntent(context)
            return
        }
        viewModel.downloadManager.installApk(context, filePath)
            .onFailure { err ->
                Toast.makeText(context, err.message ?: "无法启动安装器", Toast.LENGTH_SHORT).show()
            }
    }

    if (pendingUnknownSourceIntent != null) {
        AlertDialog(
            onDismissRequest = { pendingUnknownSourceIntent = null },
            title = { Text("需要安装未知应用权限") },
            text = { Text("为了安装下载的 GitHub APK，请在系统设置中允许 GitStore 安装未知应用。") },
            confirmButton = {
                Button(
                    onClick = {
                        val intent = pendingUnknownSourceIntent
                        pendingUnknownSourceIntent = null
                        if (intent != null) {
                            runCatching { context.startActivity(intent) }
                        }
                    }
                ) {
                    Text("去开启")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingUnknownSourceIntent = null }) {
                    Text("取消")
                }
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = state.inspect?.repo?.name ?: "应用详情",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "返回",
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.loadInspect() }) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "重新检查 Release",
                        )
                    }
                    state.inspect?.repo?.htmlUrl?.takeIf { it.isNotBlank() }?.let { url ->
                        IconButton(onClick = { safeOpenUrl(context, url) }) {
                            Icon(
                                imageVector = Icons.Rounded.OpenInNew,
                                contentDescription = "在 GitHub 打开",
                            )
                        }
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
        when {
            state.isLoading && state.inspect == null -> {
                LoadingStateView(
                    message = "正在检测 Releases 与设备架构适配...",
                    modifier = Modifier.padding(innerPadding),
                )
            }

            state.errorMessage != null && state.inspect == null -> {
                ErrorStateView(
                    message = state.errorMessage.orEmpty(),
                    onRetry = { viewModel.loadInspect() },
                    modifier = Modifier.padding(innerPadding),
                )
            }

            else -> {
                val inspect = state.inspect ?: return@Scaffold
                val repo = inspect.repo
                val githubReleasesUrl = inspect.latestRelease?.htmlUrl?.takeIf { it.isNotBlank() }
                    ?: "${repo.htmlUrl.trimEnd('/')}/releases"

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // Header Card
                    item(key = "header") {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 1.dp,
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    RepoAvatar(
                                        avatarUrl = repo.avatarUrl,
                                        fallbackText = repo.name,
                                        size = 64.dp,
                                        cornerRadius = 18.dp,
                                    )
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = repo.name,
                                            style = MaterialTheme.typography.headlineSmall,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        AssistChip(
                                            onClick = { onOpenAuthorSearch(repo.owner) },
                                            label = { Text("@${repo.owner}") },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Rounded.Person,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            },
                                        )
                                    }
                                }

                                if (repo.description.isNotBlank()) {
                                    Text(
                                        text = repo.description,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                                    )
                                }

                                // Stats Row
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    StatMiniChip(Icons.Rounded.Star, "${formatCount(repo.stars)} Stars")
                                    StatMiniChip(Icons.Rounded.AccountTree, "${formatCount(repo.forks)} Forks")
                                    if (!repo.language.isNullOrBlank()) {
                                        StatMiniChip(Icons.Rounded.Code, repo.language)
                                    }
                                    if (!repo.license.isNullOrBlank()) {
                                        StatMiniChip(Icons.Rounded.Description, repo.license)
                                    }
                                }

                                if (repo.topics.isNotEmpty()) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        repo.topics.take(8).forEach { topic ->
                                            PillBadge(
                                                text = "#$topic",
                                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }

                                OutlinedButton(
                                    onClick = { safeOpenUrl(context, repo.htmlUrl) },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.OpenInNew,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("在 GitHub 打开仓库")
                                }
                            }
                        }
                    }

                    // Core Feature: APK Compatibility Status Card
                    item(key = "apk_status_card") {
                        when (inspect.apkStatus) {
                            ApkStatus.COMPATIBLE_FOUND -> {
                                val recommended = inspect.recommendedApk
                                if (recommended != null) {
                                    val task = viewModel.taskFor(taskMap, recommended)
                                    CompatibleApkCard(
                                        apk = recommended,
                                        statusMessage = inspect.statusMessage,
                                        task = task,
                                        onDownload = { viewModel.downloadAsset(recommended, repo.fullName) },
                                        onCancel = { viewModel.cancelAssetDownload(recommended) },
                                        onInstall = { path -> handleInstall(path) },
                                    )
                                }
                            }

                            ApkStatus.NO_RELEASES -> {
                                NoReleasesCard(
                                    statusMessage = inspect.statusMessage,
                                    onOpenGitHub = { safeOpenUrl(context, githubReleasesUrl) },
                                )
                            }

                            ApkStatus.NO_APK_ASSETS -> {
                                NoApkAssetsCard(
                                    statusMessage = inspect.statusMessage,
                                    latestRelease = inspect.latestRelease,
                                    onOpenGitHub = { safeOpenUrl(context, githubReleasesUrl) },
                                )
                            }

                            ApkStatus.NO_COMPATIBLE_ABI -> {
                                val allApks = inspect.releases.flatMap { it.apkAssets }
                                NoCompatibleAbiCard(
                                    deviceAbis = state.deviceAbis,
                                    statusMessage = inspect.statusMessage,
                                    incompatibleApks = allApks,
                                    expanded = expandIncompatibleApks,
                                    onToggleExpand = { expandIncompatibleApks = !expandIncompatibleApks },
                                    taskMap = taskMap,
                                    taskKeyOf = { viewModel.downloadManager.taskKeyFor(it) },
                                    onDownload = { viewModel.downloadAsset(it, repo.fullName) },
                                    onCancel = { viewModel.cancelAssetDownload(it) },
                                    onInstall = { handleInstall(it) },
                                    onOpenGitHub = { safeOpenUrl(context, githubReleasesUrl) },
                                )
                            }
                        }
                    }

                    // Expandable all APK variants & historical releases
                    if (inspect.releases.isNotEmpty()) {
                        item(key = "all_releases_toggle") {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.medium)
                                    .clickable { expandAllReleases = !expandAllReleases },
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "全部 APK 变体与历史版本 (${inspect.releases.size})",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = "手动选择特定架构或旧版本安装包",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Icon(
                                        imageVector = if (expandAllReleases) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                        contentDescription = null,
                                    )
                                }
                            }
                        }

                        if (expandAllReleases) {
                            items(inspect.releases, key = { "rel_${it.id}_${it.tagName}" }) { release ->
                                ReleaseVariantCard(
                                    release = release,
                                    taskMap = taskMap,
                                    taskKeyOf = { viewModel.downloadManager.taskKeyFor(it) },
                                    onDownload = { viewModel.downloadAsset(it, repo.fullName) },
                                    onCancel = { viewModel.cancelAssetDownload(it) },
                                    onInstall = { handleInstall(it) },
                                    onOpenReleaseUrl = { safeOpenUrl(context, release.htmlUrl) },
                                )
                            }
                        }
                    }

                    // Release Notes viewer
                    inspect.latestRelease?.let { latest ->
                        item(key = "release_notes") {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.large,
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = "版本说明 · ${latest.tagName}",
                                            style = MaterialTheme.typography.titleMedium,
                                        )
                                        if (latest.publishedAt.isNotBlank()) {
                                            Text(
                                                text = formatRelativeDate(latest.publishedAt),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    HorizontalDivider()
                                    ReleaseNotesView(markdown = latest.body)
                                }
                            }
                        }
                    }

                    item(key = "bottom_space") {
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun StatMiniChip(icon: ImageVector, text: String) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CompatibleApkCard(
    apk: ApkAsset,
    statusMessage: String,
    task: DownloadTask?,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onInstall: (String) -> Unit,
) {
    val semantic = GitStoreTheme.semantic
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = semantic.successContainer,
        border = BorderStroke(1.dp, semantic.success.copy(alpha = 0.4f)),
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
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = semantic.success,
                    modifier = Modifier.size(22.dp),
                )
                Text(
                    text = "已匹配可用安装包",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = semantic.success,
                )
            }

            if (statusMessage.isNotBlank()) {
                Text(
                    text = statusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                )
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = apk.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        PillBadge(
                            text = compatibilityLabel(apk.detectedAbi, apk.compatibility),
                            containerColor = semantic.successContainer,
                            contentColor = semantic.success,
                            icon = Icons.Rounded.Android,
                        )
                        if (apk.releaseTag.isNotBlank()) {
                            VersionBadge(version = apk.releaseTag)
                        }
                        PillBadge(
                            text = formatBytes(apk.sizeBytes),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (apk.downloadCount > 0) {
                            PillBadge(
                                text = "${formatCount(apk.downloadCount)} 次下载",
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            when (val st = task?.state) {
                is DownloadState.Downloading -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (st.totalBytes > 0L) {
                            LinearProgressIndicator(
                                progress = { st.progress.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "${formatBytes(st.downloadedBytes)} / ${formatBytes(st.totalBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            TextButton(onClick = onCancel) {
                                Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("取消")
                            }
                        }
                    }
                }

                is DownloadState.Completed -> {
                    Button(
                        onClick = { onInstall(st.filePath) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = semantic.success,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.InstallMobile,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("立即安装 APK")
                    }
                }

                is DownloadState.Failed -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "上次下载失败：${st.message}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Button(
                            onClick = onDownload,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("重新下载并安装")
                        }
                    }
                }

                else -> {
                    Button(
                        onClick = onDownload,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("下载并安装（${formatBytes(apk.sizeBytes)}）")
                    }
                }
            }
        }
    }
}

@Composable
private fun NoReleasesCard(
    statusMessage: String,
    onOpenGitHub: () -> Unit,
) {
    val semantic = GitStoreTheme.semantic
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = semantic.warningContainer,
        border = BorderStroke(1.dp, semantic.warning.copy(alpha = 0.4f)),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.Info, contentDescription = null, tint = semantic.warning)
                Text(
                    text = "该仓库暂未发布任何 Release",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = semantic.warning,
                )
            }
            Text(
                text = statusMessage.ifBlank { "作者目前尚未在 GitHub Releases 页面上传任何编译产物，您可以前往 GitHub 查看源码或等待后续发布。" },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
            )
            OutlinedButton(
                onClick = onOpenGitHub,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("前往 GitHub 查看源码 / Releases")
            }
        }
    }
}

@Composable
private fun NoApkAssetsCard(
    statusMessage: String,
    latestRelease: ReleaseSummary?,
    onOpenGitHub: () -> Unit,
) {
    val semantic = GitStoreTheme.semantic
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = semantic.infoContainer,
        border = BorderStroke(1.dp, semantic.info.copy(alpha = 0.35f)),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.Info, contentDescription = null, tint = semantic.info)
                Text(
                    text = "Release 中未包含 APK 安装包",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = semantic.info,
                )
            }
            Text(
                text = statusMessage.ifBlank { "已检测到发布版本，但其中没有找到 .apk 格式的 Android 安装包。" },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
            )
            if (latestRelease != null) {
                Text(
                    text = "最新版本：${latestRelease.tagName} · 共 ${latestRelease.totalAssetCount} 个附件",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedButton(
                onClick = onOpenGitHub,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("前往 GitHub 查看发布文件")
            }
        }
    }
}

@Composable
private fun NoCompatibleAbiCard(
    deviceAbis: List<String>,
    statusMessage: String,
    incompatibleApks: List<ApkAsset>,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    taskMap: Map<String, DownloadTask>,
    taskKeyOf: (ApkAsset) -> String,
    onDownload: (ApkAsset) -> Unit,
    onCancel: (ApkAsset) -> Unit,
    onInstall: (String) -> Unit,
    onOpenGitHub: () -> Unit,
) {
    val semantic = GitStoreTheme.semantic
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = semantic.dangerContainer,
        border = BorderStroke(1.dp, semantic.danger.copy(alpha = 0.45f)),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.Warning, contentDescription = null, tint = semantic.danger)
                Text(
                    text = "发现 APK，但均不适配当前设备架构 (${deviceAbis.joinToString()})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = semantic.danger,
                )
            }
            Text(
                text = statusMessage.ifBlank { "安装包架构与本机支持的 CPU 架构不匹配，强行安装可能失败或无法运行。" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
            )
            if (incompatibleApks.isNotEmpty()) {
                TextButton(
                    onClick = onToggleExpand,
                    contentPadding = PaddingValues(0.dp),
                ) {
                    Text(if (expanded) "收起不兼容安装包" else "高级：查看不兼容 APK (${incompatibleApks.size})")
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                    )
                }
                AnimatedVisibility(visible = expanded) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        incompatibleApks.forEach { apk ->
                            ApkAssetRowItem(
                                apk = apk,
                                task = taskMap[taskKeyOf(apk)],
                                onDownload = { onDownload(apk) },
                                onCancel = { onCancel(apk) },
                                onInstall = onInstall,
                            )
                        }
                    }
                }
            }
            OutlinedButton(
                onClick = onOpenGitHub,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("前往 GitHub 查看 Releases")
            }
        }
    }
}

@Composable
private fun ReleaseVariantCard(
    release: ReleaseSummary,
    taskMap: Map<String, DownloadTask>,
    taskKeyOf: (ApkAsset) -> String,
    onDownload: (ApkAsset) -> Unit,
    onCancel: (ApkAsset) -> Unit,
    onInstall: (String) -> Unit,
    onOpenReleaseUrl: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = release.tagName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    if (release.prerelease) {
                        PillBadge(
                            text = "Pre-release",
                            containerColor = GitStoreTheme.semantic.warningContainer,
                            contentColor = GitStoreTheme.semantic.warning,
                        )
                    }
                }
                Text(
                    text = formatRelativeDate(release.publishedAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (release.apkAssets.isEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "此版本无 APK 附件（共 ${release.totalAssetCount} 个文件）",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = onOpenReleaseUrl) {
                        Text("查看")
                    }
                }
            } else {
                release.apkAssets.forEach { apk ->
                    ApkAssetRowItem(
                        apk = apk,
                        task = taskMap[taskKeyOf(apk)],
                        onDownload = { onDownload(apk) },
                        onCancel = { onCancel(apk) },
                        onInstall = onInstall,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ApkAssetRowItem(
    apk: ApkAsset,
    task: DownloadTask?,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onInstall: (String) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = apk.name,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        AbiPillBadge(
                            abi = apk.detectedAbi,
                            highlighted = apk.compatibility == ApkCompatibility.EXACT_MATCH ||
                                apk.compatibility == ApkCompatibility.UNIVERSAL,
                        )
                        Text(
                            text = formatBytes(apk.sizeBytes),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                when (val st = task?.state) {
                    is DownloadState.Downloading -> {
                        IconButton(onClick = onCancel) {
                            Icon(Icons.Rounded.Close, contentDescription = "取消")
                        }
                    }
                    is DownloadState.Completed -> {
                        Button(
                            onClick = { onInstall(st.filePath) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text("安装")
                        }
                    }
                    else -> {
                        OutlinedButton(
                            onClick = onDownload,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text("下载")
                        }
                    }
                }
            }

            val dl = task?.state
            if (dl is DownloadState.Downloading) {
                if (dl.totalBytes > 0L) {
                    LinearProgressIndicator(
                        progress = { dl.progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}
