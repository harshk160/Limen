package io.github.harshk160.limen.designsystem.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf

val LocalThemeIsDark = compositionLocalOf { false }
val LocalAppColors = staticCompositionLocalOf { lightModeAppColors }
val LocalStatusColors = staticCompositionLocalOf { limenStatusColors }
val LocalAppShapes = staticCompositionLocalOf { appShapes }
val LocalAppTypography =
    staticCompositionLocalOf<AppTypography> { error("Typography not provided") }
val LocalAppSpacing = staticCompositionLocalOf { AppSpacing() }

@Composable
fun AppTheme(
    @Suppress("UNUSED_PARAMETER") isDarkMode: Boolean = false,
    content: @Composable () -> Unit,
) {
    // Limen enforces the light "Parchment, Linen & Deep Burgundy" palette for the contest,
    // ignoring system dark mode. Dark theme support is planned for capstone T14.9.
    val effectiveIsDark = false
    CompositionLocalProvider(
        LocalThemeIsDark provides effectiveIsDark,
        LocalAppColors provides lightModeAppColors,
        LocalStatusColors provides limenStatusColors,
        LocalAppShapes provides appShapes,
        LocalAppTypography provides appTypography,
        LocalAppSpacing provides appSpacing,
    ) {
        SystemAppearance(isDark = effectiveIsDark)
        MaterialTheme(
            colorScheme = lightModeAppColors.asMaterialColorScheme(isDark = effectiveIsDark),
            shapes = appShapes.asMaterialShapes(),
            typography = MaterialThemAppTypography,
            content = {
                Surface(
                    content = content,
                    color = AppTheme.colors.background,
                    contentColor = AppTheme.colors.text.primary,
                )
            },
        )
    }
}

object AppTheme {
    val colors: AppColors
        @Composable @ReadOnlyComposable
        get() = LocalAppColors.current

    val statusColors: StatusColors
        @Composable @ReadOnlyComposable
        get() = LocalStatusColors.current

    val shapes: AppShapes
        @Composable @ReadOnlyComposable
        get() = LocalAppShapes.current

    val typography: AppTypography
        @Composable @ReadOnlyComposable
        get() = LocalAppTypography.current

    val spacing: AppSpacing
        @Composable @ReadOnlyComposable
        get() = LocalAppSpacing.current
}

@Composable
internal expect fun SystemAppearance(isDark: Boolean)
