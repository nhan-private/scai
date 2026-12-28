package app.scai.core.diag

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import java.io.File

/**
 * Phase 14: one sample of the phone's own state while SCAI runs — battery, temperature, thermal status,
 * the app's CPU time, memory, threads and open files. Every value is read from Android on the phone;
 * a value the phone does not report is null (written `na`), never estimated.
 */
data class DeviceHealthSample(
    /** SystemClock.elapsedRealtime() of the sample. */
    val atMillis: Long,
    val batteryPercent: Int?,
    val batteryTempC: Float?,
    val charging: Boolean?,
    /** Instantaneous battery current, µA (sign and accuracy vary by phone; many report 0 or nothing). */
    val batteryCurrentMicroA: Long?,
    /** PowerManager thermal status 0 (none) … 6 (shutdown). */
    val thermalStatus: Int?,
    /** PowerManager.getThermalHeadroom(10 s): 1.0 = throttling expected; NaN/null when unsupported. */
    val thermalHeadroom: Float?,
    /** CPU time this process used since it started, ms. */
    val processCpuMillis: Long,
    val javaHeapUsedBytes: Long,
    val javaHeapMaxBytes: Long,
    val nativeHeapBytes: Long,
    val threads: Int?,
    val openFiles: Int?,
)

/**
 * Health of one session: a sample taken when tracking started (live view went live) compared with a
 * sample taken now. The rates are only reported for sessions long enough to mean something.
 */
class DeviceHealthSummary(val start: DeviceHealthSample, val now: DeviceHealthSample, val worstThermal: Int?, val maxTempC: Float?, val cores: Int) {
    val minutes: Double get() = (now.atMillis - start.atMillis) / 60_000.0

    /** Battery percentage points used per hour; null when charging, unknown or the session is under [MIN_MINUTES]. */
    val batteryPerHour: Double? get() {
        val a = start.batteryPercent ?: return null; val b = now.batteryPercent ?: return null
        if (start.charging == true || now.charging == true || minutes < MIN_MINUTES) return null
        return (a - b) / (minutes / 60.0)
    }

    /** Average CPU use of the whole app over the session, % of ONE core (200 % = two cores busy). */
    val cpuPercentOfOneCore: Double? get() {
        val wall = now.atMillis - start.atMillis
        if (wall <= 0) return null
        return (now.processCpuMillis - start.processCpuMillis) * 100.0 / wall
    }

    val tempRiseC: Float? get() { val a = start.batteryTempC ?: return null; val b = now.batteryTempC ?: return null; return b - a }

    fun fields(): LinkedHashMap<String, String> {
        val m = LinkedHashMap<String, String>()
        fun put(k: String, v: Any?) { m[k] = when (v) { null -> NA; is Float -> "%.2f".format(java.util.Locale.US, v); is Double -> "%.2f".format(java.util.Locale.US, v); else -> v.toString() } }
        put("schema", 1)
        put("session.minutes", minutes); put("cpu.cores", cores)
        put("battery.start_percent", start.batteryPercent); put("battery.now_percent", now.batteryPercent)
        put("battery.charging", now.charging); put("battery.percent_per_hour", batteryPerHour)
        put("battery.current_ua", now.batteryCurrentMicroA)
        put("battery.temp_start_c", start.batteryTempC); put("battery.temp_now_c", now.batteryTempC)
        put("battery.temp_max_c", maxTempC); put("battery.temp_rise_c", tempRiseC)
        put("thermal.status_now", now.thermalStatus); put("thermal.status_worst", worstThermal)
        put("thermal.status_name", now.thermalStatus?.let(::thermalName)); put("thermal.headroom", now.thermalHeadroom)
        put("app.cpu_percent_of_one_core", cpuPercentOfOneCore)
        put("app.java_heap_mb", now.javaHeapUsedBytes / 1048576.0); put("app.java_heap_max_mb", now.javaHeapMaxBytes / 1048576.0)
        put("app.java_heap_start_mb", start.javaHeapUsedBytes / 1048576.0)
        put("app.native_heap_mb", now.nativeHeapBytes / 1048576.0); put("app.native_heap_start_mb", start.nativeHeapBytes / 1048576.0)
        put("app.threads_start", start.threads); put("app.threads_now", now.threads)
        put("app.open_files_start", start.openFiles); put("app.open_files_now", now.openFiles)
        put("hardware_verified", "no")
        return m
    }

    fun toKeyValue(): String = buildString {
        appendLine(BEGIN)
        fields().forEach { (k, v) -> append(k).append('=').appendLine(v) }
        appendLine(END)
    }

    companion object {
        const val NA = "na"
        const val BEGIN = "--- scai device health v1 ---"
        const val END = "--- end device health ---"
        /** Below this a battery percentage per hour is mostly rounding (the phone reports whole percent). */
        const val MIN_MINUTES = 10.0

        fun thermalName(s: Int) = when (s) {
            0 -> "none"; 1 -> "light"; 2 -> "moderate"; 3 -> "severe"; 4 -> "critical"; 5 -> "emergency"; 6 -> "shutdown"; else -> "unknown($s)"
        }
    }
}

/**
 * Takes [DeviceHealthSample]s and keeps the session start, the worst thermal status and the hottest
 * battery temperature seen. Sampling is cheap (a sticky broadcast read, a few system calls); the live
 * view controller calls [track] about every ten seconds while live view runs.
 */
class DeviceHealthTracker(private val context: Context) {
    private val lock = Any()
    private var start: DeviceHealthSample? = null
    private var worstThermal: Int? = null
    private var maxTemp: Float? = null

    fun sample(): DeviceHealthSample {
        val battery = runCatching { context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }.getOrNull()
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val temp = battery?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
        val plugged = battery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1) ?: -1
        val bm = context.getSystemService(BatteryManager::class.java)
        val current = bm?.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)?.takeIf { it != Long.MIN_VALUE && it != 0L }
        val pm = context.getSystemService(PowerManager::class.java)
        val rt = Runtime.getRuntime()
        return DeviceHealthSample(
            atMillis = SystemClock.elapsedRealtime(),
            batteryPercent = if (level >= 0 && scale > 0) level * 100 / scale else null,
            batteryTempC = if (temp != Int.MIN_VALUE) temp / 10f else null,
            charging = if (battery != null && plugged >= 0) plugged != 0 else null,
            batteryCurrentMicroA = current,
            thermalStatus = runCatching { pm?.currentThermalStatus }.getOrNull(),
            thermalHeadroom = if (Build.VERSION.SDK_INT >= 30) runCatching { pm?.getThermalHeadroom(10) }.getOrNull()?.takeIf { !it.isNaN() } else null,
            processCpuMillis = Process.getElapsedCpuTime(),
            javaHeapUsedBytes = rt.totalMemory() - rt.freeMemory(),
            javaHeapMaxBytes = rt.maxMemory(),
            nativeHeapBytes = android.os.Debug.getNativeHeapAllocatedSize(),
            threads = runCatching { File("/proc/self/task").list()?.size }.getOrNull(),
            openFiles = runCatching { File("/proc/self/fd").list()?.size }.getOrNull(),
        )
    }

    /** Records a sample; the first one after [reset] becomes the session start. */
    fun track(): DeviceHealthSample {
        val s = sample()
        synchronized(lock) {
            if (start == null) start = s
            s.thermalStatus?.let { t -> worstThermal = maxOf(worstThermal ?: t, t) }
            s.batteryTempC?.let { t -> maxTemp = maxOf(maxTemp ?: t, t) }
        }
        return s
    }

    /** Starts a new session (live view started from OFF). */
    fun reset() = synchronized(lock) { start = null; worstThermal = null; maxTemp = null }

    /** Summary from the session start (or from now, when nothing was tracked) to a fresh sample. */
    fun summary(): DeviceHealthSummary {
        val now = track()
        synchronized(lock) {
            return DeviceHealthSummary(start ?: now, now, worstThermal, maxTemp, Runtime.getRuntime().availableProcessors())
        }
    }
}
