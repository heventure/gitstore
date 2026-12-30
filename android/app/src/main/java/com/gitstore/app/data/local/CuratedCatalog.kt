package com.gitstore.app.data.local

import com.gitstore.app.domain.model.AppSummary
import com.gitstore.app.domain.model.CategoryItem
import com.gitstore.app.domain.model.DiscoverResponse
import com.gitstore.app.domain.model.RankedAppSummary
import com.gitstore.app.domain.model.RankingType
import com.gitstore.app.domain.model.RankingsResponse
import java.time.Instant

object CuratedCatalog {

    val categories: List<CategoryItem> = listOf(
        CategoryItem(id = "all", name = "全部", icon = "apps", count = 24),
        CategoryItem(id = "tools", name = "实用工具", icon = "build", count = 5),
        CategoryItem(id = "media", name = "影音娱乐", icon = "play_circle", count = 5),
        CategoryItem(id = "reading", name = "阅读漫画", icon = "menu_book", count = 4),
        CategoryItem(id = "clients", name = "第三方客户端", icon = "forum", count = 3),
        CategoryItem(id = "privacy", name = "隐私安全", icon = "shield", count = 4),
        CategoryItem(id = "dev", name = "开发极客", icon = "terminal", count = 3)
    )

    val apps: List<AppSummary> = listOf(
        AppSummary(
            owner = "localsend",
            name = "localsend",
            fullName = "localsend/localsend",
            displayName = "LocalSend",
            description = "开源跨平台局域网文件互传工具，无需联网、高速加密直传。",
            category = "tools",
            stars = 54000,
            forks = 2800,
            language = "Dart",
            avatarUrl = "https://github.com/localsend.png",
            htmlUrl = "https://github.com/localsend/localsend",
            latestVersion = "v1.16.1",
            hasApk = true,
            updatedAt = "2026-12-20T08:00:00Z",
            risingScore = 96.5
        ),
        AppSummary(
            owner = "ImranR98",
            name = "Obtainium",
            fullName = "ImranR98/Obtainium",
            displayName = "Obtainium",
            description = "直接从 GitHub/GitLab Release 获取并追踪 Android 应用更新。",
            category = "tools",
            stars = 9800,
            forks = 320,
            language = "Dart",
            avatarUrl = "https://github.com/ImranR98.png",
            htmlUrl = "https://github.com/ImranR98/Obtainium",
            latestVersion = "v1.1.38",
            hasApk = true,
            updatedAt = "2026-12-22T12:00:00Z",
            risingScore = 91.2
        ),
        AppSummary(
            owner = "JunkFood02",
            name = "Seal",
            fullName = "JunkFood02/Seal",
            displayName = "Seal",
            description = "基于 yt-dlp 的 Material You 音视频下载器，支持字幕与播放列表。",
            category = "media",
            stars = 18500,
            forks = 740,
            language = "Kotlin",
            avatarUrl = "https://github.com/JunkFood02.png",
            htmlUrl = "https://github.com/JunkFood02/Seal",
            latestVersion = "v1.13.1",
            hasApk = true,
            updatedAt = "2026-12-18T10:30:00Z",
            risingScore = 88.4
        ),
        AppSummary(
            owner = "TeamNewPipe",
            name = "NewPipe",
            fullName = "TeamNewPipe/NewPipe",
            displayName = "NewPipe",
            description = "轻量级无广告 YouTube 前端，支持后台播放、离线下载与本地订阅。",
            category = "media",
            stars = 32000,
            forks = 3100,
            language = "Java",
            avatarUrl = "https://github.com/TeamNewPipe.png",
            htmlUrl = "https://github.com/TeamNewPipe/NewPipe",
            latestVersion = "v0.27.5",
            hasApk = true,
            updatedAt = "2026-12-15T09:00:00Z",
            risingScore = 82.0
        ),
        AppSummary(
            owner = "mihonapp",
            name = "mihon",
            fullName = "mihonapp/mihon",
            displayName = "Mihon",
            description = "开源免费漫画阅读器（Tachiyomi 继任者），支持丰富图源扩展。",
            category = "reading",
            stars = 12400,
            forks = 580,
            language = "Kotlin",
            avatarUrl = "https://github.com/mihonapp.png",
            htmlUrl = "https://github.com/mihonapp/mihon",
            latestVersion = "v0.17.1",
            hasApk = true,
            updatedAt = "2026-12-21T16:00:00Z",
            risingScore = 94.0
        ),
        AppSummary(
            owner = "termux",
            name = "termux-app",
            fullName = "termux/termux-app",
            displayName = "Termux",
            description = "强大的 Android 终端模拟器与 Linux 环境，可运行 Python/Git/SSH。",
            category = "dev",
            stars = 37500,
            forks = 4000,
            language = "Java",
            avatarUrl = "https://github.com/termux.png",
            htmlUrl = "https://github.com/termux/termux-app",
            latestVersion = "v0.119.0-beta.1",
            hasApk = true,
            updatedAt = "2026-12-19T06:00:00Z",
            risingScore = 84.3
        ),
        AppSummary(
            owner = "RikkaApps",
            name = "Shizuku",
            fullName = "RikkaApps/Shizuku",
            displayName = "Shizuku",
            description = "让普通应用通过 adb 或 root 优雅调用系统 API 的基础框架。",
            category = "dev",
            stars = 13200,
            forks = 790,
            language = "Kotlin",
            avatarUrl = "https://github.com/RikkaApps.png",
            htmlUrl = "https://github.com/RikkaApps/Shizuku",
            latestVersion = "v13.5.4",
            hasApk = true,
            updatedAt = "2026-12-14T11:00:00Z",
            risingScore = 85.1
        ),
        AppSummary(
            owner = "breezy-weather",
            name = "breezy-weather",
            fullName = "breezy-weather/breezy-weather",
            displayName = "Breezy Weather",
            description = "精美的 Material 3 开源天气应用，支持多数据源与细腻动画。",
            category = "tools",
            stars = 6100,
            forks = 210,
            language = "Kotlin",
            avatarUrl = "https://github.com/breezy-weather.png",
            htmlUrl = "https://github.com/breezy-weather/breezy-weather",
            latestVersion = "v5.3.0",
            hasApk = true,
            updatedAt = "2026-12-23T09:15:00Z",
            risingScore = 92.6
        ),
        AppSummary(
            owner = "Ashinch",
            name = "ReadYou",
            fullName = "Ashinch/ReadYou",
            displayName = "Read You",
            description = "遵循 Material You 设计语言的现代开源 RSS 阅读器。",
            category = "reading",
            stars = 8200,
            forks = 340,
            language = "Kotlin",
            avatarUrl = "https://github.com/Ashinch.png",
            htmlUrl = "https://github.com/Ashinch/ReadYou",
            latestVersion = "v0.11.4",
            hasApk = true,
            updatedAt = "2026-12-12T15:00:00Z",
            risingScore = 80.7
        ),
        AppSummary(
            owner = "gedoor",
            name = "legado",
            fullName = "gedoor/legado",
            displayName = "阅读 (Legado)",
            description = "高度可定制的开源网络文学阅读工具，支持自定义书源规则与 TTS。",
            category = "reading",
            stars = 31500,
            forks = 4300,
            language = "Kotlin",
            avatarUrl = "https://github.com/gedoor.png",
            htmlUrl = "https://github.com/gedoor/legado",
            latestVersion = "3.24.12",
            hasApk = true,
            updatedAt = "2026-12-17T14:20:00Z",
            risingScore = 83.2
        ),
        AppSummary(
            owner = "OuterTune",
            name = "OuterTune",
            fullName = "OuterTune/OuterTune",
            displayName = "OuterTune",
            description = "支持本地音乐与 YouTube Music 同步的 Material 3 音乐播放器。",
            category = "media",
            stars = 4200,
            forks = 200,
            language = "Kotlin",
            avatarUrl = "https://github.com/OuterTune.png",
            htmlUrl = "https://github.com/OuterTune/OuterTune",
            latestVersion = "v0.7.5",
            hasApk = true,
            updatedAt = "2026-12-24T05:00:00Z",
            risingScore = 93.4
        ),
        AppSummary(
            owner = "AntennaPod",
            name = "AntennaPod",
            fullName = "AntennaPod/AntennaPod",
            displayName = "AntennaPod",
            description = "功能完备的开源播客客户端，无追踪、支持订阅导入导出。",
            category = "media",
            stars = 6700,
            forks = 1400,
            language = "Java",
            avatarUrl = "https://github.com/AntennaPod.png",
            htmlUrl = "https://github.com/AntennaPod/AntennaPod",
            latestVersion = "v3.6.1",
            hasApk = true,
            updatedAt = "2026-12-10T18:00:00Z",
            risingScore = 76.5
        ),
        AppSummary(
            owner = "InfinityLoop1308",
            name = "PipePipe",
            fullName = "InfinityLoop1308/PipePipe",
            displayName = "PipePipe",
            description = "支持 YouTube、Bilibili 与 NicoNico 的开源无广告播放客户端。",
            category = "media",
            stars = 3600,
            forks = 180,
            language = "Java",
            avatarUrl = "https://github.com/InfinityLoop1308.png",
            htmlUrl = "https://github.com/InfinityLoop1308/PipePipe",
            latestVersion = "v3.6.0",
            hasApk = true,
            updatedAt = "2026-12-19T19:00:00Z",
            risingScore = 89.2
        ),
        AppSummary(
            owner = "organicmaps",
            name = "organicmaps",
            fullName = "organicmaps/organicmaps",
            displayName = "Organic Maps",
            description = "基于 OpenStreetMap 的离线地图导航应用，零广告、零追踪。",
            category = "tools",
            stars = 10200,
            forks = 980,
            language = "C++",
            avatarUrl = "https://github.com/organicmaps.png",
            htmlUrl = "https://github.com/organicmaps/organicmaps",
            latestVersion = "2024.12.16",
            hasApk = true,
            updatedAt = "2026-12-16T07:45:00Z",
            risingScore = 81.9
        ),
        AppSummary(
            owner = "NeoApplications",
            name = "Neo-Store",
            fullName = "NeoApplications/Neo-Store",
            displayName = "Neo Store",
            description = "现代化 Material 3 风格的 F-Droid 第三方开源应用客户端。",
            category = "tools",
            stars = 4300,
            forks = 210,
            language = "Kotlin",
            avatarUrl = "https://github.com/NeoApplications.png",
            htmlUrl = "https://github.com/NeoApplications/Neo-Store",
            latestVersion = "1.1.0",
            hasApk = true,
            updatedAt = "2026-12-13T11:30:00Z",
            risingScore = 79.4
        ),
        AppSummary(
            owner = "bitwarden",
            name = "android",
            fullName = "bitwarden/android",
            displayName = "Bitwarden",
            description = "端到端加密的开源密码管理器官方 Android 客户端。",
            category = "privacy",
            stars = 4500,
            forks = 810,
            language = "Kotlin",
            avatarUrl = "https://github.com/bitwarden.png",
            htmlUrl = "https://github.com/bitwarden/android",
            latestVersion = "v2024.12.0",
            hasApk = true,
            updatedAt = "2026-12-18T17:00:00Z",
            risingScore = 78.6
        ),
        AppSummary(
            owner = "Kunzisoft",
            name = "KeePassDX",
            fullName = "Kunzisoft/KeePassDX",
            displayName = "KeePassDX",
            description = "优雅的离线 KeePass 密码库管理器，支持生物识别与自动填充。",
            category = "privacy",
            stars = 4900,
            forks = 390,
            language = "Kotlin",
            avatarUrl = "https://github.com/Kunzisoft.png",
            htmlUrl = "https://github.com/Kunzisoft/KeePassDX",
            latestVersion = "4.1.0",
            hasApk = true,
            updatedAt = "2026-12-11T10:00:00Z",
            risingScore = 77.2
        ),
        AppSummary(
            owner = "beemdevelopment",
            name = "Aegis",
            fullName = "beemdevelopment/Aegis",
            displayName = "Aegis Authenticator",
            description = "安全加密的开源两步验证 (2FA/TOTP) 令牌管理工具。",
            category = "privacy",
            stars = 9700,
            forks = 410,
            language = "Java",
            avatarUrl = "https://github.com/beemdevelopment.png",
            htmlUrl = "https://github.com/beemdevelopment/Aegis",
            latestVersion = "v3.2.0",
            hasApk = true,
            updatedAt = "2026-12-09T09:00:00Z",
            risingScore = 75.8
        ),
        AppSummary(
            owner = "celzero",
            name = "rethink-app",
            fullName = "celzero/rethink-app",
            displayName = "RethinkDNS",
            description = "开源 Android 防火墙、DNS 过滤与隐私监控应用。",
            category = "privacy",
            stars = 3500,
            forks = 250,
            language = "Kotlin",
            avatarUrl = "https://github.com/celzero.png",
            htmlUrl = "https://github.com/celzero/rethink-app",
            latestVersion = "v0.5.5n",
            hasApk = true,
            updatedAt = "2026-12-21T08:00:00Z",
            risingScore = 87.5
        ),
        AppSummary(
            owner = "M66B",
            name = "FairEmail",
            fullName = "M66B/FairEmail",
            displayName = "FairEmail",
            description = "注重隐私、高度可靠的开源电子邮件客户端，支持 PGP 加密。",
            category = "clients",
            stars = 3100,
            forks = 280,
            language = "Java",
            avatarUrl = "https://github.com/M66B.png",
            htmlUrl = "https://github.com/M66B/FairEmail",
            latestVersion = "1.2240",
            hasApk = true,
            updatedAt = "2026-12-24T06:00:00Z",
            risingScore = 79.1
        ),
        AppSummary(
            owner = "element-hq",
            name = "element-x-android",
            fullName = "element-hq/element-x-android",
            displayName = "Element X",
            description = "基于 Matrix 协议与 Rust SDK 的新一代端到端加密聊天客户端。",
            category = "clients",
            stars = 2400,
            forks = 380,
            language = "Kotlin",
            avatarUrl = "https://github.com/element-hq.png",
            htmlUrl = "https://github.com/element-hq/element-x-android",
            latestVersion = "v24.12.0",
            hasApk = true,
            updatedAt = "2026-12-23T14:00:00Z",
            risingScore = 88.9
        ),
        AppSummary(
            owner = "thunderbird",
            name = "thunderbird-android",
            fullName = "thunderbird/thunderbird-android",
            displayName = "Thunderbird (K-9)",
            description = "Mozilla Thunderbird 官方开源 Android 邮件客户端。",
            category = "clients",
            stars = 11200,
            forks = 2400,
            language = "Kotlin",
            avatarUrl = "https://github.com/thunderbird.png",
            htmlUrl = "https://github.com/thunderbird/thunderbird-android",
            latestVersion = "v8.1",
            hasApk = true,
            updatedAt = "2026-12-16T15:30:00Z",
            risingScore = 81.2
        ),
        AppSummary(
            owner = "koreader",
            name = "koreader",
            fullName = "koreader/koreader",
            displayName = "KOReader",
            description = "面向电子书的开源阅读器，对 PDF、EPUB、DjVu 排版优化极佳。",
            category = "reading",
            stars = 18900,
            forks = 1400,
            language = "Lua",
            avatarUrl = "https://github.com/koreader.png",
            htmlUrl = "https://github.com/koreader/koreader",
            latestVersion = "v2024.11",
            hasApk = true,
            updatedAt = "2026-12-08T12:00:00Z",
            risingScore = 76.9
        ),
        AppSummary(
            owner = "LSPosed",
            name = "LSPosed",
            fullName = "LSPosed/LSPosed",
            displayName = "LSPosed Framework",
            description = "现代化的 ART Hook 开发调试框架，兼容 Xposed API。",
            category = "dev",
            stars = 18700,
            forks = 3000,
            language = "Java",
            avatarUrl = "https://github.com/LSPosed.png",
            htmlUrl = "https://github.com/LSPosed/LSPosed",
            latestVersion = "v1.9.2",
            hasApk = true,
            updatedAt = "2026-12-05T08:00:00Z",
            risingScore = 74.5
        )
    )

    fun discoverResponse(): DiscoverResponse {
        val featured = listOf(
            "localsend/localsend",
            "mihonapp/mihon",
            "JunkFood02/Seal",
            "ImranR98/Obtainium",
            "breezy-weather/breezy-weather"
        ).mapNotNull { full -> apps.find { it.fullName == full } }

        val rising = apps
            .sortedByDescending { it.risingScore }
            .take(8)

        return DiscoverResponse(
            featured = featured,
            risingPreview = rising,
            categories = categories,
            updatedAt = Instant.now().toString()
        )
    }

    fun rankingsResponse(
        type: RankingType,
        category: String = "",
        page: Int = 1,
        perPage: Int = 20
    ): RankingsResponse {
        val filtered = if (category.isBlank() || category == "all") {
            apps
        } else {
            apps.filter { it.category.equals(category, ignoreCase = true) }
        }

        val sorted = when (type) {
            RankingType.TOP_STARS -> filtered.sortedByDescending { it.stars }
            RankingType.RISING -> filtered.sortedByDescending { it.risingScore }
            RankingType.RECENT -> filtered.sortedByDescending { it.updatedAt }
        }

        val start = ((page - 1).coerceAtLeast(0)) * perPage
        val slice = if (start < sorted.size) {
            sorted.subList(start, (start + perPage).coerceAtMost(sorted.size))
        } else {
            emptyList()
        }

        val ranked = slice.mapIndexed { index, app ->
            val badge = when (type) {
                RankingType.RISING -> "飙升 ${"%.0f".format(app.risingScore)}"
                RankingType.RECENT -> app.latestVersion
                RankingType.TOP_STARS -> if (app.hasApk == true) "含 APK" else null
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
                rank = start + index + 1,
                badgeText = badge
            )
        }

        return RankingsResponse(
            type = type.apiValue,
            items = ranked,
            page = page,
            hasMore = start + perPage < sorted.size,
            cachedAt = Instant.now().toString(),
            source = "curated_fallback"
        )
    }

    fun searchLocal(query: String): List<AppSummary> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        return apps.filter {
            it.fullName.lowercase().contains(q) ||
                it.displayName.lowercase().contains(q) ||
                it.description.lowercase().contains(q) ||
                it.category.lowercase().contains(q)
        }
    }
}
