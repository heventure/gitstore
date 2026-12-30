package com.gitstore.app.domain.model

import com.gitstore.app.BuildConfig
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

val DEFAULT_BACKEND_URL: String = BuildConfig.DEFAULT_BACKEND_URL

@Serializable
enum class ApkStatus {
    COMPATIBLE_FOUND,
    NO_RELEASES,
    NO_APK_ASSETS,
    NO_COMPATIBLE_ABI
}

@Serializable
enum class ApkCompatibility {
    EXACT_MATCH,
    UNIVERSAL,
    FALLBACK_COMPATIBLE,
    INCOMPATIBLE
}

@Serializable
enum class RankingType(val apiValue: String, val label: String) {
    @SerialName("top_stars")
    TOP_STARS("top_stars", "高星榜"),

    @SerialName("rising")
    RISING("rising", "快速飙升"),

    @SerialName("recent")
    RECENT("recent", "近期更新")
}

@Serializable
enum class SearchKind {
    @SerialName("direct_repo")
    DIRECT_REPO,

    @SerialName("author")
    AUTHOR,

    @SerialName("search")
    SEARCH
}

@Serializable
data class HealthResponse(
    val status: String = "ok",
    val service: String = "gitstore-api",
    val rateLimitConfigured: Boolean = false,
    val timestamp: String = ""
)

@Serializable
data class CategoryItem(
    val id: String,
    val name: String,
    val icon: String = "apps",
    val count: Int = 0
)

@Serializable
data class AppSummary(
    val owner: String,
    val name: String,
    val fullName: String,
    val displayName: String = name,
    val description: String = "",
    val category: String = "tools",
    val stars: Int = 0,
    val forks: Int = 0,
    val language: String? = null,
    val avatarUrl: String = "",
    val htmlUrl: String = "",
    val latestVersion: String? = null,
    val hasApk: Boolean? = null,
    val updatedAt: String = "",
    val risingScore: Double = 0.0
)

@Serializable
data class RankedAppSummary(
    val owner: String,
    val name: String,
    val fullName: String,
    val displayName: String = name,
    val description: String = "",
    val category: String = "tools",
    val stars: Int = 0,
    val forks: Int = 0,
    val language: String? = null,
    val avatarUrl: String = "",
    val htmlUrl: String = "",
    val latestVersion: String? = null,
    val hasApk: Boolean? = null,
    val updatedAt: String = "",
    val risingScore: Double = 0.0,
    val rank: Int = 0,
    val badgeText: String? = null
) {
    fun toAppSummary(): AppSummary = AppSummary(
        owner = owner,
        name = name,
        fullName = fullName,
        displayName = displayName,
        description = description,
        category = category,
        stars = stars,
        forks = forks,
        language = language,
        avatarUrl = avatarUrl,
        htmlUrl = htmlUrl,
        latestVersion = latestVersion,
        hasApk = hasApk,
        updatedAt = updatedAt,
        risingScore = risingScore
    )
}

@Serializable
data class DiscoverResponse(
    val featured: List<AppSummary> = emptyList(),
    val risingPreview: List<AppSummary> = emptyList(),
    val categories: List<CategoryItem> = emptyList(),
    val updatedAt: String = ""
)

@Serializable
data class RankingsResponse(
    val type: String = RankingType.TOP_STARS.apiValue,
    val items: List<RankedAppSummary> = emptyList(),
    val page: Int = 1,
    val hasMore: Boolean = false,
    val cachedAt: String = "",
    val source: String = "live"
)

@Serializable
data class SearchResponse(
    val kind: SearchKind = SearchKind.SEARCH,
    val owner: String? = null,
    val repo: String? = null,
    val query: String? = null,
    val items: List<AppSummary> = emptyList(),
    val totalCount: Int = 0,
    val page: Int = 1
)

@Serializable
data class RepoDetail(
    val owner: String,
    val name: String,
    val fullName: String,
    val description: String = "",
    val stars: Int = 0,
    val forks: Int = 0,
    val language: String? = null,
    val license: String? = null,
    val topics: List<String> = emptyList(),
    val avatarUrl: String = "",
    val htmlUrl: String = "",
    val updatedAt: String = "",
    val createdAt: String = "",
    val openIssues: Int = 0
)

@Serializable
data class ApkAsset(
    val id: Long,
    val name: String,
    val sizeBytes: Long = 0L,
    val downloadUrl: String,
    val downloadCount: Int = 0,
    val detectedAbi: String = "unknown",
    val compatibility: ApkCompatibility = ApkCompatibility.UNIVERSAL,
    val score: Int = 0,
    val isPrerelease: Boolean = false,
    val releaseTag: String = "",
    val publishedAt: String = "",
    val sha256: String? = null
)

@Serializable
data class ReleaseSummary(
    val id: Long,
    val tagName: String,
    val name: String = "",
    val body: String = "",
    val publishedAt: String = "",
    val prerelease: Boolean = false,
    val htmlUrl: String = "",
    val apkAssets: List<ApkAsset> = emptyList(),
    val totalAssetCount: Int = 0
)

@Serializable
data class RepoInspectResponse(
    val repo: RepoDetail,
    val apkStatus: ApkStatus,
    val statusMessage: String,
    val recommendedApk: ApkAsset? = null,
    val latestRelease: ReleaseSummary? = null,
    val releases: List<ReleaseSummary> = emptyList(),
    val cachedAt: String = ""
)

data class AppSettings(
    val backendBaseUrl: String = DEFAULT_BACKEND_URL,
    val useDirectGitHub: Boolean = false,
    val githubToken: String = "",
    val includePrereleases: Boolean = false,
    val searchHistory: List<String> = emptyList()
)

sealed interface DownloadState {
    data object Idle : DownloadState
    data class Downloading(
        val progress: Float,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : DownloadState
    data class Completed(
        val filePath: String,
        val sha256: String? = null
    ) : DownloadState
    data class Failed(
        val message: String
    ) : DownloadState
}

data class DownloadTask(
    val key: String,
    val fileName: String,
    val appFullName: String,
    val releaseTag: String,
    val downloadUrl: String,
    val state: DownloadState = DownloadState.Idle,
    val updatedAtMs: Long = 0L
)

sealed interface ParsedGitHubInput {
    data class RepoTarget(
        val owner: String,
        val repo: String,
        val releaseTag: String? = null
    ) : ParsedGitHubInput

    data class AuthorTarget(
        val owner: String
    ) : ParsedGitHubInput

    data class SearchQuery(
        val query: String
    ) : ParsedGitHubInput
}
