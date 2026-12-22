package com.retroemulator.launcher.model

import java.io.File
import java.util.Locale

data class GameEntry(
    val title: String,
    val romFile: File,
    val system: GameSystem,
    val coverFile: File?,
    val isExternalUsb: Boolean,
    val fileSizeBytes: Long
) {
    fun formattedSize(): String {
        val kb = fileSizeBytes / 1024.0
        val mb = kb / 1024.0
        return if (mb >= 1.0) {
            String.format(Locale.US, "%.1f MB", mb)
        } else {
            String.format(Locale.US, "%.0f KB", kb.coerceAtLeast(1.0))
        }
    }
}
