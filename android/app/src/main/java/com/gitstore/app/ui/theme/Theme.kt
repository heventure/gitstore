package com.gitstore.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = BrandEmeraldLight,
    onPrimary = BrandEmeraldOnLight,
    primaryContainer = BrandEmeraldContainerLight,
    onPrimaryContainer = BrandEmeraldOnContainerLight,
    secondary = BrandSlateLight,
    onSecondary = BrandSlateOnLight,
    secondaryContainer = BrandSlateContainerLight,
    onSecondaryContainer = BrandSlateOnContainerLight,
    tertiary = BrandIndigoLight,
    onTertiary = BrandIndigoOnLight,
    tertiaryContainer = BrandIndigoContainerLight,
    onTertiaryContainer = BrandIndigoOnContainerLight,
    error = ErrorLight,
    onError = OnErrorLight,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight,
    background = BackgroundLight,
    onBackground = OnBackgroundLight,
    surface = SurfaceLight,
    onSurface = OnSurfaceLight,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = OnSurfaceVariantLight,
    outline = OutlineLight,
    outlineVariant = OutlineVariantLight,
    surfaceContainerLowest = SurfaceContainerLowestLight,
    surfaceContainerLow = SurfaceContainerLowLight,
    surfaceContainer = SurfaceContainerLight,
    surfaceContainerHigh = SurfaceContainerHighLight,
    surfaceContainerHighest = SurfaceContainerHighestLight,
)

private val DarkColorScheme = darkColorScheme(
    primary = BrandEmeraldDark,
    onPrimary = BrandEmeraldOnDark,
    primaryContainer = BrandEmeraldContainerDark,
    onPrimaryContainer = BrandEmeraldOnContainerDark,
    secondary = BrandSlateDark,
    onSecondary = BrandSlateOnDark,
    secondaryContainer = BrandSlateContainerDark,
    onSecondaryContainer = BrandSlateOnContainerDark,
    tertiary = BrandIndigoDark,
    onTertiary = BrandIndigoOnDark,
    tertiaryContainer = BrandIndigoContainerDark,
    onTertiaryContainer = BrandIndigoOnContainerDark,
    error = ErrorDark,
    onError = OnErrorDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark,
    background = BackgroundDark,
    onBackground = OnBackgroundDark,
    surface = SurfaceDark,
    onSurface = OnSurfaceDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = OnSurfaceVariantDark,
    outline = OutlineDark,
    outlineVariant = OutlineVariantDark,
    surfaceContainerLowest = SurfaceContainerLowestDark,
    surfaceContainerLow = SurfaceContainerLowDark,
    surfaceContainer = SurfaceContainerDark,
    surfaceContainerHigh = SurfaceContainerHighDark,
    surfaceContainerHighest = SurfaceContainerHighestDark,
)

@Immutable
data class SemanticColors(
    val success: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val info: Color,
    val infoContainer: Color,
    val danger: Color,
    val dangerContainer: Color,
    val star: Color,
    val heroStart: Color,
    val heroEnd: Color,
    val isDark: Boolean,
)

private val LightSemanticColors = SemanticColors(
    success = StatusSuccessLight,
    successContainer = StatusSuccessContainerLight,
    warning = StatusWarningLight,
    warningContainer = StatusWarningContainerLight,
    info = StatusInfoLight,
    infoContainer = StatusInfoContainerLight,
    danger = StatusDangerLight,
    dangerContainer = StatusDangerContainerLight,
    star = StarGold,
    heroStart = HeroGradientStartLight,
    heroEnd = HeroGradientEndLight,
    isDark = false,
)

private val DarkSemanticColors = SemanticColors(
    success = StatusSuccessDark,
    successContainer = StatusSuccessContainerDark,
    warning = StatusWarningDark,
    warningContainer = StatusWarningContainerDark,
    info = StatusInfoDark,
    infoContainer = StatusInfoContainerDark,
    danger = StatusDangerDark,
    dangerContainer = StatusDangerContainerDark,
    star = StarGold,
    heroStart = HeroGradientStartDark,
    heroEnd = HeroGradientEndDark,
    isDark = true,
)

val LocalSemanticColors = staticCompositionLocalOf { LightSemanticColors }

val GitStoreShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

object GitStoreTheme {
    val semantic: SemanticColors
        @Composable get() = LocalSemanticColors.current
}

@Composable
fun GitStoreTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }
    val semanticColors = if (darkTheme) DarkSemanticColors else LightSemanticColors

    CompositionLocalProvider(LocalSemanticColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = GitStoreTypography,
            shapes = GitStoreShapes,
            content = content,
        )
    }
}
