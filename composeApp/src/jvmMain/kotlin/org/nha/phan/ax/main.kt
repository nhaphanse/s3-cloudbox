package org.nha.phan.ax

import androidx.compose.ui.res.painterResource
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application

fun main() = application {
    Window(
        onCloseRequest = ::exitApplication,
        title = "S3 BlueBox",
        icon = painterResource("drawable/app_icon.png"),
    ) {
        App(window)
    }
}