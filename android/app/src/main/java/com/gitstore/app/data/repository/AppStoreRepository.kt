package com.gitstore.app.data.repository

import com.gitstore.app.data.local.CuratedCatalog
import com.gitstore.app.data.local.PreferencesStore
import com.gitstore.app.data.remote.GitHubDirectApi
import com.gitstore.app.data.remote.GitStoreApi
import com.gitstore.app.domain.matcher.ApkCompatibilityMatcher
import com.gitstore.app.domain.model.AppSummary
import com.gitstore.app.domain.model.DiscoverResponse
import com.gitstore.app.domain.model.HealthResponse
import com.gitstore.app.domain.model.ParsedGitHubInput
import com.gitstore.app.domain.model.RankedAppSummary
import com.gitstore.app.domain.model.RankingType
import com.gitstore.app.domain.model.RankingsResponse
import com.gitstore.app.domain.model.RepoInspectResponse
import com.gitstore.app.domain.model.SearchKind
import com.gitstore.app.domain.model.SearchResponse
import com.gitstore.app.domain.parser.GitHubInputParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max

class AppStoreRepository(
    private val preferencesStore: PreferencesStore,
    private val okHttpClient: OkHttpClient,
    private val json: Json,
    private val gitHubDirectApi: GitHubDirectApi,
    private val deviceAbis: List<String>
) {
    private val apiCache = ConcurrentHashMap<String, GitStoreApi>()
    private val jsonMediaType = "application/json".toMediaType()

    private fun getBackendApi(baseUrl: String): GitStoreApi {
        val normalized = PreferencesStore.normalizeBaseUrl(baseUrl)
        return apiCache.getOrPut(normalized) {
            Retrofit.Builder()
                .baseUrl(normalized)
                .client(okHttpClient)
                .addConverterFactory(json.asConverterFactory(jsonMediaType))
                .build()
                .create(GitStoreApi::class.java)
        }
    }

    private fun authHeader(token: String): String? =
        token.trim().takeIf { it.isNotEmpty() }?.let { "Bearer $it" }

    suspend fun checkBackendHealth(baseUrl: String): Result<HealthResponse> =
        runCatchingNonCancel {
            getBackendApi(baseUrl).health()
        }

    suspend fun getDiscover(): Result<DiscoverResponse> = runCatchingNonCancel {
        val settings = preferencesStore.settingsFlow.first()
        if (!settings.useDirectGitHub) {
            val backendResult = runCatchingNonCancel {
                getBackendApi(settings.backendBaseUrl).discover()
            }
            if (backendResult.isSuccess) return@runCatchingNonCancel backendResult.getOrThrow()
        }

        // Fallback to curated catalog merged with optional live rising preview
        val base = CuratedCatalog.discoverResponse()
        val liveRising = runCatchingNonCancel {
            val since = LocalDate.now().minusDays(180).toString()
            val response = gitHubDirectApi.searchRepositories(
                query = "android apk created:>$since stars:>30",
                sort = "stars",
                page = 1,
                perPage = 10,
                authorization = authHeader(settings.githubToken)
            )
            response.items.map { dto ->
                dto.toAppSummary(category = guessCategory(dto.topics, dto.description), hasApk = null)
                    .copy(risingScore = computeRisingScore(dto.stargazersCount, dto.createdAt))
            }.sortedByDescending { it.risingScore }
        }.getOrNull()

        if (!liveRising.isNullOrEmpty()) {
            base.copy(risingPreview = liveRising, updatedAt = Instant.now().toString())
        } else {
            base
        }
    }

    suspend fun getRankings(
        type: RankingType,
        category: String = "",
        page: Int = 1,
        perPage: Int = 20
    ): Result<RankingsResponse> = runCatchingNonCancel {
        val settings = preferencesStore.settingsFlow.first()
        if (!settings.useDirectGitHub) {
            val backendResult = runCatchingNonCancel {
                getBackendApi(settings.backendBaseUrl).rankings(
                    type = type.apiValue,
                    category = if (category == "all") "" else category,
                    page = page,
                    perPage = perPage
                )
            }
            if (backendResult.isSuccess) return@runCatchingNonCancel backendResult.getOrThrow()
        }

        val liveResult = runCatchingNonCancel {
            fetchLiveRankings(
                type = type,
                category = category,
                page = page,
                perPage = perPage,
                token = settings.githubToken
            )
        }
        if (liveResult.isSuccess && liveResult.getOrThrow().items.isNotEmpty()) {
            liveResult.getOrThrow()
        } else {
            CuratedCatalog.rankingsResponse(
                type = type,
                category = category,
                page = page,
                perPage = perPage
            )
        }
    }

    suspend fun search(
        query: String,
        mode: String = "auto",
        page: Int = 1
    ): Result<SearchResponse> = runCatchingNonCancel {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            return@runCatchingNonCancel SearchResponse(
                kind = SearchKind.SEARCH,
                query = "",
                items = emptyList(),
                totalCount = 0,
                page = 1
            )
        }

        val settings = preferencesStore.settingsFlow.first()
        if (!settings.useDirectGitHub) {
            val backendResult = runCatchingNonCancel {
                getBackendApi(settings.backendBaseUrl).search(
                    query = trimmed,
                    mode = mode,
                    page = page
                )
            }
            if (backendResult.isSuccess) return@runCatchingNonCancel backendResult.getOrThrow()
        }

        // Direct GitHub fallback
        val auth = authHeader(settings.githubToken)
        when (val parsed = GitHubInputParser.parse(trimmed, mode)) {
            is ParsedGitHubInput.RepoTarget -> {
                val repoResult = runCatchingNonCancel {
                    gitHubDirectApi.getRepo(parsed.owner, parsed.repo, auth).toAppSummary()
                }
                val fallbackLocal = CuratedCatalog.apps.find {
                    it.fullName.equals("${parsed.owner}/${parsed.repo}", ignoreCase = true)
                }
                val items = listOfNotNull(repoResult.getOrNull() ?: fallbackLocal)
                SearchResponse(
                    kind = SearchKind.DIRECT_REPO,
                    owner = parsed.owner,
                    repo = parsed.repo,
                    query = trimmed,
                    items = items,
                    totalCount = items.size,
                    page = 1
                )
            }

            is ParsedGitHubInput.AuthorTarget -> {
                val repos = gitHubDirectApi.listUserRepos(
                    owner = parsed.owner,
                    sort = "updated",
                    perPage = 30,
                    page = page,
                    authorization = auth
                ).map { dto ->
                    dto.toAppSummary(
                        category = guessCategory(dto.topics, dto.description),
                        hasApk = null
                    )
                }.sortedByDescending { it.stars }
                SearchResponse(
                    kind = SearchKind.AUTHOR,
                    owner = parsed.owner,
                    query = trimmed,
                    items = repos,
                    totalCount = repos.size,
                    page = page
                )
            }

            is ParsedGitHubInput.SearchQuery -> {
                val searchRes = runCatchingNonCancel {
                    val ghQuery = if (parsed.query.contains("android", ignoreCase = true)) {
                        parsed.query
                    } else {
                        "${parsed.query} android"
                    }
                    val resp = gitHubDirectApi.searchRepositories(
                        query = ghQuery,
                        sort = "stars",
                        page = page,
                        perPage = 20,
                        authorization = auth
                    )
                    SearchResponse(
                        kind = SearchKind.SEARCH,
                        query = parsed.query,
                        items = resp.items.map { dto ->
                            dto.toAppSummary(
                                category = guessCategory(dto.topics, dto.description),
                                hasApk = null
                            )
                        },
                        totalCount = resp.totalCount,
                        page = page
                    )
                }
                if (searchRes.isSuccess) {
                    searchRes.getOrThrow()
                } else {
                    val localMatches = CuratedCatalog.searchLocal(parsed.query)
                    if (localMatches.isNotEmpty()) {
                        SearchResponse(
                            kind = SearchKind.SEARCH,
                            query = parsed.query,
                            items = localMatches,
                            totalCount = localMatches.size,
                            page = 1
                        )
                    } else {
                        throw mapFriendlyError(searchRes.exceptionOrNull()!!)
                    }
                }
            }
        }
    }

    suspend fun inspectRepo(
        owner: String,
        repo: String,
        includePrerelease: Boolean? = null
    ): Result<RepoInspectResponse> = runCatchingNonCancel {
        val settings = preferencesStore.settingsFlow.first()
        val includePre = includePrerelease ?: settings.includePrereleases
        val abiParam = deviceAbis.joinToString(",")

        if (!settings.useDirectGitHub) {
            val backendResult = runCatchingNonCancel {
                getBackendApi(settings.backendBaseUrl).inspectRepo(
                    owner = owner,
                    repo = repo,
                    abi = abiParam,
                    includePrerelease = includePre
                )
            }
            if (backendResult.isSuccess) return@runCatchingNonCancel backendResult.getOrThrow()
        }

        val auth = authHeader(settings.githubToken)
        try {
            val repoDto = gitHubDirectApi.getRepo(owner, repo, auth)
            val releasesDto = gitHubDirectApi.listReleases(owner, repo, perPage = 20, authorization = auth)
                .filterNot { it.draft }
            ApkCompatibilityMatcher.evaluateReleases(
                repo = repoDto.toRepoDetail(),
                rawReleases = releasesDto.map { it.toRawRelease() },
                deviceAbis = deviceAbis,
                includePrerelease = includePre,
                cachedAt = Instant.now().toString()
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            throw mapFriendlyError(e)
        }
    }

    private suspend fun fetchLiveRankings(
        type: RankingType,
        category: String,
        page: Int,
        perPage: Int,
        token: String
    ): RankingsResponse {
        val categoryKeyword = when (category) {
            "tools" -> "tool OR utility"
            "media" -> "music OR video OR player"
            "reading" -> "reader OR manga OR rss"
            "clients" -> "client OR chat OR mail"
            "privacy" -> "privacy OR password OR firewall OR vpn"
            "dev" -> "terminal OR developer OR debug"
            else -> ""
        }
        val queryParts = mutableListOf("android", "apk")
        if (categoryKeyword.isNotEmpty()) queryParts += "($categoryKeyword)"
        val sort = when (type) {
            RankingType.TOP_STARS -> "stars"
            RankingType.RISING -> {
                queryParts += "created:>${LocalDate.now().minusDays(240)}"
                "stars"
            }
            RankingType.RECENT -> "updated"
        }

        val resp = gitHubDirectApi.searchRepositories(
            query = queryParts.joinToString(" "),
            sort = sort,
            page = page,
            perPage = perPage,
            authorization = authHeader(token)
        )

        val mapped = resp.items.map { dto ->
            val risingScore = computeRisingScore(dto.stargazersCount, dto.createdAt)
            dto.toAppSummary(
                category = category.ifBlank { guessCategory(dto.topics, dto.description) },
                hasApk = null
            ).copy(risingScore = risingScore)
        }

        val sorted = when (type) {
            RankingType.RISING -> mapped.sortedByDescending { it.risingScore }
            RankingType.RECENT -> mapped.sortedByDescending { it.updatedAt }
            RankingType.TOP_STARS -> mapped.sortedByDescending { it.stars }
        }

        val offset = (page - 1) * perPage
        val items = sorted.mapIndexed { idx, app ->
            val badge = when (type) {
                RankingType.RISING -> "热度 ${"%.0f".format(app.risingScore)}"
                RankingType.RECENT -> "近期更新"
                RankingType.TOP_STARS -> if (app.stars >= 1000) "★ ${"%.1f".format(app.stars / 1000.0)}k" else null
            }
            RankedAppSummary(
                owner = app.owner,
                name = app.name,
                fullName = app.fullName,
                displayName = app.displayName,
                description = app.description,
                category = app.category,
                stars = app.stars,
                forks = app.forks,
                language = app.language,
                avatarUrl = app.avatarUrl,
                htmlUrl = app.htmlUrl,
                latestVersion = app.latestVersion,
                hasApk = app.hasApk,
                updatedAt = app.updatedAt,
                risingScore = app.risingScore,
                rank = offset + idx + 1,
                badgeText = badge
            )
        }

        return RankingsResponse(
            type = type.apiValue,
            items = items,
            page = page,
            hasMore = offset + items.size < resp.totalCount.coerceAtMost(200),
            cachedAt = Instant.now().toString(),
            source = "live"
        )
    }

    private fun computeRisingScore(stars: Int, createdAt: String): Double {
        val ageDays = runCatching {
            val created = Instant.parse(createdAt)
            max(Duration.between(created, Instant.now()).toDays(), 1L)
        }.getOrDefault(180L)
        return (stars.toDouble() / ageDays.toDouble()) * 10.0
    }

    private fun guessCategory(topics: List<String>, description: String?): String {
        val text = (topics.joinToString(" ") + " " + description.orEmpty()).lowercase()
        return when {
            listOf("music", "video", "audio", "podcast", "media", "player", "youtube").any { it in text } -> "media"
            listOf("reader", "manga", "book", "comic", "rss", "epub", "novel").any { it in text } -> "reading"
            listOf("password", "privacy", "security", "firewall", "2fa", "totp", "vpn").any { it in text } -> "privacy"
            listOf("terminal", "shell", "debug", "git", "code", "dev", "adb").any { it in text } -> "dev"
            listOf("client", "chat", "mail", "matrix", "telegram", "mastodon").any { it in text } -> "clients"
            else -> "tools"
        }
    }

    private fun mapFriendlyError(throwable: Throwable): Exception {
        if (throwable is HttpException) {
            return when (throwable.code()) {
                404 -> IllegalStateException("未找到该 GitHub 仓库或作者")
                403, 429 -> IllegalStateException("GitHub API 请求频率受限，请在设置中配置 Token (PAT) 或部署缓存后端")
                else -> IllegalStateException("请求失败（HTTP ${throwable.code()}）")
            }
        }
        return if (throwable is Exception) throwable else RuntimeException(throwable.message, throwable)
    }

    private suspend inline fun <T> runCatchingNonCancel(block: suspend () -> T): Result<T> {
        return try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }
}
