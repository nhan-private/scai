package app.scai.core.camera

import java.util.concurrent.ConcurrentHashMap

/**
 * Interprets a camera's movie-recording-state property whose values are not documented
 * (Sony 0xD21D, named by libgphoto2 without a value table). Nothing is assumed about the values:
 *
 *  - When SCAI sends "start" and the value changes from A to B, B means "recording" and A "idle".
 *    "stop" is learned the same way. The mapping is remembered per camera body (serial) for the
 *    app's lifetime, so a reconnection can tell whether the camera is still recording.
 *  - Once learned, changes made on the camera itself (REC button) are recognised.
 *  - Before that, a change without a SCAI command is reported as [Event.UNKNOWN_CHANGE].
 *  - If the value does not change within [confirmTimeoutMs] of a command, [Event.NOT_CONFIRMED].
 *
 * Pure and thread-confined (the session's property poll calls it); unit-tested.
 */
class MovieStateTracker(
    private val cameraKey: String? = null,
    private val confirmTimeoutMs: Long = 3000,
) {
    enum class Event { CONFIRMED_START, CONFIRMED_STOP, CAMERA_STARTED, CAMERA_STOPPED, UNKNOWN_CHANGE, NOT_CONFIRMED }

    data class Mapping(val idle: Long, val recording: Long)

    private data class Pending(val start: Boolean, val before: Long?, val sentAtMs: Long)

    var mapping: Mapping? = cameraKey?.let { learnedMappings[it] }
        private set
    private var pending: Pending? = null
    private var last: Long? = null

    val learned: Boolean get() = mapping != null

    /** True/false when the last observed value is known to mean recording/idle; null when unknown. */
    val recordingNow: Boolean?
        get() { val m = mapping ?: return null; val v = last ?: return null; return when (v) { m.recording -> true; m.idle -> false; else -> null } }

    fun commandSent(start: Boolean, nowMs: Long) { pending = Pending(start, last, nowMs) }

    /** Feeds the current value (null when the camera does not report the property). */
    fun observe(value: Long?, nowMs: Long): Event? {
        val prev = last
        last = value
        pending?.let { p ->
            val m = mapping
            val target = if (m == null) null else if (p.start) m.recording else m.idle
            when {
                value != null && target != null && value == target -> { pending = null; return if (p.start) Event.CONFIRMED_START else Event.CONFIRMED_STOP }
                value != null && p.before != null && value != p.before -> {
                    pending = null
                    learn(if (p.start) Mapping(idle = p.before, recording = value) else Mapping(idle = value, recording = p.before))
                    return if (p.start) Event.CONFIRMED_START else Event.CONFIRMED_STOP
                }
                nowMs - p.sentAtMs > confirmTimeoutMs -> { pending = null; return Event.NOT_CONFIRMED }
                else -> return null
            }
        }
        if (value == null || prev == null || value == prev) return null
        val m = mapping ?: return Event.UNKNOWN_CHANGE
        return when (value) { m.recording -> Event.CAMERA_STARTED; m.idle -> Event.CAMERA_STOPPED; else -> Event.UNKNOWN_CHANGE }
    }

    private fun learn(m: Mapping) {
        if (m.idle == m.recording) return
        mapping = m
        cameraKey?.let { learnedMappings[it] = m }
    }

    companion object {
        /** Mappings learned in this app run, per camera (model + serial). */
        private val learnedMappings = ConcurrentHashMap<String, Mapping>()
        fun forget(key: String) { learnedMappings.remove(key) }
    }
}
