package io.github.harshk160.limen.designsystem

import androidx.compose.ui.graphics.Color
import io.github.harshk160.limen.designsystem.theme.LimenPalette
import io.github.harshk160.limen.designsystem.theme.contrastRatio
import io.github.harshk160.limen.designsystem.theme.lightModeAppColors
import io.github.harshk160.limen.designsystem.theme.limenStatusColors
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LimenThemeContrastTest {
    private fun assertContrastAtLeast(
        label: String,
        foreground: Color,
        background: Color,
        minimum: Double,
    ) {
        val ratio = contrastRatio(foreground, background)
        assertTrue(
            ratio >= minimum,
            "Expected $label contrast >= $minimum, but was $ratio",
        )
    }

    @Test
    fun contrastRatioHelperMatchesWcagBenchmarks() {
        val blackOnWhite = contrastRatio(0xFF000000L, 0xFFFFFFFFL)
        assertTrue(abs(blackOnWhite - 21.0) < 0.01, "Expected 21:1, got $blackOnWhite")

        val sameColor = contrastRatio(LimenPalette.PRIMARY_HEX, LimenPalette.PRIMARY_HEX)
        assertTrue(abs(sameColor - 1.0) < 0.001, "Expected 1:1, got $sameColor")

        val outlineOnElevated =
            contrastRatio(LimenPalette.OUTLINE_STRONG_HEX, LimenPalette.SURFACE_ELEVATED_HEX)
        assertTrue(abs(outlineOnElevated - 3.96) < 0.05, "Expected ~3.96:1, got $outlineOnElevated")
    }

    @Test
    fun allEssentialTextPairsMeetWcagAa() {
        val colors = lightModeAppColors
        val status = limenStatusColors
        val textPairs =
            listOf(
                Triple("OnBackground on Background", colors.text.primary, colors.background),
                Triple("OnBackground on Surface", colors.text.primary, colors.surface),
                Triple("OnSurfaceMuted on Background", colors.text.secondary, colors.background),
                Triple("OnSurfaceMuted on Surface", colors.text.secondary, colors.surface),
                Triple("OnSurfaceMuted on SurfaceVariant", colors.text.secondary, colors.surfaceVariant),
                Triple("OnSurfaceMuted on SurfaceElevated", colors.text.secondary, colors.surfaceElevated),
                Triple("OnPrimary on Primary", colors.onPrimary, colors.primary),
                Triple("OnPrimary on PrimaryDark", colors.onPrimary, colors.primaryDark),
                Triple("Primary on PrimaryContainer", colors.primary, colors.primaryContainer),
                Triple("Primary on Background", colors.primary, colors.background),
                Triple("Primary on Surface", colors.primary, colors.surface),
                Triple("Primary on SurfaceElevated", colors.primary, colors.surfaceElevated),
                Triple("Warning text on Warning container", status.warning.content, status.warning.container),
                Triple("Info text on Info container", status.info.content, status.info.container),
                Triple("Success text on Success container", status.success.content, status.success.container),
                Triple("Error text on Error container", status.error.content, status.error.container),
                Triple("OnPrimary on Error fill", colors.onPrimary, status.error.content),
                Triple("Brand tag text on container", status.brandTag.content, status.brandTag.container),
                Triple("Snackbar text on snackbar container", colors.snackbarText, colors.snackbarContainer),
                Triple("Snackbar action on snackbar container", colors.snackbarAction, colors.snackbarContainer),
            )

        textPairs.forEach { (label, fg, bg) ->
            assertContrastAtLeast(label = label, foreground = fg, background = bg, minimum = 4.5)
        }
    }

    @Test
    fun interactiveInputBorderMeetsNonTextMinimumContrast() {
        assertContrastAtLeast(
            label = "OutlineStrong on SurfaceElevated",
            foreground = lightModeAppColors.outlineStrong,
            background = lightModeAppColors.surfaceElevated,
            minimum = 3.0,
        )
    }

    @Test
    fun materialColorSchemeAlwaysUsesLightPalette() {
        val schemes =
            listOf(
                lightModeAppColors.asMaterialColorScheme(isDark = false),
                lightModeAppColors.asMaterialColorScheme(isDark = true),
            )

        schemes.forEach { scheme ->
            assertEquals(LimenPalette.Primary, scheme.primary)
            assertEquals(LimenPalette.OnPrimary, scheme.onPrimary)
            assertEquals(LimenPalette.PrimaryContainer, scheme.primaryContainer)
            assertEquals(LimenPalette.Primary, scheme.onPrimaryContainer)
            assertEquals(LimenPalette.Background, scheme.background)
            assertEquals(LimenPalette.Background, scheme.surface)
            assertEquals(LimenPalette.SurfaceElevated, scheme.surfaceContainerLowest)
            assertEquals(LimenPalette.Surface, scheme.surfaceContainer)
            assertEquals(LimenPalette.SurfaceVariant, scheme.surfaceContainerHighest)
            assertEquals(LimenPalette.OutlineStrong, scheme.outline)
            assertEquals(LimenPalette.Outline, scheme.outlineVariant)
            assertEquals(LimenPalette.ErrorText, scheme.error)
            assertEquals(LimenPalette.ErrorContainer, scheme.errorContainer)
            assertEquals(LimenPalette.SnackbarContainer, scheme.inverseSurface)
            assertEquals(LimenPalette.SnackbarText, scheme.inverseOnSurface)
            assertEquals(LimenPalette.SnackbarAction, scheme.inversePrimary)
            assertEquals(LimenPalette.Scrim, scheme.scrim)
        }
    }
}
