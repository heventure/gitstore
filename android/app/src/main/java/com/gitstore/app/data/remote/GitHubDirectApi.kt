package com.gitstore.app.data.remote

import com.gitstore.app.domain.matcher.RawRelease
import com.gitstore.app.domain.matcher.RawReleaseAsset
import com.gitstore.app.domain.model.AppSummary
import com.gitstore.app.domain.model.RepoDetail
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Path
import retrofit2.http.Query

@Serializable
data class GhOwnerDto(
    val login: String = "",
    @SerialName("avatar_url") val avatarUrl: String = ""
)

@Serializable
data class GhLicenseDto(
    @SerialName("spdx_id") val spdxId: String? = null,
    val name: String? = null
)

@Serializable
data class GhRepoDto(
    val id: Long = 0L,
    val name: String = "",
    @SerialName("full_name") val fullName: String = "",
    val owner: GhOwnerDto = GhOwnerDto(),
    val description: String? = null,
    @SerialName("stargazers_count") val stargazersCount: Int = 0,
    @SerialName("forks_count") val forksCount: Int = 0,
    @SerialName("open_issues_count") val openIssuesCount: Int = 0,
    val language: String? = null,
    val license: GhLicenseDto? = null,
    val topics: List<String> = emptyList(),
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
    @SerialName("pushed_at") val pushedAt: String? = null,
    @SerialName("created_at") val createdAt: String = ""
) {
    fun toAppSummary(category: String = "tools", hasApk: Boolean? = null): AppSummary = AppSummary(
        owner = owner.login,
        name = name,
        fullName = fullName.ifBlank { "${owner.login}/$name" },
        displayName = name,
        description = description.orEmpty(),
        category = category,
        stars = stargazersCount,
        forks = forksCount,
        language = language,
        avatarUrl = owner.avatarUrl,
        htmlUrl = htmlUrl,
        latestVersion = null,
        hasApk = hasApk,
        updatedAt = pushedAt ?: updatedAt,
        risingScore = 0.0
    )

    fun toRepoDetail(): RepoDetail = RepoDetail(
        owner = owner.login,
        name = name,
        fullName = fullName.ifBlank { "${owner.login}/$name" },
        description = description.orEmpty(),
        stars = stargazersCount,
        forks = forksCount,
        language = language,
        license = license?.spdxId?.takeIf { it != "NOASSERTION" } ?: license?.name,
        topics = topics,
        avatarUrl = owner.avatarUrl,
        htmlUrl = htmlUrl,
        updatedAt = pushedAt ?: updatedAt,
        createdAt = createdAt,
        openIssues = openIssuesCount
    )
}

@Serializable
data class GhSearchReposResponse(
    @SerialName("total_count") val totalCount: Int = 0,
    @SerialName("incomplete_results") val incompleteResults: Boolean = false,
    val items: List<GhRepoDto> = emptyList()
)

@Serializable
data class GhReleaseAssetDto(
    val id: Long = 0L,
    val name: String = "",
    val size: Long = 0L,
    @SerialName("browser_download_url") val browserDownloadUrl: String = "",
    @SerialName("download_count") val downloadCount: Int = 0,
    val digest: String? = null
)

@Serializable
data class GhReleaseDto(
    val id: Long = 0L,
    @SerialName("tag_name") val tagName: String = "",
    val name: String? = null,
    val body: String? = null,
    @SerialName("published_at") val publishedAt: String? = null,
    val prerelease: Boolean = false,
    val draft: Boolean = false,
    @SerialName("html_url") val htmlUrl: String = "",
    val assets: List<GhReleaseAssetDto> = emptyList()
) {
    fun toRawRelease(): RawRelease = RawRelease(
        id = id,
        tagName = tagName,
        name = name.orEmpty(),
        body = body.orEmpty(),
        publishedAt = publishedAt.orEmpty(),
        prerelease = prerelease,
        htmlUrl = htmlUrl,
        assets = assets.map {
            RawReleaseAsset(
                id = it.id,
                name = it.name,
                sizeBytes = it.size,
                downloadUrl = it.browserDownloadUrl,
                downloadCount = it.downloadCount,
                digest = it.digest
            )
        }
    )
}

interface GitHubDirectApi {

    @GET("search/repositories")
    suspend fun searchRepositories(
        @Query("q") query: String,
        @Query("sort") sort: String = "stars",
        @Query("order") order: String = "desc",
        @Query("page") page: Int = 1,
        @Query("per_page") perPage: Int = 20,
        @Header("Authorization") authorization: String? = null
    ): GhSearchReposResponse

    @GET("users/{owner}/repos")
    suspend fun listUserRepos(
        @Path("owner") owner: String,
        @Query("sort") sort: String = "updated",
        @Query("per_page") perPage: Int = 30,
        @Query("page") page: Int = 1,
        @Header("Authorization") authorization: String? = null
    ): List<GhRepoDto>

    @GET("repos/{owner}/{repo}")
    suspend fun getRepo(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Header("Authorization") authorization: String? = null
    ): GhRepoDto

    @GET("repos/{owner}/{repo}/releases")
    suspend fun listReleases(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Query("per_page") perPage: Int = 20,
        @Header("Authorization") authorization: String? = null
    ): List<GhReleaseDto>
}
