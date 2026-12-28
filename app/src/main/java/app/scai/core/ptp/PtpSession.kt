package app.scai.core.ptp

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Serialises PTP transactions on one transport. Live view, property polling and user
 * commands all share the single command pipe, so every call goes through [mutex].
 */
class PtpSession(val transport: PtpTransport) {
    private val mutex = Mutex()
    lateinit var deviceInfo: PtpDeviceInfo
        private set
    var sessionOpen = false
        private set

    suspend fun <T> exclusive(block: suspend PtpSession.() -> T): T =
        mutex.withLock { withContext(Dispatchers.IO) { block() } }

    /** Raw transaction without locking; only call inside [exclusive]. */
    fun tx(op: Int, vararg params: Long, dataOut: ByteArray? = null, sink: PtpDataSink? = null, timeoutMs: Int = 10_000): PtpResponse =
        transport.transaction(op, params, dataOut, sink, timeoutMs)

    fun txOk(op: Int, vararg params: Long, dataOut: ByteArray? = null, sink: PtpDataSink? = null, timeoutMs: Int = 10_000): PtpResponse {
        val r = transport.transaction(op, params, dataOut, sink, timeoutMs)
        if (!r.ok) throw PtpException("Operation 0x%04X failed: %s".format(op, PtpRc.name(r.code)), r.code)
        return r
    }

    fun txData(op: Int, vararg params: Long, timeoutMs: Int = 10_000): ByteArray {
        val sink = ByteArraySink()
        txOk(op, *params, sink = sink, timeoutMs = timeoutMs)
        return sink.bytes()
    }

    suspend fun open(): PtpDeviceInfo = exclusive {
        // GetDeviceInfo may be issued outside a session.
        deviceInfo = PtpDeviceInfo.parse(txData(PtpOp.GetDeviceInfo))
        transport.resetTransactions()
        val r = tx(PtpOp.OpenSession, 1L)
        if (!r.ok && r.code != PtpRc.SessionAlreadyOpen) {
            throw PtpException("OpenSession failed: ${PtpRc.name(r.code)}", r.code)
        }
        if (r.code == PtpRc.SessionAlreadyOpen) {
            // Re-open cleanly so transaction ids are in sync.
            tx(PtpOp.CloseSession)
            transport.resetTransactions()
            txOk(PtpOp.OpenSession, 1L)
        }
        sessionOpen = true
        deviceInfo
    }

    /** Ends the session and begins a new one on the same connection. */
    suspend fun reopen() {
        exclusive {
            tx(PtpOp.CloseSession)
            sessionOpen = false
            transport.resetTransactions()
            txOk(PtpOp.OpenSession, 1L)
            sessionOpen = true
        }
    }

    fun refreshDeviceInfo(): PtpDeviceInfo {
        deviceInfo = PtpDeviceInfo.parse(txData(PtpOp.GetDeviceInfo))
        return deviceInfo
    }

    suspend fun close() {
        runCatching {
            exclusive { if (sessionOpen) runCatching { tx(PtpOp.CloseSession, timeoutMs = 2000) } }
        }
        sessionOpen = false
        runCatching { transport.close() }
    }

    fun storageIds(): LongArray = PtpReader(txData(PtpOp.GetStorageIDs)).u32Array()

    fun storageInfo(id: Long): PtpStorageInfo = PtpStorageInfo.parse(txData(PtpOp.GetStorageInfo, id))

    fun objectHandles(storage: Long, parent: Long = 0L, format: Long = 0L): LongArray =
        PtpReader(txData(PtpOp.GetObjectHandles, storage, format, parent, timeoutMs = 60_000)).u32Array()

    fun objectInfo(handle: Long): PtpObjectInfo = PtpObjectInfo.parse(txData(PtpOp.GetObjectInfo, handle))

    /**
     * [objectInfo] with the real size. ObjectInfo has 32 bits for it, so a movie of 4 GB or more only says that it is that
     * large; cameras that list the MTP operation GetObjectPropValue know the exact number.
     */
    fun objectInfoWithSize(handle: Long): PtpObjectInfo {
        val info = objectInfo(handle)
        if (info.compressedSize != PtpObjectInfo.SIZE_4GB_OR_MORE || !deviceInfo.supports(PtpOp.GetObjectPropValue)) return info
        val size = runCatching { PtpReader(txData(PtpOp.GetObjectPropValue, handle, PtpObjectInfo.PROP_OBJECT_SIZE.toLong())).u64() }.getOrNull()
        return if (size != null && size >= PtpObjectInfo.SIZE_4GB_OR_MORE) info.copy(compressedSize = size) else info
    }

    fun getObject(handle: Long, sink: PtpDataSink, timeoutMs: Int = 30_000): PtpResponse =
        txOk(PtpOp.GetObject, handle, sink = sink, timeoutMs = timeoutMs)

    fun thumb(handle: Long): ByteArray = txData(PtpOp.GetThumb, handle)

    fun propDesc(code: Int): PtpPropDesc = PtpPropDesc.parseStandard(txData(PtpOp.GetDevicePropDesc, code.toLong()))
}
