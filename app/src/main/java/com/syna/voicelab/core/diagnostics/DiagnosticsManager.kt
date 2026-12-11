package com.syna.voicelab.core.diagnostics

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

class DiagnosticsManager(context: Context) {
    private val logFile = File(context.filesDir, "diagnostics/app.log").apply { parentFile?.mkdirs() }
    private val lock = Any()
    private val installed = AtomicBoolean(false)

    fun installUncaughtExceptionHandler() {
        if (!installed.compareAndSet(false, true)) return
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            record("CRASH", "Uncaught exception on ${thread.name}", error)
            previous?.uncaughtException(thread, error)
        }
    }

    fun record(category: String, message: String, error: Throwable? = null) {
        val timestamp = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSZ", Locale.US).format(Date())
        val safeMessage = message.replace(Regex("[\\r\\n]+"), " ").take(500)
        val stack = error?.stackTraceToString()?.take(12_000).orEmpty()
        synchronized(lock) {
            runCatching {
                logFile.appendText("[$timestamp] [$category] $safeMessage\n$stack\n")
                if (logFile.length() > 1_000_000L) {
                    val tail = logFile.readLines().takeLast(2_000).joinToString("\n")
                    logFile.writeText(tail)
                }
            }
        }
    }

    fun readRecent(): String = synchronized(lock) { runCatching { logFile.readText() }.getOrDefault("") }
    fun clear() = synchronized(lock) { logFile.delete(); logFile.parentFile?.mkdirs() }
}
