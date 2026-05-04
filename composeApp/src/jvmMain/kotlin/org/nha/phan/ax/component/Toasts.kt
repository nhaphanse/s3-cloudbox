package org.nha.phan.ax.component

import org.nha.phan.ax.*

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun ToastHost(
    toasts: List<ToastMessage>,
    onDismiss: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.width(300.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        toasts.takeLast(3).forEach { toast ->
            key(toast.id) {
                Toast(toast, onDismiss = { onDismiss(toast.id) })
            }
        }
    }
}

@Composable
fun Toast(
    toast: ToastMessage,
    onDismiss: () -> Unit
) {
    val backgroundColor = when (toast.type) {
        ToastType.SUCCESS -> Color(0xFFE8F5E9)
        ToastType.ERROR -> Color(0xFFFFEBEE)
        ToastType.INFO -> Color(0xFFE3F2FD)
    }
    val contentColor = when (toast.type) {
        ToastType.SUCCESS -> Color(0xFF2E7D32)
        ToastType.ERROR -> Color(0xFFC62828)
        ToastType.INFO -> Color(0xFF1565C0)
    }

    LaunchedEffect(toast.id) {
        kotlinx.coroutines.delay(3000.milliseconds)
        onDismiss()
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = backgroundColor,
        shape = RoundedCornerShape(8.dp),
        shadowElevation = 4.dp
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = toast.message,
                color = contentColor,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Dismiss",
                tint = contentColor,
                modifier = Modifier.size(18.dp).clickable { onDismiss() }
            )
        }
    }
}
