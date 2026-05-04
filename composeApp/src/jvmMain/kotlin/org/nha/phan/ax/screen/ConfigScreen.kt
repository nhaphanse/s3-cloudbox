package org.nha.phan.ax.screen

import org.nha.phan.ax.*

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
fun ConfigScreen(
    config: S3Config,
    onConfigChange: (S3Config) -> Unit,
    onNext: () -> Unit,
    showToast: (String, ToastType) -> Unit
) {
    var bucketInput by remember { mutableStateOf(config.buckets.joinToString(",")) }
    var testResult by remember { mutableStateOf<Result<Unit>?>(null) }
    var isTesting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val s3Service = remember { S3Service() }

    val primaryColor = MaterialTheme.colorScheme.primary
    val textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface)
    val labelColor = Color(0xFF8181A5)
    val borderColor = Color(0xFFECECF2)

    Column(
        modifier = Modifier.fillMaxSize().padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("Storage Connection Setups", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(50.dp))

        @Composable
        fun BottomBorderTextField(
            value: String,
            onValueChange: (String) -> Unit,
            label: String,
            singleLine: Boolean = true
        ) {
            var isFocused by remember { mutableStateOf(false) }
            val lineColor = if (isFocused) primaryColor else borderColor

            Box(
                modifier = Modifier
                    .fillMaxWidth(0.8f)
                    .drawBehind {
                        val strokeWidth = 1.5.dp.toPx()
                        drawLine(
                            color = lineColor,
                            start = androidx.compose.ui.geometry.Offset(0f, size.height),
                            end = androidx.compose.ui.geometry.Offset(size.width, size.height),
                            strokeWidth = strokeWidth
                        )
                    }
                    .padding(vertical = 12.dp)
            ) {
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = singleLine,
                    textStyle = textStyle,
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { isFocused = it.isFocused },
                    decorationBox = { innerTextField ->
                        Box(modifier = Modifier.fillMaxWidth()) {
                            if (value.isEmpty()) {
                                Text(label, color = labelColor, style = textStyle)
                            }
                            innerTextField()
                        }
                    }
                )
            }
        }

        BottomBorderTextField(
            value = config.endpoint,
            onValueChange = {
                onConfigChange(config.copy(endpoint = it))
                testResult = null
            },
            label = "Type endpoint..."
        )

        Spacer(Modifier.height(10.dp))

        BottomBorderTextField(
            value = config.region,
            onValueChange = {
                onConfigChange(config.copy(region = it))
                testResult = null
            },
            label = "Type region..."
        )
        Spacer(Modifier.height(10.dp))

        BottomBorderTextField(
            value = config.accessKeyId,
            onValueChange = {
                onConfigChange(config.copy(accessKeyId = it))
                testResult = null
            },
            label = "Type access id..."
        )
        Spacer(Modifier.height(10.dp))

        BottomBorderTextField(
            value = config.secretAccessKey,
            onValueChange = {
                onConfigChange(config.copy(secretAccessKey = it))
                testResult = null
            },
            label = "Type secret key..."
        )
        Spacer(Modifier.height(10.dp))

        BottomBorderTextField(
            value = bucketInput,
            onValueChange = {
                bucketInput = it
                onConfigChange(config.copy(buckets = it.split(",").map { b -> b.trim() }.filter { b -> b.isNotEmpty() }))
            },
            label = "Type buckets (comma separated)...",
            singleLine = false
        )

        Spacer(Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(0.8f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Force Path Style(Should enable if you're using a custom)", style = MaterialTheme.typography.bodyLarge)
            Switch(
                checked = config.forcePathStyle,
                onCheckedChange = {
                    onConfigChange(config.copy(forcePathStyle = it))
                    testResult = null
                }
            )
        }

        Spacer(Modifier.height(24.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = {
                    scope.launch {
                        isTesting = true
                        s3Service.connect(config)
                        val result = s3Service.testConnection(config)
                        testResult = result
                        isTesting = false
                        if (result.isSuccess) {
                            showToast("Connection successful!", ToastType.SUCCESS)
                        } else {
                            showToast("Connection failed: ${result.exceptionOrNull()?.message}", ToastType.ERROR)
                        }
                    }
                },
                shape = RoundedCornerShape(4.dp),
                enabled = !isTesting
            ) {
                if (isTesting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text("Test Connection", color = Color.White)
            }

            Spacer(Modifier.width(16.dp))

            Button(
                onClick = onNext,
                shape = RoundedCornerShape(4.dp),
                enabled = testResult?.isSuccess == true && !isTesting,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    disabledContainerColor = Color(0xFFF6F6F6),
                    contentColor = Color.White,            // enabled text color
                    disabledContentColor = Color(0xFF8181A5) // disabled text color
                )
            ) {
                Text("Next")
            }
        }

        testResult?.let { result ->
            Spacer(Modifier.height(8.dp))
            if (result.isSuccess) {
                Text("Connection successful!", color = Color(0xFF2E7D32))
            } else {
                val error = result.exceptionOrNull()
                val message = error?.message ?: "Unknown error"
                Column {
                    Text("Connection failed: $message", color = MaterialTheme.colorScheme.error)
                    if (message.contains("SSLPeerUnverifiedException") || message.contains("Hostname") && message.contains("not verified")) {
                        Text(
                            "Tip: Try enabling 'Use Path-Style Access' below if using a custom endpoint or specific S3 regions.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
        }
    }
}
