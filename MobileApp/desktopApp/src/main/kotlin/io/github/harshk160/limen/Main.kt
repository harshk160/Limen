package io.github.harshk160.limen

import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import io.github.harshk160.limen.root.App
import io.github.harshk160.limen.root.AppInitializer

fun main() {
    System.setProperty("java.util.logging.SimpleFormatter.format", $$"%5$s%6$s%n")

    application {
        AppInitializer.initialize {}
        val windowState = rememberWindowState(width = 1200.dp, height = 760.dp)
        Window(
            onCloseRequest = ::exitApplication,
            state = windowState,
            title = "Limen Shop",
        ) {
            App()
        }
    }
}
