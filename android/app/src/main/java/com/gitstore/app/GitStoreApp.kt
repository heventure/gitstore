package com.gitstore.app

import android.app.Application
import android.content.Context
import android.os.Build
import com.gitstore.app.data.download.ApkDownloadManager
import com.gitstore.app.data.local.PreferencesStore
import com.gitstore.app.data.remote.GitHubDirectApi
import com.gitstore.app.data.repository.AppStoreRepository
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

class AppContainer(context: Context) {

    val deviceAbis: List<String> = Build.SUPPORTED_ABIS
        ?.filter { it.isNotBlank() }
        ?.takeIf { it.isNotEmpty() }
        ?: listOf("arm64-v8a", "armeabi-v7a")

    val json: Json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .apply {
            if (BuildConfig.DEBUG) {
                addInterceptor(
                    HttpLoggingInterceptor().apply {
                        level = HttpLoggingInterceptor.Level.BASIC
                    }
                )
            }
        }
        .build()

    private val downloadOkHttpClient: OkHttpClient = okHttpClient.newBuilder()
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    private val githubOkHttpClient: OkHttpClient = okHttpClient.newBuilder()
        .addInterceptor { chain ->
            val request = chain.request().newBuilder()
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "GitStore-Android/1.0")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .build()
            chain.proceed(request)
        }
        .build()

    private val gitHubDirectApi: GitHubDirectApi = Retrofit.Builder()
        .baseUrl("https://api.github.com/")
        .client(githubOkHttpClient)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(GitHubDirectApi::class.java)

    val preferencesStore: PreferencesStore = PreferencesStore(context.applicationContext)

    val downloadManager: ApkDownloadManager = ApkDownloadManager(
        context = context.applicationContext,
        okHttpClient = downloadOkHttpClient
    )

    val repository: AppStoreRepository = AppStoreRepository(
        preferencesStore = preferencesStore,
        okHttpClient = okHttpClient,
        json = json,
        gitHubDirectApi = gitHubDirectApi,
        deviceAbis = deviceAbis
    )
}

class GitStoreApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
