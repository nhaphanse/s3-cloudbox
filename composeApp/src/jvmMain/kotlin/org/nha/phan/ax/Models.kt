package org.nha.phan.ax

import kotlinx.serialization.Serializable

@Serializable
enum class ToastType {
    SUCCESS, ERROR, INFO
}

data class ToastMessage(
    val message: String,
    val type: ToastType,
    val id: Long = System.currentTimeMillis()
)

data class S3Config(
    val endpoint: String = "",
    val region: String = "",
    val accessKeyId: String = "",
    val secretAccessKey: String = "",
    val buckets: List<String> = emptyList(),
    val forcePathStyle: Boolean = false
)

data class S3Bucket(
    val name: String
)

enum class OperationType { UPLOAD, DOWNLOAD, DELETE }

data class FileOperation(
    val id: Long = System.currentTimeMillis(),
    val type: OperationType,
    val fileName: String,
    val current: Int = 1,
    val total: Int = 1,
    val transferredBytes: Long = 0,
    val totalBytes: Long = 0
) {
    val formattedProgress: String
        get() = "${formatBytes(transferredBytes)} / ${formatBytes(totalBytes)}"

    companion object {
        fun formatBytes(bytes: Long): String {
            if (bytes <= 0) return "0 B"
            val units = arrayOf("B", "KB", "MB", "GB", "TB")
            val digitGroups = (Math.log10(bytes.toDouble()) / Math.log10(1024.0)).toInt()
            return String.format("%.2f %s", bytes / Math.pow(1024.0, digitGroups.toDouble()), units[digitGroups])
        }
    }
}

data class S3Object(
    val name: String,
    val modifiedDate: String,
    val sizeBytes: Long
) {
    val formattedSize: String
        get() {
            if (sizeBytes <= 0) return "0 B"
            val units = arrayOf("B", "KB", "MB", "GB", "TB")
            val digitGroups = (Math.log10(sizeBytes.toDouble()) / Math.log10(1024.0)).toInt()
            return String.format("%.2f %s", sizeBytes / Math.pow(1024.0, digitGroups.toDouble()), units[digitGroups])
        }
}
