package com.gitstore.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.gitstore.app.domain.model.ApkCompatibility
import com.gitstore.app.domain.model.AppSummary
import com.gitstore.app.domain.model.RankedAppSummary

@Composable
fun AppSummaryCard(
    app: AppSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeText: String? = null,
) {
    AppSummaryRowCard(
        title = app.displayName.ifBlank { app.name },
        subtitle = app.fullName,
        description = app.description,
        avatarUrl = app.avatarUrl,
        stars = app.stars,
        latestVersion = app.latestVersion,
        hasApk = app.hasApk,
        language = app.language,
        onClick = onClick,
        modifier = modifier,
        badgeText = badgeText,
    )
}

@Composable
fun RankedAppCard(
    app: RankedAppSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AppSummaryRowCard(
        title = app.displayName.ifBlank { app.name },
        subtitle = app.fullName,
        description = app.description,
        avatarUrl = app.avatarUrl,
        stars = app.stars,
        latestVersion = app.latestVersion,
        hasApk = app.hasApk,
        language = app.language,
        onClick = onClick,
        modifier = modifier,
        rank = app.rank.takeIf { it > 0 },
        badgeText = app.badgeText,
    )
}

fun compatibilityLabel(abi: String, compatibility: ApkCompatibility): String {
    val abiText = when (abi.lowercase()) {
        "universal" -> "通用包"
        "unknown" -> "未标注架构"
        else -> abi
    }
    return when (compatibility) {
        ApkCompatibility.EXACT_MATCH -> "$abiText · 完美适配"
        ApkCompatibility.UNIVERSAL -> "$abiText · 全架构通用"
        ApkCompatibility.FALLBACK_COMPATIBLE -> "$abiText · 兼容运行"
        ApkCompatibility.INCOMPATIBLE -> "$abiText · 不兼容当前设备"
    }
}
