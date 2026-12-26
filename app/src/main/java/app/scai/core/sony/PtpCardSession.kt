package app.scai.core.sony

import app.scai.core.camera.CameraIdentity
import app.scai.core.camera.CameraProp
import app.scai.core.camera.CameraSession
import app.scai.core.camera.CameraStatus
import app.scai.core.camera.Capability
import app.scai.core.camera.ConnectionKind
import app.scai.core.camera.LiveFrame
import app.scai.core.camera.MediaKind
import app.scai.core.camera.PropId
import app.scai.core.camera.RemoteMediaItem
import app.scai.core.camera.SessionEvent
import app.scai.core.camera.UnsupportedByCameraException
import app.scai.core.error.ErrorCategory
import app.scai.core.error.UserFacingException
import app.scai.core.log.ScaiLog
import app.scai.core.ptp.PtpException
import app.scai.core.ptp.PtpObjectInfo
import app.scai.core.ptp.PtpOp
import app.scai.core.ptp.PtpRc
import app.scai.core.ptp.PtpSession
import app.scai.core.ptp.StreamSink
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Camera in MTP / PTP "file transfer" mode: browse and import the memory card.
 * Remote shooting is not possible in this mode (a camera limitation, not an app one).
 */
class PtpCardSession(
    private val session: PtpSession,
    private val scope: CoroutineScope,
    private val autoImportEnabled: () -> Boolean,
) : CameraSession {
    override val kind = ConnectionKind.USB_MTP
    override var identity = CameraIdentity("Sony", "")
        private set
    private val _caps = MutableStateFlow(setOf(Capability.CONTENT_BROWSE, Capability.CONTENT_TRANSFER, Capability.MOVIE_TRANSFER, Capability.STORAGE_INFO))
    override val capabilities: StateFlow<Set<Capability>> = _caps
    private val _status = MutableStateFlow(CameraStatus())
    override val status: StateFlow<CameraStatus> = _status
    override val properties: StateFlow<List<CameraProp>> = MutableStateFlow(emptyList())
    private val _events = MutableSharedFlow<SessionEvent>(extraBufferCapacity = 64)
    override val events = _events.asSharedFlow()

    private val infoCache = ConcurrentHashMap<Long, PtpObjectInfo>()
    private var knownHandles: Set<Long> = emptySet()
    private var job: Job? = null
    @Volatile private var closed = false

    suspend fun start() {
        val info = session.open()
        identity = CameraIdentity(info.manufacturer.ifBlank { "Sony" }, info.model, info.deviceVersion, info.serialNumber)
        // Deleting is offered only when the camera itself lists DeleteObject for this session.
        if (info.supports(PtpOp.DeleteObject)) _caps.update { it + Capability.CONTENT_DELETE }
        refreshStorage()
        knownHandles = session.exclusive { allHandles() }.toSet()
        job = scope.launch(Dispatchers.IO) { watchLoop() }
    }

    private fun PtpSession.allHandles(): List<Long> =
        storageIds().flatMap { sid -> objectHandles(sid).toList() }

    private suspend fun refreshStorage() {
        runCatching {
            session.exclusive {
                val infos = storageIds().map { storageInfo(it) }
                _status.update {
                    it.copy(
                        storageFreeBytes = infos.sumOf { s -> s.freeSpaceBytes.coerceAtLeast(0) },
                        storageCapacityBytes = infos.sumOf { s -> s.maxCapacity.coerceAtLeast(0) },
                        remainingShots = infos.firstOrNull()?.freeSpaceImages?.takeIf { n -> n in 1 until 0xFFFFFFFFL },
                    )
                }
            }
        }
    }

    /** Detects new files written to the card while connected and offers them for auto import. */
    private suspend fun watchLoop() {
        var errors = 0
        while (scope.isActive && !closed) {
            delay(3000)
            try {
                if (!autoImportEnabled()) {
                    // Heartbeat: detect a lost link even when nothing is being imported.
                    session.exclusive { storageIds() }
                    errors = 0
                    continue
                }
                val now = session.exclusive { allHandles() }
                val added = now.filter { it !in knownHandles }
                knownHandles = now.toSet()
                for (h in added) {
                    val item = runCatching { session.exclusive { toItem(h, objectInfoWithSize(h)) } }.getOrNull() ?: continue
                    if (item.kind != MediaKind.OTHER) _events.tryEmit(SessionEvent.NewRemoteMedia(item))
                }
                if (added.isNotEmpty()) refreshStorage()
                errors = 0
            } catch (e: Exception) {
                ScaiLog.w("PtpCardSession", "Card watch failed (${errors + 1}/3)", e)
                if (++errors >= 3) {
                    _events.tryEmit(SessionEvent.Disconnected("Lost contact with the camera"))
                    break
                }
            }
        }
    }

    private fun toItem(handle: Long, info: PtpObjectInfo): RemoteMediaItem {
        infoCache[handle] = info
        return RemoteMediaItem(
            id = handle.toString(),
            name = info.filename,
            size = info.compressedSize,
            dateMillis = parsePtpDate(info.captureDate.ifBlank { info.modificationDate }),
            kind = MediaKind.fromName(info.filename),
            width = info.imageWidth.toInt(),
            height = info.imageHeight.toInt(),
            thumbnailAvailable = info.thumbSize > 0,
        )
    }

    override suspend fun listMedia(): List<RemoteMediaItem> = session.exclusive {
        val out = ArrayList<RemoteMediaItem>()
        for (h in allHandles()) {
            val info = infoCache[h] ?: runCatching { objectInfoWithSize(h) }.getOrNull() ?: continue
            if (info.isFolder) continue
            val item = toItem(h, info)
            if (item.kind != MediaKind.OTHER) out += item
        }
        knownHandles = knownHandles + out.map { it.id.toLong() }
        out.sortedByDescending { it.dateMillis ?: 0L }
    }

    override suspend fun thumbnail(item: RemoteMediaItem): ByteArray? =
        runCatching { session.exclusive { thumb(item.id.toLong()) } }.getOrNull()

    override suspend fun download(item: RemoteMediaItem, out: OutputStream, onProgress: (Long, Long) -> Unit): Long =
        session.exclusive {
            val sink = StreamSink(out, onProgress = { w, t -> onProgress(w, if (t > 0) t else item.size) })
            // Generous timeout: multi-GB XAVC files over USB 2.0 can take minutes per chunk window.
            getObject(item.id.toLong(), sink, timeoutMs = 120_000)
            sink.written
        }

    /**
     * Deletes one file on the card. Guards against deleting the wrong file: object handles are
     * only valid for this session, so the file is looked up again and must still have the same
     * name and size. Success is reported only when the camera no longer knows the handle.
     */
    override suspend fun deleteMedia(item: RemoteMediaItem) {
        if (Capability.CONTENT_DELETE !in _caps.value) throw UnsupportedByCameraException("The camera does not offer this on the current connection.")
        val handle = item.id.toLongOrNull() ?: throw UserFacingException("This file is not on the memory card.", ErrorCategory.CAMERA_REFUSED)
        session.exclusive {
            val info = runCatching { objectInfoWithSize(handle) }.getOrNull()
                ?: throw UserFacingException("The file is no longer on the memory card.", ErrorCategory.CAMERA_REFUSED)
            if (info.filename != item.name || (item.size > 0 && info.compressedSize != item.size)) {
                throw UserFacingException("The memory card has changed. Read it again, then try once more.", ErrorCategory.CAMERA_REFUSED)
            }
            if (info.protection != 0) throw UserFacingException("The file is protected. Remove the protection on the camera first.", ErrorCategory.CAMERA_REFUSED)
            val r = tx(PtpOp.DeleteObject, handle, 0L)
            if (!r.ok) throw PtpException("The camera refused to delete the file (${PtpRc.name(r.code)}).", r.code)
            val after = runCatching { objectInfo(handle) }
            if (after.isSuccess) throw UserFacingException("The file is still on the memory card, although the camera said it was deleted.", ErrorCategory.NOT_APPLIED)
            // Only "no such object" confirms the deletion; a broken link or another error does not.
            val code = (after.exceptionOrNull() as? PtpException)?.responseCode
            if (code != PtpRc.InvalidObjectHandle) {
                throw UserFacingException("SCAI could not confirm that the file was deleted. Read the card again to check.", ErrorCategory.NOT_APPLIED)
            }
        }
        infoCache.remove(handle)
        knownHandles = knownHandles - handle
        refreshStorage()
    }

    private val unsupported get() = UnsupportedByCameraException(
        "The camera is in MTP mode. To control it, set its USB mode to PC Remote."
    )

    override fun liveView(): Flow<LiveFrame> = emptyFlow()
    override suspend fun setProperty(id: PropId, code: String, key: String) = throw unsupported
    override suspend fun stepProperty(id: PropId, code: String, delta: Int) = throw unsupported
    override suspend fun halfPress(pressed: Boolean) = throw unsupported
    override suspend fun capture() = throw unsupported
    override suspend fun startRecording() = throw unsupported
    override suspend fun stopRecording() = throw unsupported
    override suspend fun touchFocus(x: Float, y: Float) = throw unsupported
    override suspend fun driveFocus(step: Int) = throw unsupported

    override val capabilityEvidence: Map<Capability, String>
        get() = if (Capability.CONTENT_DELETE in _caps.value) mapOf(Capability.CONTENT_DELETE to "DeviceInfo lists DeleteObject (0x100B)") else emptyMap()

    /** DeviceInfo operations, so an export shows exactly what this camera offers in MTP mode. */
    override fun diagnostics(): String = runCatching {
        val ops = session.deviceInfo.operations.sorted().joinToString(" ") { "0x%04X".format(it) }
        "MTP DeviceInfo operations: $ops\nDeleteObject offered: ${if (session.deviceInfo.supports(PtpOp.DeleteObject)) "yes" else "no"}\n"
    }.getOrDefault("")

    override val linkInfo: String? get() = session.transport.linkInfo
    override val linkSpeed: app.scai.core.ptp.LinkSpeed get() = session.transport.linkSpeed

    override suspend fun close() {
        closed = true
        job?.cancel()
        session.close()
    }

    companion object {
        /** PTP date: YYYYMMDDThhmmss[.s][Z|+hhmm]. */
        fun parsePtpDate(s: String): Long? {
            if (s.length < 15) return null
            return runCatching {
                SimpleDateFormat("yyyyMMdd'T'HHmmss", Locale.US).parse(s.substring(0, 15))?.time
            }.onFailure { ScaiLog.d("PtpCardSession", "Bad date $s") }.getOrNull()
        }
    }
}
