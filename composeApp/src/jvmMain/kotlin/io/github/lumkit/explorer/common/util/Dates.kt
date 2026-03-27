package io.github.lumkit.explorer.common.util

import java.text.SimpleDateFormat
import java.util.Date

fun Long.formatTimestamp(format: String = "yyyy-MM-dd HH:mm:ss"): String {
    return SimpleDateFormat(format).format(Date(this))
}
