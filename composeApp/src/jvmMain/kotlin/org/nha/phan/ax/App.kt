package org.nha.phan.ax

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.nha.phan.ax.screen.BrowserScreen
import org.nha.phan.ax.screen.ConfigScreen
import org.nha.phan.ax.component.ToastHost

@Composable
fun App(window: java.awt.Window) {
    var config by remember { mutableStateOf(S3Config()) }
    var isConnected by remember { mutableStateOf(false) }
    var toasts by remember { mutableStateOf(listOf<ToastMessage>()) }

    val showToast = { message: String, type: ToastType ->
        val newToast = ToastMessage(message, type)
        toasts = toasts + newToast
    }

    MaterialTheme(
        colorScheme = lightColorScheme(
            background = Color.White,
            surface = Color.White,
            surfaceVariant = Color.White,
            primary = Color(0xFF5E81F4),
            outline = Color(0xFF5E81F4),
            onBackground = Color.Black,
            onSurface = Color.Black,
            onSurfaceVariant = Color.Black
        ),
        shapes = Shapes(
            small = RoundedCornerShape(4.dp),
            medium = RoundedCornerShape(4.dp),
            large = RoundedCornerShape(4.dp)
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (!isConnected) {
                    ConfigScreen(
                        config = config,
                        onConfigChange = { config = it },
                        onNext = { isConnected = true },
                        showToast = showToast
                    )
                } else {
                    BrowserScreen(
                        config = config,
                        onBack = { isConnected = false },
                        showToast = showToast,
                        window = window
                    )
                }

                ToastHost(
                    toasts = toasts,
                    onDismiss = { id -> toasts = toasts.filter { it.id != id } },
                    modifier = Modifier.align(Alignment.TopEnd).padding(16.dp)
                )
            }
        }
    }
}
