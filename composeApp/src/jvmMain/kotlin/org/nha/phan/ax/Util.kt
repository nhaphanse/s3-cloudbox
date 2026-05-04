package org.nha.phan.ax

class Util {
    fun Long.toMB(): String {
        val mb = this / (1024.0 * 1024.0)
        return String.format("%.2f MB", mb)
    }
}