package com.gitstore.app

import com.gitstore.app.domain.matcher.ApkCompatibilityMatcher
import com.gitstore.app.domain.matcher.RawRelease
import com.gitstore.app.domain.matcher.RawReleaseAsset
import com.gitstore.app.domain.model.ApkCompatibility
import com.gitstore.app.domain.model.ApkStatus
import com.gitstore.app.domain.model.RepoDetail
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ApkCompatibilityMatcherTest {

    private val sampleRepo = RepoDetail(
        owner = "example",
        name = "demo-app",
        fullName = "example/demo-app",
        description = "Demo app",
        stars = 1234,
        forks = 56,
        htmlUrl = "https://github.com/example/demo-app"
    )

    @Test
    fun detectAbiHandlesCommonPatternsAndAvoidsFalsePositives() {
        assertEquals("arm64-v8a", ApkCompatibilityMatcher.detectAbi("app-arm64-v8a-release.apk"))
        assertEquals("arm64-v8a", ApkCompatibilityMatcher.detectAbi("demo_aarch64_v1.2.apk"))
        assertEquals("armeabi-v7a", ApkCompatibilityMatcher.detectAbi("demo-armeabi-v7a.apk"))
        assertEquals("armeabi-v7a", ApkCompatibilityMatcher.detectAbi("demo-armv7a-release.apk"))
        assertEquals("armeabi-v7a", ApkCompatibilityMatcher.detectAbi("demo-v7a.apk"))
        assertEquals("x86_64", ApkCompatibilityMatcher.detectAbi("demo-x86_64-release.apk"))
        assertEquals("x86_64", ApkCompatibilityMatcher.detectAbi("demo-amd64.apk"))
        assertEquals("x86", ApkCompatibilityMatcher.detectAbi("demo-x86-release.apk"))
        assertEquals("universal", ApkCompatibilityMatcher.detectAbi("demo-universal-release.apk"))
        assertEquals("universal", ApkCompatibilityMatcher.detectAbi("demo-fat.apk"))
        assertEquals("unknown", ApkCompatibilityMatcher.detectAbi("install-wall-v2.0.apk"))
        assertEquals("unknown", ApkCompatibilityMatcher.detectAbi("NewPipe_v0.27.5.apk"))
    }

    @Test
    fun isApkFileNameFiltersNonApkArtifacts() {
        assertTrue(ApkCompatibilityMatcher.isApkFileName("app-release.apk"))
        assertTrue(ApkCompatibilityMatcher.isApkFileName("APP.APK"))
        assertFalse(ApkCompatibilityMatcher.isApkFileName("app-release.apk.sha256"))
        assertFalse(ApkCompatibilityMatcher.isApkFileName("app-release.apk.idsig"))
        assertFalse(ApkCompatibilityMatcher.isApkFileName("app-release.aab"))
        assertFalse(ApkCompatibilityMatcher.isApkFileName("source.zip"))
    }

    @Test
    fun evaluateReturnsNoReleasesWhenListEmpty() {
        val result = ApkCompatibilityMatcher.evaluateReleases(
            repo = sampleRepo,
            rawReleases = emptyList(),
            deviceAbis = listOf("arm64-v8a", "armeabi-v7a")
        )
        assertEquals(ApkStatus.NO_RELEASES, result.apkStatus)
        assertNull(result.recommendedApk)
        assertNull(result.latestRelease)
        assertTrue(result.statusMessage.isNotBlank())
    }

    @Test
    fun evaluateRespectsIncludePrereleaseFlag() {
        val prereleaseOnly = listOf(
            RawRelease(
                id = 1L,
                tagName = "v2.0.0-beta.1",
                prerelease = true,
                assets = listOf(
                    RawReleaseAsset(10L, "app-arm64-v8a-release.apk", 10_000_000L, "https://example.com/a.apk")
                )
            )
        )
        val excluded = ApkCompatibilityMatcher.evaluateReleases(
            repo = sampleRepo,
            rawReleases = prereleaseOnly,
            includePrerelease = false
        )
        assertEquals(ApkStatus.NO_RELEASES, excluded.apkStatus)

        val included = ApkCompatibilityMatcher.evaluateReleases(
            repo = sampleRepo,
            rawReleases = prereleaseOnly,
            includePrerelease = true
        )
        assertEquals(ApkStatus.COMPATIBLE_FOUND, included.apkStatus)
        assertEquals("v2.0.0-beta.1", included.recommendedApk?.releaseTag)
    }

    @Test
    fun evaluateReturnsNoApkAssetsWhenOnlyZipOrAabPresent() {
        val releases = listOf(
            RawRelease(
                id = 1L,
                tagName = "v1.0.0",
                assets = listOf(
                    RawReleaseAsset(1L, "demo-linux-x86_64.tar.gz", 5_000_000L, "https://example.com/1"),
                    RawReleaseAsset(2L, "demo-app.aab", 4_000_000L, "https://example.com/2")
                )
            )
        )
        val result = ApkCompatibilityMatcher.evaluateReleases(
            repo = sampleRepo,
            rawReleases = releases,
            deviceAbis = listOf("arm64-v8a")
        )
        assertEquals(ApkStatus.NO_APK_ASSETS, result.apkStatus)
        assertNull(result.recommendedApk)
        assertNotNull(result.latestRelease)
        assertEquals(2, result.latestRelease?.totalAssetCount)
    }

    @Test
    fun evaluateReturnsNoCompatibleAbiWhenOnlyX86_64OnArmDevice() {
        val releases = listOf(
            RawRelease(
                id = 1L,
                tagName = "v1.0.0",
                assets = listOf(
                    RawReleaseAsset(1L, "demo-x86_64-release.apk", 10_000_000L, "https://example.com/x64.apk")
                )
            )
        )
        val result = ApkCompatibilityMatcher.evaluateReleases(
            repo = sampleRepo,
            rawReleases = releases,
            deviceAbis = listOf("arm64-v8a", "armeabi-v7a")
        )
        assertEquals(ApkStatus.NO_COMPATIBLE_ABI, result.apkStatus)
        assertNull(result.recommendedApk)
        assertTrue(result.statusMessage.contains("x86_64"))
    }

    @Test
    fun evaluatePrefersExactMatchReleaseOverDebugAndUniversal() {
        val releases = listOf(
            RawRelease(
                id = 1L,
                tagName = "v1.5.0",
                assets = listOf(
                    RawReleaseAsset(1L, "demo-universal-release.apk", 20_000_000L, "https://example.com/u.apk"),
                    RawReleaseAsset(2L, "demo-arm64-v8a-debug.apk", 18_000_000L, "https://example.com/d.apk"),
                    RawReleaseAsset(3L, "demo-arm64-v8a-release.apk", 12_000_000L, "https://example.com/r.apk"),
                    RawReleaseAsset(4L, "demo-armeabi-v7a-release.apk", 11_000_000L, "https://example.com/v7.apk"),
                    RawReleaseAsset(5L, "demo-arm64-v8a-release.apk.sha256", 64L, "https://example.com/sha")
                )
            )
        )
        val result = ApkCompatibilityMatcher.evaluateReleases(
            repo = sampleRepo,
            rawReleases = releases,
            deviceAbis = listOf("arm64-v8a", "armeabi-v7a")
        )
        assertEquals(ApkStatus.COMPATIBLE_FOUND, result.apkStatus)
        assertEquals("demo-arm64-v8a-release.apk", result.recommendedApk?.name)
        assertEquals(ApkCompatibility.EXACT_MATCH, result.recommendedApk?.compatibility)
        assertEquals(4, result.latestRelease?.apkAssets?.size)
    }

    @Test
    fun evaluateTreatsUnlabeledSingleApkAsUniversal() {
        val releases = listOf(
            RawRelease(
                id = 1L,
                tagName = "v0.27.5",
                assets = listOf(
                    RawReleaseAsset(
                        id = 100L,
                        name = "NewPipe_v0.27.5.apk",
                        sizeBytes = 15_000_000L,
                        downloadUrl = "https://example.com/newpipe.apk",
                        digest = "sha256:abcdef123456"
                    )
                )
            )
        )
        val result = ApkCompatibilityMatcher.evaluateReleases(
            repo = sampleRepo,
            rawReleases = releases,
            deviceAbis = listOf("arm64-v8a")
        )
        assertEquals(ApkStatus.COMPATIBLE_FOUND, result.apkStatus)
        assertEquals(ApkCompatibility.UNIVERSAL, result.recommendedApk?.compatibility)
        assertEquals("abcdef123456", result.recommendedApk?.sha256)
    }

    @Test
    fun evaluateAllowsArm32FallbackOnArm64OnlyDevice() {
        val releases = listOf(
            RawRelease(
                id = 1L,
                tagName = "v1.0.0",
                assets = listOf(
                    RawReleaseAsset(1L, "legacy-armeabi-v7a.apk", 9_000_000L, "https://example.com/v7.apk")
                )
            )
        )
        val result = ApkCompatibilityMatcher.evaluateReleases(
            repo = sampleRepo,
            rawReleases = releases,
            deviceAbis = listOf("arm64-v8a")
        )
        assertEquals(ApkStatus.COMPATIBLE_FOUND, result.apkStatus)
        assertEquals(ApkCompatibility.FALLBACK_COMPATIBLE, result.recommendedApk?.compatibility)
    }
}
