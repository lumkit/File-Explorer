package io.github.lumkit.explorer.common.util

import java.text.DecimalFormat

fun Long.formatSize(): String {
    if (this <= 0) return "0 B"
    val units = listOf("B", "KB", "MB", "GB", "TB")
    var value = this.toDouble()
    var index = 0
    while (value >= 1024 && index < units.lastIndex) {
        value /= 1024
        index++
    }
    val pattern = if (value >= 100 || index == 0) "#,##0" else "#,##0.0"
    return "${DecimalFormat(pattern).format(value)} ${units[index]}"
}