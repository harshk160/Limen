package io.github.harshk160.limen.designsystem.theme

import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowInsetsControllerCompat

internal actual val isDesktopTypography: Boolean = false

@Composable
internal actual fun SystemAppearance(isDark: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return
    val backgroundColor = AppTheme.colors.background
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = !isDark
            isAppearanceLightNavigationBars = !isDark
        }
        @Suppress("DEPRECATION")
        window.navigationBarColor = backgroundColor.toArgb()
    }
}
