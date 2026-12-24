package app.scai.core.ptp

import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.OutputStream

data class PtpResponse(val code: Int, val transactionId: Int, val params: LongArray) {
    val ok: Boolean get() = code == PtpRc.OK
    fun param(i: Int): Long = if (i < params.size) params[i] else 0L
    override fun equals(other: Any?) = other is PtpResponse && other.code == code && other.transactionId == transactionId && other.params.contentEquals(params)
    override fun hashCode() = code * 31 + transactionId
}

data class PtpEventData(val code: Int, val transactionId: Int, val params: LongArray) {
    fun param(i: Int): Long = if (i < params.size) params[i] else 0L
    override fun equals(other: Any?) = other is PtpEventData && other.code == code && other.params.contentEquals(params)
    override fun hashCode() = code
}

/** Receives a data-in phase. [begin] gets the announced payload length or -1 when unknown. */
interface PtpDataSink {
    fun begin(totalLength: Long) {}
    fun write(buf: ByteArray, off: Int, len: Int)
}

class ByteArraySink : PtpDataSink {
    private val out = ByteArrayOutputStream()
    override fun begin(totalLength: Long) {
        if (totalLength in 1..64L * 1024 * 1024) out.reset()
    }
    override fun write(buf: ByteArray, off: Int, len: Int) = out.write(buf, off, len)
    fun bytes(): ByteArray = out.toByteArray()
}

/** Streams a data phase to an [OutputStream], reporting progress and counting bytes. */
class StreamSink(
    private val out: OutputStream,
    private val onProgress: (written: Long, total: Long) -> Unit = { _, _ -> },
    private val cancelled: () -> Boolean = { false },
) : PtpDataSink {
    var total: Long = -1; private set
    var written: Long = 0; private set
    private var lastReport = 0L

    override fun begin(totalLength: Long) { total = totalLength; written = 0 }
    override fun write(buf: ByteArray, off: Int, len: Int) {
        if (cancelled()) throw PtpException("Transfer cancelled")
        out.write(buf, off, len)
        written += len
        val now = System.nanoTime()
        if (now - lastReport > 100_000_000L || written == total) {
            lastReport = now
            onProgress(written, total)
        }
    }
}

/** A PTP transport (USB bulk pipes or PTP/IP TCP channels). Not thread safe: callers serialise. */
interface PtpTransport : Closeable {
    val description: String
    val isOpen: Boolean

    /** Link details for diagnostics (e.g. USB speed derived from the endpoint packet size); null if unknown. */
    val linkInfo: String? get() = null

    /** Structured link class (USB speed / Wi-Fi); [LinkSpeed.UNKNOWN] if the transport cannot tell. */
    val linkSpeed: LinkSpeed get() = LinkSpeed.UNKNOWN

    /**
     * Executes one PTP transaction.
     * @param dataOut payload for a data-out phase, or null
     * @param sink receives a data-in phase if the responder sends one
     */
    fun transaction(
        op: Int,
        params: LongArray = LongArray(0),
        dataOut: ByteArray? = null,
        sink: PtpDataSink? = null,
        timeoutMs: Int = 10_000,
    ): PtpResponse

    /** Waits up to [timeoutMs] for an asynchronous event; returns null on timeout. */
    fun pollEvent(timeoutMs: Int): PtpEventData?

    /** Resets the transaction counter (called on OpenSession, which uses transaction id 0). */
    fun resetTransactions()
}

internal object PtpContainer {
    const val COMMAND = 1
    const val DATA = 2
    const val RESPONSE = 3
    const val EVENT = 4
    const val HEADER = 12
}
