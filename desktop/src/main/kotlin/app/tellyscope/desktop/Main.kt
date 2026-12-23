// SPDX-License-Identifier: GPL-3.0-only
package app.tellyscope.desktop

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import app.tellyscope.adb.Connector
import org.jetbrains.skia.Image
import java.io.File

const val APP_VERSION = "0.18.0"

val dataDir = File(System.getProperty("user.home"), ".tellyscope")

/** A phone's shape, and the one the game controller turns it to. */
private val PORTRAIT = DpSize(430.dp, 880.dp)
private val SIDEWAYS = DpSize(940.dp, 520.dp)

fun main() {
    Connector.init(File(dataDir, "adbkey.pem"))
    val icon = BitmapPainter(Image.makeFromEncoded(Model::class.java.getResourceAsStream("/icon.png")!!.readBytes()).toComposeImageBitmap())
    application {
        val window = rememberWindowState(size = PORTRAIT)
        Window(onCloseRequest = ::exitApplication, title = "Tellyscope", icon = icon, state = window) {
            val scope = rememberCoroutineScope()
            val model = remember { Model(scope) }
            LaunchedEffect(model.controllerOpen) { window.size = if (model.controllerOpen) SIDEWAYS else PORTRAIT }
            TellyscopeTheme { App(model) }
        }
    }
}
