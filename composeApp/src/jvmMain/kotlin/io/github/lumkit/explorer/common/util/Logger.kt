package io.github.lumkit.explorer.common.util

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlin.time.Clock

enum class LogLevel { DEBUG, INFO, WARN, ERROR }

data class LogEvent(
    val level: LogLevel,
    val tag: String?,
    val message: String,
    val timestamp: String = Clock.System.now().toEpochMilliseconds().formatTimestamp()
)

private const val RESET = "\u001B[0m"
private const val BLUE = "\u001B[34m"
private const val GREEN = "\u001B[32m"
private const val YELLOW = "\u001B[33m"
private const val RED = "\u001B[31m"

fun platformPrint(level: LogLevel, tag: String?, text: String) {
    val color = when (level) {
        LogLevel.DEBUG -> BLUE
        LogLevel.INFO -> GREEN
        LogLevel.WARN -> YELLOW
        LogLevel.ERROR -> RED
    }
    println("$color$text$RESET")
}

object ExplorerLogger {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val channel = Channel<LogEvent>(capacity = 1024)
    var enabled: Boolean = true
    var minLevel: LogLevel = LogLevel.DEBUG
    
    init {
        scope.launch {
            while (isActive) {
                val e = channel.receiveCatching().getOrNull() ?: continue
                val text = format(e)
                platformPrint(e.level, e.tag, text)
            }
        }
    }

    private fun allow(level: LogLevel): Boolean {
        return enabled && level.ordinal >= minLevel.ordinal
    }

    private fun format(e: LogEvent): String {
        val tag = e.tag ?: "CG"
        return "[${e.timestamp}][$tag][${e.level}] ${e.message}"
    }

    fun debug(message: String, tag: String? = null) {
        if (!allow(LogLevel.DEBUG)) return
        channel.trySend(LogEvent(LogLevel.DEBUG, tag, message))
    }

    fun info(message: String, tag: String? = null) {
        if (!allow(LogLevel.INFO)) return
        channel.trySend(LogEvent(LogLevel.INFO, tag, message))
    }

    fun warn(message: String, tag: String? = null) {
        if (!allow(LogLevel.WARN)) return
        channel.trySend(LogEvent(LogLevel.WARN, tag, message))
    }

    fun error(message: String, tag: String? = null) {
        if (!allow(LogLevel.ERROR)) return
        channel.trySend(LogEvent(LogLevel.ERROR, tag, message))
    }
}

fun logD(message: String, tag: String? = null) {
    ExplorerLogger.debug(message, tag)
}

fun logI(message: String, tag: String? = null) {
    ExplorerLogger.info(message, tag)
}

fun logW(message: String, tag: String? = null) {
    ExplorerLogger.warn(message, tag)
}

fun logE(message: String, tag: String? = null) {
    ExplorerLogger.error(message, tag)
}
