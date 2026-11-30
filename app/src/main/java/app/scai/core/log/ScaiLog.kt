package app.scai.core.log

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList

enum class LogLevel(val letter: Char) { DEBUG('D'), INFO('I'), WARN('W'), ERROR('E') }

data class LogEntry(
    val timeMillis: Long,
    val level: LogLevel,
    val tag: String,
    val message: String,
    val error: String? = null,
) {
    override fun toString(): String = buildString {
        append(SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date(timeMillis)))
        append(' ').append(level.letter).append(' ').append(tag).append(": ").append(message)
        if (error != null) append(" — ").append(error)
    }
}

/** Destination for log entries (Logcat on Android, stdout in tests, …). */
fun interface LogSink {
    fun write(entry: LogEntry, throwable: Throwable?)
}

/**
 * Central application log. Platform-independent: Android output is attached as a [LogSink] at
 * start-up, so camera/protocol code never imports `android.util.Log` and stays unit-testable.
 * The in-memory ring feeds the Diagnostics screen and the exported diagnostics report.
 */
object ScaiLog {
    const val CAPACITY = 500

    private val sinks = CopyOnWriteArrayList<LogSink>()
    private val lock = Any()
    private val ring = ArrayDeque<LogEntry>(CAPACITY)
    private val _entries = MutableStateFlow<List<LogEntry>>(emptyList())

    /** Most recent entries, oldest first (DEBUG entries go to sinks only). */
    val entries: StateFlow<List<LogEntry>> = _entries

    @Volatile var minRingLevel: LogLevel = LogLevel.INFO

    fun addSink(sink: LogSink) { sinks += sink }
    fun removeSink(sink: LogSink) { sinks -= sink }

    fun d(tag: String, message: String, t: Throwable? = null) = log(LogLevel.DEBUG, tag, message, t)
    fun i(tag: String, message: String, t: Throwable? = null) = log(LogLevel.INFO, tag, message, t)
    fun w(tag: String, message: String, t: Throwable? = null) = log(LogLevel.WARN, tag, message, t)
    fun e(tag: String, message: String, t: Throwable? = null) = log(LogLevel.ERROR, tag, message, t)

    fun log(level: LogLevel, tag: String, message: String, t: Throwable? = null) {
        val entry = LogEntry(System.currentTimeMillis(), level, tag, message, t?.let { "${it.javaClass.simpleName}: ${it.message}" })
        sinks.forEach { runCatching { it.write(entry, t) } }
        if (level < minRingLevel) return
        synchronized(lock) {
            if (ring.size >= CAPACITY) ring.removeFirst()
            ring.addLast(entry)
            _entries.value = ring.toList()
        }
    }

    fun snapshot(): List<LogEntry> = synchronized(lock) { ring.toList() }

    fun clear() = synchronized(lock) { ring.clear(); _entries.value = emptyList() }
}
