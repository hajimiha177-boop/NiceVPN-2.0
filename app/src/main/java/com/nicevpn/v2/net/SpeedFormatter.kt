package com.nicevpn.v2.net

object SpeedFormatter {
    fun formatSpeed(bytesPerSec: Long): String {
        val value = bytesPerSec.coerceAtLeast(0).toDouble()
        return when {
            value < 1024 -> "${value.toInt()} B/s"
            value < 1024 * 1024 -> String.format("%.1f KB/s", value / 1024.0)
            value < 1024 * 1024 * 1024 -> String.format("%.2f MB/s", value / (1024.0 * 1024.0))
            else -> String.format("%.2f GB/s", value / (1024.0 * 1024.0 * 1024.0))
        }
    }

    fun formatBytes(bytes: Long): String {
        val value = bytes.coerceAtLeast(0).toDouble()
        return when {
            value < 1024 -> "${value.toInt()} B"
            value < 1024 * 1024 -> String.format("%.1f KB", value / 1024.0)
            value < 1024 * 1024 * 1024 -> String.format("%.2f MB", value / (1024.0 * 1024.0))
            else -> String.format("%.2f GB", value / (1024.0 * 1024.0 * 1024.0))
        }
    }

    fun deltaPerSecond(previous: Long, current: Long, elapsedMs: Long): Long {
        if (previous < 0 || current < 0 || elapsedMs <= 0) return 0
        val delta = (current - previous).coerceAtLeast(0)
        return delta * 1000L / elapsedMs
    }
}
