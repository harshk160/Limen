package io.github.harshk160.limen

import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import io.github.harshk160.limen.root.App
import io.github.harshk160.limen.root.AppInitializer
import javax.imageio.ImageIO

fun main() {
    System.setProperty("java.util.logging.SimpleFormatter.format", $$"%5$s%6$s%n")

    application {
        AppInitializer.initialize {}
        val windowState = rememberWindowState(width = 1200.dp, height = 760.dp)
        val windowIcon =
            remember {
                Thread.currentThread().contextClassLoader
                    ?.getResourceAsStream("limen.png")
                    ?.use { stream -> ImageIO.read(stream)?.toComposeImageBitmap()?.let(::BitmapPainter) }
            }
        Window(
            onCloseRequest = ::exitApplication,
            state = windowState,
            title = "Limen Shop",
            icon = windowIcon,
        ) {
            App()
        }
    }
}
