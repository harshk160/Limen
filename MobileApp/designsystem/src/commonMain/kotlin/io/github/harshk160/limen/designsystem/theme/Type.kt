package io.github.harshk160.limen.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

internal expect val isDesktopTypography: Boolean

private val displayFontFamily: FontFamily = FontFamily.Default
private val bodyFontFamily: FontFamily = FontFamily.Default

@Immutable
class AppTypography(
    val h1: TextStyle,
    val h2: TextStyle,
    val h3: TextStyle,
    val h4: TextStyle,
    val h5: TextStyle,
    val h6: TextStyle,
    val subheading: TextStyle,
    val bodyExtraLarge: TextStyle,
    val bodyLarge: TextStyle,
    val bodyMedium: TextStyle,
    val bodySmall: TextStyle,
    val bodyExtraSmall: TextStyle,
    val price: TextStyle,
    val button: TextStyle,
    val badge: TextStyle,
)

private fun buildAppTypography(desktop: Boolean): AppTypography {
    val h1Style =
        TextStyle(
            fontFamily = displayFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = if (desktop) 28.sp else 24.sp,
            lineHeight = if (desktop) 36.sp else 32.sp,
            letterSpacing = (-0.5).sp,
        )
    val h2Style =
        TextStyle(
            fontFamily = displayFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = if (desktop) 20.sp else 18.sp,
            lineHeight = if (desktop) 28.sp else 24.sp,
            letterSpacing = (-0.2).sp,
        )
    val h3Style =
        TextStyle(
            fontFamily = displayFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = if (desktop) 17.sp else 16.sp,
            lineHeight = if (desktop) 24.sp else 22.sp,
            letterSpacing = 0.sp,
        )
    val subheadingStyle =
        TextStyle(
            fontFamily = bodyFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = if (desktop) 15.sp else 14.sp,
            lineHeight = if (desktop) 22.sp else 20.sp,
            letterSpacing = 0.1.sp,
        )
    val bodyStyle =
        TextStyle(
            fontFamily = bodyFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 14.sp,
            lineHeight = if (desktop) 22.sp else 20.sp,
            letterSpacing = 0.2.sp,
        )
    val priceStyle =
        TextStyle(
            fontFamily = displayFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = if (desktop) 16.sp else 15.sp,
            lineHeight = if (desktop) 22.sp else 20.sp,
            letterSpacing = 0.sp,
        )
    val buttonStyle =
        TextStyle(
            fontFamily = bodyFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            letterSpacing = 0.3.sp,
        )
    val badgeStyle =
        TextStyle(
            fontFamily = bodyFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = if (desktop) 12.sp else 11.sp,
            lineHeight = if (desktop) 16.sp else 14.sp,
            letterSpacing = 0.4.sp,
        )

    return AppTypography(
        h1 = h1Style,
        h2 = h2Style,
        h3 = h3Style,
        h4 = h2Style,
        h5 = h3Style,
        h6 = subheadingStyle,
        subheading = subheadingStyle,
        bodyExtraLarge =
        TextStyle(
            fontFamily = bodyFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 16.sp,
            lineHeight = 24.sp,
            letterSpacing = 0.2.sp,
        ),
        bodyLarge =
        TextStyle(
            fontFamily = bodyFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 15.sp,
            lineHeight = 22.sp,
            letterSpacing = 0.2.sp,
        ),
        bodyMedium = bodyStyle,
        bodySmall =
        TextStyle(
            fontFamily = bodyFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            letterSpacing = 0.2.sp,
        ),
        bodyExtraSmall =
        TextStyle(
            fontFamily = bodyFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            letterSpacing = 0.2.sp,
        ),
        price = priceStyle,
        button = buttonStyle,
        badge = badgeStyle,
    )
}

private val resolvedAppTypography: AppTypography = buildAppTypography(desktop = isDesktopTypography)

private val resolvedMaterialTypography: Typography =
    Typography(
        displayLarge = resolvedAppTypography.h1,
        displayMedium = resolvedAppTypography.h1,
        displaySmall = resolvedAppTypography.h2,
        headlineLarge = resolvedAppTypography.h1,
        headlineMedium = resolvedAppTypography.h2,
        headlineSmall = resolvedAppTypography.h3,
        titleLarge = resolvedAppTypography.h2,
        titleMedium = resolvedAppTypography.h3,
        titleSmall = resolvedAppTypography.subheading,
        bodyLarge = resolvedAppTypography.bodyLarge,
        bodyMedium = resolvedAppTypography.bodyMedium,
        bodySmall = resolvedAppTypography.bodySmall,
        labelLarge = resolvedAppTypography.button,
        labelMedium = resolvedAppTypography.badge,
        labelSmall = resolvedAppTypography.badge,
    )

val MaterialThemAppTypography: Typography
    @Composable get() = resolvedMaterialTypography

val appTypography: AppTypography
    @Composable get() = resolvedAppTypography
