package com.gitstore.app.data.remote

import com.gitstore.app.domain.model.DiscoverResponse
import com.gitstore.app.domain.model.HealthResponse
import com.gitstore.app.domain.model.RankingsResponse
import com.gitstore.app.domain.model.RepoInspectResponse
import com.gitstore.app.domain.model.SearchResponse
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

interface GitStoreApi {

    @GET("api/health")
    suspend fun health(): HealthResponse

    @GET("api/discover")
    suspend fun discover(): DiscoverResponse

    @GET("api/rankings")
    suspend fun rankings(
        @Query("type") type: String,
        @Query("category") category: String = "",
        @Query("page") page: Int = 1,
        @Query("per_page") perPage: Int = 20
    ): RankingsResponse

    @GET("api/search")
    suspend fun search(
        @Query("q") query: String,
        @Query("mode") mode: String = "auto",
        @Query("page") page: Int = 1
    ): SearchResponse

    @GET("api/repos/{owner}/{repo}/inspect")
    suspend fun inspectRepo(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Query("abi") abi: String,
        @Query("include_prerelease") includePrerelease: Boolean = false
    ): RepoInspectResponse
}
