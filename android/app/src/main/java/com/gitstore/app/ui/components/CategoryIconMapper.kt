package com.gitstore.app.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.ui.graphics.vector.ImageVector

fun categoryIconFor(categoryId: String, iconHint: String = ""): ImageVector {
    val key = categoryId.lowercase().ifBlank { iconHint.lowercase() }
    return when {
        key.contains("tool") || key.contains("util") -> Icons.Rounded.Build
        key.contains("media") || key.contains("video") || key.contains("music") || key.contains("audio") -> Icons.Rounded.PlayCircle
        key.contains("read") || key.contains("book") || key.contains("rss") || key.contains("news") -> Icons.Rounded.MenuBook
        key.contains("client") || key.contains("chat") || key.contains("social") || key.contains("mail") -> Icons.Rounded.Chat
        key.contains("privac") || key.contains("secur") || key.contains("auth") || key.contains("pass") -> Icons.Rounded.Security
        key.contains("dev") || key.contains("code") || key.contains("git") -> Icons.Rounded.Code
        key.contains("term") || key.contains("shell") -> Icons.Rounded.Terminal
        key.contains("system") || key.contains("setting") -> Icons.Rounded.Settings
        key.contains("map") || key.contains("nav") || key.contains("explore") -> Icons.Rounded.Explore
        else -> Icons.Rounded.Apps
    }
}
