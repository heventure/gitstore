package com.gitstore.app.data.download

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.gitstore.app.domain.model.ApkAsset
import com.gitstore.app.domain.model.DownloadState
import com.gitstore.app.domain.model.DownloadTask
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

class ApkDownloadManager(
    private val context: Context,
    private val okHttpClient: OkHttpClient
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()

    private val _tasks = MutableStateFlow<Map<String, DownloadTask>>(emptyMap())
    val tasks: StateFlow<Map<String, DownloadTask>> = _tasks.asStateFlow()

    val apkDirectory: File
        get() {
            val externalDir = context.getExternalFilesDir("apks")
            val dir = externalDir ?: File(context.cacheDir, "apks")
            if (!dir.exists()) {
                dir.mkdirs()
            }
            return dir
        }

    init {
        refreshLocalApks()
    }

    fun taskKeyFor(asset: ApkAsset): String = asset.downloadUrl

    fun enqueueDownload(asset: ApkAsset, appFullName: String) {
        val key = taskKeyFor(asset)
        val existingJob = activeJobs[key]
        if (existingJob?.isActive == true) return

        val safeName = sanitizeFileName(asset.name.ifBlank { "${appFullName.replace('/', '_')}_${asset.releaseTag}.apk" })
        val targetFile = File(apkDirectory, safeName)
        val tempFile = File(apkDirectory, "$safeName.part")

        updateTask(
            DownloadTask(
                key = key,
                fileName = safeName,
                appFullName = appFullName,
                releaseTag = asset.releaseTag,
                downloadUrl = asset.downloadUrl,
                state = DownloadState.Downloading(
                    progress = 0f,
                    downloadedBytes = 0L,
                    totalBytes = asset.sizeBytes
                ),
                updatedAtMs = System.currentTimeMillis()
            )
        )

        val job = scope.launch {
            try {
                val request = Request.Builder()
                    .url(asset.downloadUrl)
                    .header("User-Agent", "GitStore-Android/1.0")
                    .build()

                okHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IllegalStateException("下载失败（HTTP ${response.code}）")
                    }
                    val body = response.body ?: throw IllegalStateException("响应体为空")
                    val contentLength = body.contentLength().takeIf { it > 0L } ?: asset.sizeBytes
                    val digest = MessageDigest.getInstance("SHA-256")
                    var downloaded = 0L
                    var lastEmitMs = 0L

                    body.byteStream().use { input ->
                        FileOutputStream(tempFile).use { output ->
                            val buffer = ByteArray(16 * 1024)
                            while (isActive) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                digest.update(buffer, 0, read)
                                downloaded += read

                                val now = System.currentTimeMillis()
                                if (now - lastEmitMs >= 120L || (contentLength > 0L && downloaded >= contentLength)) {
                                    lastEmitMs = now
                                    val progress = if (contentLength > 0L) {
                                        (downloaded.toFloat() / contentLength.toFloat()).coerceIn(0f, 1f)
                                    } else {
                                        0f
                                    }
                                    updateTaskState(
                                        key = key,
                                        state = DownloadState.Downloading(
                                            progress = progress,
                                            downloadedBytes = downloaded,
                                            totalBytes = contentLength
                                        )
                                    )
                                }
                            }
                            output.flush()
                        }
                    }

                    if (!isActive) {
                        tempFile.delete()
                        throw CancellationException("下载已取消")
                    }

                    if (targetFile.exists()) {
                        targetFile.delete()
                    }
                    if (!tempFile.renameTo(targetFile)) {
                        tempFile.copyTo(targetFile, overwrite = true)
                        tempFile.delete()
                    }

                    val sha256Hex = digest.digest().joinToString("") { "%02x".format(it) }
                    updateTaskState(
                        key = key,
                        state = DownloadState.Completed(
                            filePath = targetFile.absolutePath,
                            sha256 = sha256Hex
                        )
                    )
                }
            } catch (e: CancellationException) {
                tempFile.delete()
                updateTaskState(
                    key = key,
                    state = DownloadState.Failed("已取消下载")
                )
                throw e
            } catch (e: Exception) {
                tempFile.delete()
                updateTaskState(
                    key = key,
                    state = DownloadState.Failed(e.message ?: "下载失败")
                )
            } finally {
                activeJobs.remove(key)
            }
        }

        activeJobs[key] = job
    }

    fun cancelDownload(key: String) {
        activeJobs.remove(key)?.cancel()
    }

    fun removeTask(key: String) {
        activeJobs.remove(key)?.cancel()
        _tasks.update { current -> current - key }
    }

    fun deleteApk(filePath: String): Boolean {
        val file = File(filePath)
        val deleted = if (file.exists()) file.delete() else false
        _tasks.update { current ->
            current.filterValues { task ->
                val state = task.state
                !(state is DownloadState.Completed && state.filePath == filePath)
            }
        }
        return deleted
    }

    fun refreshLocalApks() {
        val files = apkDirectory.listFiles { file ->
            file.isFile && file.name.lowercase().endsWith(".apk")
        }?.sortedByDescending { it.lastModified() }.orEmpty()

        _tasks.update { existing ->
            val mutable = existing.toMutableMap()
            files.forEach { file ->
                val alreadyTracked = mutable.values.any { task ->
                    val state = task.state
                    state is DownloadState.Completed && state.filePath == file.absolutePath
                }
                if (!alreadyTracked) {
                    val key = "local:${file.absolutePath}"
                    mutable[key] = DownloadTask(
                        key = key,
                        fileName = file.name,
                        appFullName = "已下载安装包",
                        releaseTag = "本地",
                        downloadUrl = "",
                        state = DownloadState.Completed(
                            filePath = file.absolutePath,
                            sha256 = null
                        ),
                        updatedAtMs = file.lastModified()
                    )
                }
            }
            mutable
        }
    }

    fun canRequestPackageInstalls(context: Context): Boolean =
        context.packageManager.canRequestPackageInstalls()

    fun createUnknownSourcesSettingsIntent(context: Context): Intent =
        Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).apply {
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }

    fun installApk(context: Context, filePath: String): Result<Unit> = runCatching {
        val file = File(filePath)
        if (!file.exists()) {
            throw FileNotFoundException("APK 文件不存在：$filePath")
        }
        if (!canRequestPackageInstalls(context)) {
            throw SecurityException("请先允许 GitStore 安装未知应用")
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        context.startActivity(intent)
    }

    private fun updateTask(task: DownloadTask) {
        _tasks.update { current -> current + (task.key to task) }
    }

    private fun updateTaskState(key: String, state: DownloadState) {
        _tasks.update { current ->
            val old = current[key] ?: return@update current
            current + (key to old.copy(state = state, updatedAtMs = System.currentTimeMillis()))
        }
    }

    private fun sanitizeFileName(raw: String): String {
        val sanitized = raw.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return if (sanitized.lowercase().endsWith(".apk")) sanitized else "$sanitized.apk"
    }
}
