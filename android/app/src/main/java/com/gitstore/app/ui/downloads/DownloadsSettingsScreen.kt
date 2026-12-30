package com.gitstore.app.ui.downloads

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.gitstore.app.data.download.ApkDownloadManager
import com.gitstore.app.data.local.PreferencesStore
import com.gitstore.app.data.repository.AppStoreRepository
import com.gitstore.app.domain.model.AppSettings
import com.gitstore.app.domain.model.DownloadState
import com.gitstore.app.domain.model.DownloadTask
import com.gitstore.app.ui.components.AbiPillBadge
import com.gitstore.app.ui.components.SectionHeader
import com.gitstore.app.ui.components.formatBytes
import com.gitstore.app.ui.theme.GitStoreTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

sealed interface HealthCheckStatus {
    data object Idle : HealthCheckStatus
    data object Testing : HealthCheckStatus
    data class Success(val message: String) : HealthCheckStatus
    data class Failure(val message: String) : HealthCheckStatus
}

data class DownloadsSettingsUiState(
    val settings: AppSettings = AppSettings(),
    val tasks: List<DownloadTask> = emptyList(),
    val deviceAbis: List<String> = emptyList(),
    val healthCheck: HealthCheckStatus = HealthCheckStatus.Idle,
    val settingsInitialized: Boolean = false,
)

class DownloadsSettingsViewModel(
    private val repository: AppStoreRepository,
    private val preferencesStore: PreferencesStore,
    val downloadManager: ApkDownloadManager,
    private val deviceAbis: List<String>,
) : ViewModel() {

    private val _uiState = MutableStateFlow(DownloadsSettingsUiState(deviceAbis = deviceAbis))
    val uiState: StateFlow<DownloadsSettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            preferencesStore.settingsFlow.collect { settings ->
                _uiState.update { it.copy(settings = settings, settingsInitialized = true) }
            }
        }
        viewModelScope.launch {
            downloadManager.tasks.collect { taskMap ->
                val sorted = taskMap.values.sortedByDescending { it.updatedAtMs }
                _uiState.update { it.copy(tasks = sorted) }
            }
        }
    }

    fun refreshLocalApks() {
        downloadManager.refreshLocalApks()
    }

    fun cancelDownload(key: String) {
        downloadManager.cancelDownload(key)
    }

    fun removeTask(key: String) {
        downloadManager.removeTask(key)
    }

    fun deleteApk(filePath: String): Boolean = downloadManager.deleteApk(filePath)

    fun saveBackendUrl(url: String) {
        viewModelScope.launch {
            preferencesStore.updateBackendBaseUrl(url)
        }
    }

    fun testBackendConnection(url: String) {
        viewModelScope.launch {
            preferencesStore.updateBackendBaseUrl(url)
            _uiState.update { it.copy(healthCheck = HealthCheckStatus.Testing) }
            repository.checkBackendHealth(url)
                .onSuccess { health ->
                    val tokenHint = if (health.rateLimitConfigured) "已配置 GitHub Token" else "未配置 Token（建议设置）"
                    _uiState.update {
                        it.copy(
                            healthCheck = HealthCheckStatus.Success(
                                "连接成功（${health.service} · $tokenHint）"
                            )
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            healthCheck = HealthCheckStatus.Failure(
                                "连接失败：${err.message ?: "请检查地址与网络"}"
                            )
                        )
                    }
                }
        }
    }

    fun setUseDirectGitHub(enabled: Boolean) {
        viewModelScope.launch {
            preferencesStore.updateUseDirectGitHub(enabled)
        }
    }

    fun saveGithubToken(token: String) {
        viewModelScope.launch {
            preferencesStore.updateGithubToken(token)
        }
    }

    fun setIncludePrereleases(include: Boolean) {
        viewModelScope.launch {
            preferencesStore.updateIncludePrereleases(include)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DownloadsSettingsScreen(
    viewModel: DownloadsSettingsViewModel,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var backendUrlInput by rememberSaveable { mutableStateOf("") }
    var githubTokenInput by rememberSaveable { mutableStateOf("") }
    var showToken by rememberSaveable { mutableStateOf(false) }
    var initializedFields by rememberSaveable { mutableStateOf(false) }
    var pendingUnknownSourceIntent by remember { mutableStateOf<Intent?>(null) }

    LaunchedEffect(state.settingsInitialized) {
        if (state.settingsInitialized && !initializedFields) {
            backendUrlInput = state.settings.backendBaseUrl
            githubTokenInput = state.settings.githubToken
            initializedFields = true
        }
    }

    val activeTasks = state.tasks.filter { it.state is DownloadState.Downloading || it.state is DownloadState.Failed }
    val completedTasks = state.tasks.filter { it.state is DownloadState.Completed }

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
            text = { Text("请在系统设置中允许 GitStore 安装来自此来源的 APK，返回后再次点击“安装”即可。") },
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
                    Text("前往设置")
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
                        text = "下载与设置",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                },
                actions = {
                    IconButton(onClick = { viewModel.refreshLocalApks() }) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "刷新本地安装包",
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
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Active downloads section
            if (activeTasks.isNotEmpty()) {
                item(key = "active_header") {
                    SectionHeader(
                        title = "进行中的任务 (${activeTasks.size})",
                        subtitle = "下载完成后可直接安装到本地设备",
                    )
                }
                items(activeTasks, key = { "active_${it.key}" }) { task ->
                    ActiveTaskCard(
                        task = task,
                        onCancel = { viewModel.cancelDownload(task.key) },
                        onDismiss = { viewModel.removeTask(task.key) },
                    )
                }
            }

            // Completed local APKs section
            item(key = "completed_header") {
                SectionHeader(
                    title = "本地已下载 APK (${completedTasks.size})",
                    subtitle = if (completedTasks.isEmpty()) "暂无已下载的安装包，去发现页挑选应用吧" else "点击即可调用系统安装器",
                )
            }

            if (completedTasks.isEmpty()) {
                item(key = "empty_downloads") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Row(
                            modifier = Modifier.padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "还没有下载任务。在应用详情页点击“下载并安装”即可管理安装包。",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                items(completedTasks, key = { "done_${it.key}" }) { task ->
                    val completed = task.state as DownloadState.Completed
                    CompletedApkCard(
                        task = task,
                        filePath = completed.filePath,
                        onInstall = { handleInstall(completed.filePath) },
                        onDelete = {
                            val ok = viewModel.deleteApk(completed.filePath)
                            Toast.makeText(
                                context,
                                if (ok) "已删除安装包" else "已从列表移除",
                                Toast.LENGTH_SHORT,
                            ).show()
                        },
                    )
                }
            }

            // Settings card
            item(key = "settings_header") {
                Spacer(modifier = Modifier.height(4.dp))
                SectionHeader(
                    title = "网络与数据源设置",
                    subtitle = "默认优先访问缓存后端，失败时自动直连 GitHub",
                )
            }

            item(key = "settings_card") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = "服务连接",
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }

                        OutlinedTextField(
                            value = backendUrlInput,
                            onValueChange = { backendUrlInput = it },
                            label = { Text("后端 API 地址") },
                            placeholder = { Text("http://10.0.2.2:8787/") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Button(
                                onClick = { viewModel.testBackendConnection(backendUrlInput) },
                                enabled = state.healthCheck !is HealthCheckStatus.Testing,
                            ) {
                                if (state.healthCheck is HealthCheckStatus.Testing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                }
                                Text("测试连接")
                            }
                            OutlinedButton(
                                onClick = {
                                    viewModel.saveBackendUrl(backendUrlInput)
                                    Toast.makeText(context, "已保存后端地址", Toast.LENGTH_SHORT).show()
                                }
                            ) {
                                Text("保存地址")
                            }
                        }

                        when (val hc = state.healthCheck) {
                            is HealthCheckStatus.Success -> {
                                val semantic = GitStoreTheme.semantic
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CloudDone,
                                        contentDescription = null,
                                        tint = semantic.success,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = hc.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = semantic.success,
                                    )
                                }
                            }
                            is HealthCheckStatus.Failure -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CloudOff,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = hc.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                            else -> Unit
                        }

                        HorizontalDivider()

                        // Direct GitHub mode switch
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    text = "直连 GitHub 模式",
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Text(
                                    text = "跳过缓存后端，直接请求 api.github.com",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = state.settings.useDirectGitHub,
                                onCheckedChange = viewModel::setUseDirectGitHub,
                            )
                        }

                        // Include prerelease switch
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    text = "包含预发布版本 (Pre-release)",
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Text(
                                    text = "检查 APK 时同时考虑 Beta / RC / Nightly 发布",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = state.settings.includePrereleases,
                                onCheckedChange = viewModel::setIncludePrereleases,
                            )
                        }

                        HorizontalDivider()

                        // Optional GitHub PAT
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Key,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "GitHub Personal Access Token（可选）",
                                style = MaterialTheme.typography.titleSmall,
                            )
                        }
                        Text(
                            text = "配置只读 PAT 可将直连模式限额从 60 次/小时提升至 5000 次/小时。令牌仅保存在本机 DataStore。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedTextField(
                            value = githubTokenInput,
                            onValueChange = { githubTokenInput = it },
                            label = { Text("GitHub PAT (ghp_...)") },
                            singleLine = true,
                            visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showToken = !showToken }) {
                                    Icon(
                                        imageVector = if (showToken) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = if (showToken) "隐藏令牌" else "显示令牌",
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedButton(
                            onClick = {
                                viewModel.saveGithubToken(githubTokenInput)
                                Toast.makeText(
                                    context,
                                    if (githubTokenInput.isBlank()) "已清除 Token" else "已保存 GitHub Token",
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        ) {
                            Text("保存 Token")
                        }
                    }
                }
            }

            // Device ABI Diagnostic Card
            item(key = "device_abi_card") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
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
                                imageVector = Icons.Rounded.Memory,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = "设备架构诊断 (ABI)",
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                        Text(
                            text = "GitStore 会依据以下系统报告的 CPU 架构优先级自动为您筛选最适配的 APK：",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            state.deviceAbis.forEachIndexed { idx, abi ->
                                AbiPillBadge(abi = abi, highlighted = idx == 0)
                            }
                        }
                    }
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun ActiveTaskCard(
    task: DownloadTask,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = if (task.state is DownloadState.Failed) Icons.Rounded.ErrorOutline else Icons.Rounded.Android,
                    contentDescription = null,
                    tint = if (task.state is DownloadState.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.fileName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${task.appFullName} · ${task.releaseTag}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = {
                        if (task.state is DownloadState.Downloading) onCancel() else onDismiss()
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = if (task.state is DownloadState.Downloading) "取消下载" else "移除",
                    )
                }
            }

            when (val st = task.state) {
                is DownloadState.Downloading -> {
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
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "${formatBytes(st.downloadedBytes)} / ${formatBytes(st.totalBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (st.totalBytes > 0L) {
                            Text(
                                text = "${(st.progress * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
                is DownloadState.Failed -> {
                    Text(
                        text = st.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                else -> Unit
            }
        }
    }
}

@Composable
private fun CompletedApkCard(
    task: DownloadTask,
    filePath: String,
    onInstall: () -> Unit,
    onDelete: () -> Unit,
) {
    val semantic = GitStoreTheme.semantic
    val fileSize = remember(filePath) { runCatching { File(filePath).length() }.getOrDefault(0L) }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = semantic.successContainer,
                    modifier = Modifier.size(40.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = semantic.success,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.fileName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${task.appFullName} · ${formatBytes(fileSize)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.error,
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(onClick = onInstall) {
                    Icon(
                        imageVector = Icons.Rounded.InstallMobile,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("安装")
                }
            }
        }
    }
}
