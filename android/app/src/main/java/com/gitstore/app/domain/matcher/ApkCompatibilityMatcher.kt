package com.gitstore.app.domain.matcher

import com.gitstore.app.domain.model.ApkAsset
import com.gitstore.app.domain.model.ApkCompatibility
import com.gitstore.app.domain.model.ApkStatus
import com.gitstore.app.domain.model.ReleaseSummary
import com.gitstore.app.domain.model.RepoDetail
import com.gitstore.app.domain.model.RepoInspectResponse

data class RawReleaseAsset(
    val id: Long,
    val name: String,
    val sizeBytes: Long,
    val downloadUrl: String,
    val downloadCount: Int = 0,
    val digest: String? = null
)

data class RawRelease(
    val id: Long,
    val tagName: String,
    val name: String = "",
    val body: String = "",
    val publishedAt: String = "",
    val prerelease: Boolean = false,
    val htmlUrl: String = "",
    val assets: List<RawReleaseAsset> = emptyList()
)

data class AbiMatchResult(
    val detectedAbi: String,
    val compatibility: ApkCompatibility,
    val score: Int
)

object ApkCompatibilityMatcher {

    val DEFAULT_DEVICE_ABIS: List<String> = listOf("arm64-v8a", "armeabi-v7a")

    private val ARM64_REGEX = Regex(
        "(?:^|[^a-z0-9])(arm64[-_]?v8a|arm64|aarch64|v8a)(?:[^a-z0-9]|$)",
        RegexOption.IGNORE_CASE
    )
    private val ARM32_REGEX = Regex(
        "(?:^|[^a-z0-9])(armeabi[-_]?v7a|armeabi|armv7[al]?|arm32|v7a)(?:[^a-z0-9]|$)",
        RegexOption.IGNORE_CASE
    )
    private val X86_64_REGEX = Regex(
        "(?:^|[^a-z0-9])(x86[-_]?64|amd64|x64)(?:[^a-z0-9]|$)",
        RegexOption.IGNORE_CASE
    )
    private val X86_REGEX = Regex(
        "(?:^|[^a-z0-9])(x86|i686|i386|ia32)(?:[^a-z0-9]|$)",
        RegexOption.IGNORE_CASE
    )
    private val UNIVERSAL_REGEX = Regex(
        "(?:^|[^a-z0-9])(universal|noarch|fat|all|multi)(?:[^a-z0-9]|$)",
        RegexOption.IGNORE_CASE
    )
    private val DEBUG_OR_UNSIGNED_REGEX = Regex(
        "(?:^|[^a-z0-9])(debug|unsigned)(?:[^a-z0-9]|$)",
        RegexOption.IGNORE_CASE
    )
    private val RELEASE_TAG_REGEX = Regex(
        "(?:^|[^a-z0-9])release(?:[^a-z0-9]|$)",
        RegexOption.IGNORE_CASE
    )

    fun isApkFileName(fileName: String): Boolean =
        fileName.trim().lowercase().endsWith(".apk")

    fun detectAbi(fileName: String): String {
        val base = fileName.trim().lowercase().removeSuffix(".apk")
        // Check explicit multi-arch / universal tags first if multiple ABIs aren't uniquely specified
        if (UNIVERSAL_REGEX.containsMatchIn(base)) return "universal"
        // Check 64-bit variants before 32-bit variants so arm64-v8a never matches arm, x86_64 never matches x86
        if (ARM64_REGEX.containsMatchIn(base)) return "arm64-v8a"
        if (ARM32_REGEX.containsMatchIn(base)) return "armeabi-v7a"
        if (X86_64_REGEX.containsMatchIn(base)) return "x86_64"
        if (X86_REGEX.containsMatchIn(base)) return "x86"
        return "unknown"
    }

    fun matchAbi(detectedAbi: String, deviceAbis: List<String>): AbiMatchResult {
        val normalizedDeviceAbis = deviceAbis
            .map { normalizeAbi(it) }
            .filter { it.isNotBlank() }
            .ifEmpty { DEFAULT_DEVICE_ABIS }

        val abi = normalizeAbi(detectedAbi)

        val exactIndex = normalizedDeviceAbis.indexOf(abi)
        if (exactIndex >= 0) {
            val score = (100 - exactIndex * 8).coerceAtLeast(80)
            return AbiMatchResult(abi, ApkCompatibility.EXACT_MATCH, score)
        }

        if (abi == "universal") {
            return AbiMatchResult("universal", ApkCompatibility.UNIVERSAL, 75)
        }

        if (abi == "unknown") {
            return AbiMatchResult("unknown", ApkCompatibility.UNIVERSAL, 68)
        }

        if (abi == "armeabi-v7a" && "arm64-v8a" in normalizedDeviceAbis) {
            return AbiMatchResult(abi, ApkCompatibility.FALLBACK_COMPATIBLE, 40)
        }

        if (abi == "x86" && "x86_64" in normalizedDeviceAbis) {
            return AbiMatchResult(abi, ApkCompatibility.FALLBACK_COMPATIBLE, 40)
        }

        return AbiMatchResult(abi, ApkCompatibility.INCOMPATIBLE, 0)
    }

    fun scoreAsset(fileName: String, deviceAbis: List<String>, isPrerelease: Boolean = false): AbiMatchResult {
        val baseMatch = matchAbi(detectAbi(fileName), deviceAbis)
        if (baseMatch.compatibility == ApkCompatibility.INCOMPATIBLE) return baseMatch
        var adjusted = baseMatch.score
        val lower = fileName.lowercase()
        if (RELEASE_TAG_REGEX.containsMatchIn(lower)) adjusted += 2
        if (DEBUG_OR_UNSIGNED_REGEX.containsMatchIn(lower)) adjusted -= 5
        if (!isPrerelease) adjusted += 4
        return baseMatch.copy(score = adjusted.coerceAtLeast(1))
    }

    fun evaluateReleases(
        repo: RepoDetail,
        rawReleases: List<RawRelease>,
        deviceAbis: List<String> = DEFAULT_DEVICE_ABIS,
        includePrerelease: Boolean = false,
        cachedAt: String = ""
    ): RepoInspectResponse {
        val normalizedAbis = deviceAbis
            .map { normalizeAbi(it) }
            .filter { it.isNotBlank() }
            .ifEmpty { DEFAULT_DEVICE_ABIS }

        if (rawReleases.isEmpty()) {
            return RepoInspectResponse(
                repo = repo,
                apkStatus = ApkStatus.NO_RELEASES,
                statusMessage = "该仓库暂未发布任何 Release",
                recommendedApk = null,
                latestRelease = null,
                releases = emptyList(),
                cachedAt = cachedAt
            )
        }

        val candidateReleases = if (includePrerelease) {
            rawReleases
        } else {
            rawReleases.filter { !it.prerelease }
        }

        if (candidateReleases.isEmpty()) {
            return RepoInspectResponse(
                repo = repo,
                apkStatus = ApkStatus.NO_RELEASES,
                statusMessage = "该仓库仅包含预发布版本（Pre-release），可在设置中开启「包含预发布版本」后重试",
                recommendedApk = null,
                latestRelease = null,
                releases = emptyList(),
                cachedAt = cachedAt
            )
        }

        val releaseSummaries = candidateReleases.map { raw ->
            val apkAssets = raw.assets
                .filter { isApkFileName(it.name) }
                .map { asset ->
                    val match = scoreAsset(asset.name, normalizedAbis, isPrerelease = raw.prerelease)
                    ApkAsset(
                        id = asset.id,
                        name = asset.name,
                        sizeBytes = asset.sizeBytes,
                        downloadUrl = asset.downloadUrl,
                        downloadCount = asset.downloadCount,
                        detectedAbi = match.detectedAbi,
                        compatibility = match.compatibility,
                        score = match.score,
                        isPrerelease = raw.prerelease,
                        releaseTag = raw.tagName,
                        publishedAt = raw.publishedAt,
                        sha256 = asset.digest?.removePrefix("sha256:")?.takeIf { it.isNotBlank() }
                    )
                }
                .sortedWith(
                    compareByDescending<ApkAsset> { it.score }
                        .thenByDescending { it.downloadCount }
                )

            ReleaseSummary(
                id = raw.id,
                tagName = raw.tagName,
                name = raw.name.ifBlank { raw.tagName },
                body = raw.body,
                publishedAt = raw.publishedAt,
                prerelease = raw.prerelease,
                htmlUrl = raw.htmlUrl,
                apkAssets = apkAssets,
                totalAssetCount = raw.assets.size
            )
        }

        val latestRelease = releaseSummaries.firstOrNull()
        val allApkAssets = releaseSummaries.flatMap { it.apkAssets }

        if (allApkAssets.isEmpty()) {
            val latestTag = latestRelease?.tagName.orEmpty()
            val assetCount = latestRelease?.totalAssetCount ?: 0
            val message = if (assetCount > 0) {
                "最新版本 $latestTag 包含 $assetCount 个文件，但未找到 .apk 安装包"
            } else {
                "已检测到 ${releaseSummaries.size} 个 Release，但均未包含 .apk 安装包"
            }
            return RepoInspectResponse(
                repo = repo,
                apkStatus = ApkStatus.NO_APK_ASSETS,
                statusMessage = message,
                recommendedApk = null,
                latestRelease = latestRelease,
                releases = releaseSummaries,
                cachedAt = cachedAt
            )
        }

        // Prefer compatible APK from latest stable release first; fall back to prerelease/older compatible release.
        val recommended = releaseSummaries
            .sortedBy { if (it.prerelease) 1 else 0 }
            .firstNotNullOfOrNull { release ->
                release.apkAssets.firstOrNull { it.compatibility != ApkCompatibility.INCOMPATIBLE }
            }

        if (recommended == null) {
            val foundAbis = allApkAssets.map { it.detectedAbi }.distinct().joinToString("、")
            return RepoInspectResponse(
                repo = repo,
                apkStatus = ApkStatus.NO_COMPATIBLE_ABI,
                statusMessage = "发现 APK 安装包（$foundAbis），但均不适配当前设备架构（${normalizedAbis.joinToString(" / ")}）",
                recommendedApk = null,
                latestRelease = latestRelease,
                releases = releaseSummaries,
                cachedAt = cachedAt
            )
        }

        val fromOlderRelease = latestRelease != null && recommended.releaseTag != latestRelease.tagName
        val compatText = when (recommended.compatibility) {
            ApkCompatibility.EXACT_MATCH -> "完美适配 ${recommended.detectedAbi}"
            ApkCompatibility.UNIVERSAL -> if (recommended.detectedAbi == "universal") "通用架构包 (universal)" else "未标注架构（按通用包处理）"
            ApkCompatibility.FALLBACK_COMPATIBLE -> "兼容回退架构 (${recommended.detectedAbi})"
            ApkCompatibility.INCOMPATIBLE -> "不兼容"
        }
        val statusMessage = if (fromOlderRelease) {
            "最新版本 ${latestRelease?.tagName} 无适配 APK，已推荐历史版本 ${recommended.releaseTag}：$compatText"
        } else {
            "已找到适配安装包：$compatText"
        }

        return RepoInspectResponse(
            repo = repo,
            apkStatus = ApkStatus.COMPATIBLE_FOUND,
            statusMessage = statusMessage,
            recommendedApk = recommended,
            latestRelease = latestRelease,
            releases = releaseSummaries,
            cachedAt = cachedAt
        )
    }

    private fun normalizeAbi(raw: String): String = when (raw.trim().lowercase()) {
        "arm64", "aarch64", "v8a", "arm64_v8a" -> "arm64-v8a"
        "armeabi", "armv7", "armv7l", "arm32", "v7a", "armeabi_v7a" -> "armeabi-v7a"
        "amd64", "x64", "x86-64", "x86_64" -> "x86_64"
        "i686", "i386", "ia32", "x86" -> "x86"
        else -> raw.trim().lowercase()
    }
}
