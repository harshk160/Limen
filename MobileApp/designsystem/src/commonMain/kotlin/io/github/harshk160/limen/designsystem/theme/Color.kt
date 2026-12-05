package io.github.harshk160.limen.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Authoritative "Parchment, Linen & Deep Burgundy" light palette hex values.
 * Shared directly by [AppColors], [StatusColors], Material 3 [ColorScheme], and WCAG contrast tests.
 */
object LimenPalette {
    const val BACKGROUND_HEX: Long = 0xFFF8F5F0L
    const val SURFACE_HEX: Long = 0xFFEBE5DCL
    const val SURFACE_ELEVATED_HEX: Long = 0xFFFDFBF7L
    const val SURFACE_VARIANT_HEX: Long = 0xFFDFD7CCL

    const val PRIMARY_HEX: Long = 0xFF7A1C32L
    const val PRIMARY_DARK_HEX: Long = 0xFF5E1425L
    const val PRIMARY_CONTAINER_HEX: Long = 0xFFF3E2E6L
    const val ON_PRIMARY_HEX: Long = 0xFFFFFDF9L

    const val ON_BACKGROUND_HEX: Long = 0xFF1C1718L
    const val ON_SURFACE_MUTED_HEX: Long = 0xFF5E5658L
    const val ON_SURFACE_DISABLED_HEX: Long = 0xFF9E9597L

    const val OUTLINE_HEX: Long = 0xFFDDD5CAL
    const val OUTLINE_STRONG_HEX: Long = 0xFF857B7DL
    const val DISABLED_SURFACE_HEX: Long = 0xFFE2DBD1L

    const val WARNING_CONTAINER_HEX: Long = 0xFFF7EBD2L
    const val WARNING_TEXT_HEX: Long = 0xFF8C5808L

    const val INFO_CONTAINER_HEX: Long = 0xFFE1E8F0L
    const val INFO_TEXT_HEX: Long = 0xFF2B4C7EL

    const val SUCCESS_CONTAINER_HEX: Long = 0xFFE0ECE4L
    const val SUCCESS_TEXT_HEX: Long = 0xFF255E3BL

    const val ERROR_CONTAINER_HEX: Long = 0xFFFADBD8L
    const val ERROR_TEXT_HEX: Long = 0xFFA91D22L

    const val SNACKBAR_CONTAINER_HEX: Long = 0xFF1C1718L
    const val SNACKBAR_TEXT_HEX: Long = 0xFFF8F5F0L
    const val SNACKBAR_ACTION_HEX: Long = 0xFFE89BAEL

    val Background = Color(BACKGROUND_HEX)
    val Surface = Color(SURFACE_HEX)
    val SurfaceElevated = Color(SURFACE_ELEVATED_HEX)
    val SurfaceVariant = Color(SURFACE_VARIANT_HEX)

    val Primary = Color(PRIMARY_HEX)
    val PrimaryDark = Color(PRIMARY_DARK_HEX)
    val PrimaryContainer = Color(PRIMARY_CONTAINER_HEX)
    val OnPrimary = Color(ON_PRIMARY_HEX)

    val OnBackground = Color(ON_BACKGROUND_HEX)
    val OnSurfaceMuted = Color(ON_SURFACE_MUTED_HEX)
    val OnSurfaceDisabled = Color(ON_SURFACE_DISABLED_HEX)

    val Outline = Color(OUTLINE_HEX)
    val OutlineStrong = Color(OUTLINE_STRONG_HEX)
    val DisabledSurface = Color(DISABLED_SURFACE_HEX)

    val WarningContainer = Color(WARNING_CONTAINER_HEX)
    val WarningText = Color(WARNING_TEXT_HEX)

    val InfoContainer = Color(INFO_CONTAINER_HEX)
    val InfoText = Color(INFO_TEXT_HEX)

    val SuccessContainer = Color(SUCCESS_CONTAINER_HEX)
    val SuccessText = Color(SUCCESS_TEXT_HEX)

    val ErrorContainer = Color(ERROR_CONTAINER_HEX)
    val ErrorText = Color(ERROR_TEXT_HEX)

    val BrandTagContainer = PrimaryContainer
    val BrandTagText = Primary

    val SnackbarContainer = Color(SNACKBAR_CONTAINER_HEX)
    val SnackbarText = Color(SNACKBAR_TEXT_HEX)
    val SnackbarAction = Color(SNACKBAR_ACTION_HEX)
    val Scrim = OnBackground.copy(alpha = 0.45f)
}

@Immutable
data class StatusColorPair(
    val container: Color,
    val content: Color,
)

@Immutable
data class StatusColors(
    val warning: StatusColorPair = StatusColorPair(LimenPalette.WarningContainer, LimenPalette.WarningText),
    val info: StatusColorPair = StatusColorPair(LimenPalette.InfoContainer, LimenPalette.InfoText),
    val success: StatusColorPair = StatusColorPair(LimenPalette.SuccessContainer, LimenPalette.SuccessText),
    val error: StatusColorPair = StatusColorPair(LimenPalette.ErrorContainer, LimenPalette.ErrorText),
    val brandTag: StatusColorPair = StatusColorPair(LimenPalette.BrandTagContainer, LimenPalette.BrandTagText),
)

val limenStatusColors = StatusColors()

@Immutable
data class AppColors(
    val primary: Color = LimenPalette.Primary,
    val primaryDark: Color = LimenPalette.PrimaryDark,
    val primaryContainer: Color = LimenPalette.PrimaryContainer,
    val onPrimary: Color = LimenPalette.OnPrimary,
    val alternative: Color = LimenPalette.PrimaryContainer,
    val onAlternative: Color = LimenPalette.Primary,
    val background: Color = LimenPalette.Background,
    val surface: Color = LimenPalette.Surface,
    val surfaceContainer: Color = LimenPalette.Surface,
    val surfaceElevated: Color = LimenPalette.SurfaceElevated,
    val surfaceVariant: Color = LimenPalette.SurfaceVariant,
    val disabledSurface: Color = LimenPalette.DisabledSurface,
    val text: Text = Text.DefaultLight,
    val status: Status = Status(),
    val textInput: TextInput = TextInput.DefaultLight,
    val bottomNav: BottomNav = BottomNav.DefaultLight,
    val outline: Color = LimenPalette.Outline,
    val outlineStrong: Color = LimenPalette.OutlineStrong,
    val snackbarContainer: Color = LimenPalette.SnackbarContainer,
    val snackbarText: Color = LimenPalette.SnackbarText,
    val snackbarAction: Color = LimenPalette.SnackbarAction,
    val scrim: Color = LimenPalette.Scrim,
) {
    /**
     * Always returns the Limen light Material 3 [ColorScheme].
     * Dark mode is deferred to capstone T14.9.
     */
    @Suppress("UNUSED_PARAMETER")
    fun asMaterialColorScheme(isDark: Boolean = false): ColorScheme = lightColorScheme(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = primary,
        secondary = primaryDark,
        onSecondary = onPrimary,
        secondaryContainer = primaryContainer,
        onSecondaryContainer = primary,
        tertiary = status.success,
        onTertiary = onPrimary,
        tertiaryContainer = status.successContainer,
        onTertiaryContainer = status.success,
        background = background,
        onBackground = text.primary,
        surface = background,
        onSurface = text.primary,
        surfaceVariant = surfaceVariant,
        onSurfaceVariant = text.secondary,
        surfaceContainerLowest = surfaceElevated,
        surfaceContainerLow = surface,
        surfaceContainer = surface,
        surfaceContainerHigh = surface,
        surfaceContainerHighest = surfaceVariant,
        outline = outlineStrong,
        outlineVariant = outline,
        error = status.error,
        onError = onPrimary,
        errorContainer = status.errorContainer,
        onErrorContainer = status.error,
        inverseSurface = snackbarContainer,
        inverseOnSurface = snackbarText,
        inversePrimary = snackbarAction,
        scrim = scrim,
    )

    @Immutable
    data class Status(
        val error: Color = LimenPalette.ErrorText,
        val errorContainer: Color = LimenPalette.ErrorContainer,
        val warning: Color = LimenPalette.WarningText,
        val warningContainer: Color = LimenPalette.WarningContainer,
        val info: Color = LimenPalette.InfoText,
        val infoContainer: Color = LimenPalette.InfoContainer,
        val success: Color = LimenPalette.SuccessText,
        val successContainer: Color = LimenPalette.SuccessContainer,
    )

    @Immutable
    data class TextInput(
        val textIcon: Color = Color.Unspecified,
        val background: Color = Color.Unspecified,
        val placeholder: Color = Color.Unspecified,
        val readOnlyBackground: Color = Color.Unspecified,
        val disabledTextIcon: Color = Color.Unspecified,
        val disabledBackground: Color = Color.Unspecified,
    ) {
        companion object {
            val DefaultLight =
                TextInput(
                    textIcon = LimenPalette.OnBackground,
                    background = LimenPalette.SurfaceElevated,
                    placeholder = LimenPalette.OnSurfaceMuted,
                    readOnlyBackground = LimenPalette.Surface,
                    disabledTextIcon = LimenPalette.OnSurfaceDisabled,
                    disabledBackground = LimenPalette.DisabledSurface,
                )
            val DefaultDark = DefaultLight
        }
    }

    @Immutable
    data class Text(
        val primary: Color = Color.Unspecified,
        val secondary: Color = Color.Unspecified,
        val disabled: Color = Color.Unspecified,
    ) {
        companion object {
            val DefaultLight =
                Text(
                    primary = LimenPalette.OnBackground,
                    secondary = LimenPalette.OnSurfaceMuted,
                    disabled = LimenPalette.OnSurfaceDisabled,
                )
            val DefaultDark = DefaultLight
        }
    }

    @Immutable
    data class BottomNav(
        val background: Color = Color.Unspecified,
        val selectedTextIcon: Color = Color.Unspecified,
        val unselectedTextIcon: Color = Color.Unspecified,
    ) {
        companion object {
            val DefaultLight =
                BottomNav(
                    background = LimenPalette.Background,
                    selectedTextIcon = LimenPalette.Primary,
                    unselectedTextIcon = LimenPalette.OnSurfaceMuted,
                )
            val DefaultDark = DefaultLight
        }
    }
}

val PrimaryColor = LimenPalette.Primary
val PrimaryAlpha8Color = LimenPalette.PrimaryContainer

val lightModeAppColors = AppColors()

// Light theme only for the contest (dark mode deferred to capstone T14.9).
val darkModeAppColors = lightModeAppColors
