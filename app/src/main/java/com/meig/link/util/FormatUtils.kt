package com.meig.link.util

import java.util.Locale

object FormatUtils {
    fun formatSpeed(bytesPerSec: Long): String {
        val bps = bytesPerSec * 8.0
        return when {
            bps >= 1_000_000_000 -> String.format(Locale.US, "%.1f Gbps", bps / 1_000_000_000.0)
            bps >= 1_000_000 -> String.format(Locale.US, "%.1f Mbps", bps / 1_000_000.0)
            bps >= 1_000 -> String.format(Locale.US, "%.0f Kbps", bps / 1_000.0)
            else -> "${bytesPerSec} B/s"
        }
    }

    fun formatBytes(bytes: Long): String {
        val gb = bytes / (1024.0 * 1024.0 * 1024.0)
        val mb = bytes / (1024.0 * 1024.0)
        return when {
            gb >= 1000 -> String.format(Locale.US, "%.2f TB", gb / 1024.0)
            gb >= 1 -> String.format(Locale.US, "%.1f GB", gb)
            else -> String.format(Locale.US, "%.0f MB", mb)
        }
    }

    fun formatDuration(seconds: Long): String {
        val d = seconds / 86400
        val h = (seconds % 86400) / 3600
        val m = (seconds % 3600) / 60
        return when {
            d > 0 -> "${d}h ${h}j ${m}m"
            h > 0 -> "${h}j ${m}m"
            else -> "${m}m"
        }
    }

    fun rssiLabel(rssi: Int?): String = when {
        rssi == null -> "-"
        rssi >= -55 -> "Sangat Kuat"
        rssi >= -68 -> "Baik"
        rssi >= -78 -> "Cukup"
        else -> "Lemah"
    }
}
