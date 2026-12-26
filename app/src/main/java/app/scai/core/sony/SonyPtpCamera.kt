package app.scai.core.sony

import app.scai.core.camera.CameraIdentity
import app.scai.core.camera.CameraProp
import app.scai.core.camera.CameraSession
import app.scai.core.camera.CameraStatus
import app.scai.core.camera.Capability
import app.scai.core.camera.CaptureReceiver
import app.scai.core.camera.ConnectionKind
import app.scai.core.camera.FocusState
import app.scai.core.camera.IncomingFile
import app.scai.core.camera.LiveFrame
import app.scai.core.camera.MagnifierAction
import app.scai.core.camera.MediaKind
import app.scai.core.camera.ModeKind
import app.scai.core.camera.MovieStateTracker
import app.scai.core.camera.PropId
import app.scai.core.camera.SessionEvent
import app.scai.core.camera.TransferOrigin
import app.scai.core.camera.UnsupportedByCameraException
import app.scai.core.compat.ShootingModes
import app.scai.core.error.ErrorMapper
import app.scai.core.live.FrameBufferPool
import app.scai.core.live.FrameFingerprint
import app.scai.core.live.LiveViewMetrics
import app.scai.core.live.PtpPullScheduler
import app.scai.core.live.ReplyClass
import app.scai.core.log.ScaiLog
import app.scai.core.ptp.ByteArraySink
import app.scai.core.ptp.JpegLocator
import app.scai.core.ptp.PtpException
import app.scai.core.ptp.PtpObjectInfo
import app.scai.core.ptp.PtpOp
import app.scai.core.ptp.PtpPropDesc
import app.scai.core.ptp.PtpRc
import app.scai.core.ptp.PtpResponse
import app.scai.core.ptp.PtpSession
import app.scai.core.ptp.PtpType
import app.scai.core.ptp.PtpValue
import app.scai.core.ptp.PtpWriter
import app.scai.core.ptp.PtpEvent
import app.scai.core.ptp.SonyAccess
import app.scai.core.ptp.SonyPropParser
import app.scai.core.ptp.StreamSink
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.coroutineContext

/**
 * Sony "PC Remote" control over PTP (USB) or PTP/IP (Wi-Fi).
 *
 * Capture pipeline (the critical path for direct photo saving):
 *  1. Half-press (AF) and full-press the shutter through SetControlDeviceB, held until the camera has focused.
 *  2. Wait for ObjectInMemory (0xD215) > 0x8000 or a Sony ObjectAdded event.
 *  3. GetObjectInfo/GetObject on the in-memory handle 0xFFFFC001, streaming the original file to
 *     the [CaptureReceiver], which verifies size and publishes it to Android storage.
 *  4. Repeat while more objects are pending (RAW+JPEG yields two objects).
 *
 * Photos taken with the camera's own shutter button while connected are drained the same way,
 * provided the camera's save destination includes the phone ("PC").
 */
class SonyPtpCamera(
    private val session: PtpSession,
    override val kind: ConnectionKind,
    private val receiver: CaptureReceiver,
    private val scope: CoroutineScope,
    /** 0x0011 = phone + card, 0x0001 = phone only. */
    private val saveDestination: () -> Int,
    /**
     * Property poll interval. The poll is a backup to the camera's events, so it is slower while
     * SCAI is in the background (battery); captures and changes still arrive through events.
     */
    private val pollIntervalMs: () -> Long = { POLL_FOREGROUND_MS },
    /** The photo files SCAI is set to save by itself; null when it saves none, then the camera's choice stays as it is. */
    private val wantedFiles: () -> WantedFiles? = { WantedFiles() },
    /** False makes SCAI ask for protocol 2.00 only, the user's way out should a camera behave oddly in 3.00. */
    private val newestProtocol: () -> Boolean = { true },
) : CameraSession {

    override var identity = CameraIdentity("Sony", "")
        private set

    private val _capabilities = MutableStateFlow<Set<Capability>>(emptySet())
    override val capabilities: StateFlow<Set<Capability>> = _capabilities
    private val _status = MutableStateFlow(CameraStatus())
    override val status: StateFlow<CameraStatus> = _status
    private val _properties = MutableStateFlow<List<CameraProp>>(emptyList())
    override val properties: StateFlow<List<CameraProp>> = _properties
    private val _events = MutableSharedFlow<SessionEvent>(extraBufferCapacity = 32)
    override val events = _events.asSharedFlow()

    /** The protocol level SCAI speaks with this camera ([SonyAccess]), and how it came to it (diagnostics). */
    @Volatile private var level = SonyAccess.LEVEL_2
    private var levelNote = ""
    @Volatile private var vendor = SonyVendorInfo.EMPTY
    /** When the camera finished switching to remote control. */
    @Volatile private var readyAtNs = 0L
    @Volatile private var report = CapabilityReport(emptySet(), emptyMap())
    override val capabilityEvidence: Map<Capability, String> get() = report.evidence
    @Volatile private var descs: Map<Int, PtpPropDesc> = emptyMap()
    /** The reply [descs] was read from: a camera often sends the same table again, and then there is nothing to work out. */
    private var tableBytes = ByteArray(0)
    /** Why the table is incomplete; null when every entry was read. */
    @Volatile private var tableError: String? = null
    /** Number of the newest table request (guarded by the session) and of the newest reply in use. */
    private var tableRequests = 0L
    private var tableInUse = 0L
    private val propList = SonyPropList()
    /** The modes that can be chosen from here on a body without a mode dial; stored settings (MR) are on no camera's list. */
    private var bodyModes = emptyList<String>()
    /** The table the published settings were made from. */
    private var published: Map<Int, PtpPropDesc>? = null
    private var movieTracker = MovieStateTracker()
    @Volatile private var unknownChangeReported = false
    private val refreshSignal = Channel<Unit>(Channel.CONFLATED)
    /** Set by user actions (half-press, record) whose result should not wait for coalescing. */
    private val urgentRefresh = java.util.concurrent.atomic.AtomicBoolean(false)
    /** Number of live-view streams currently running (property refreshes are coalesced meanwhile). */
    private val liveStreams = java.util.concurrent.atomic.AtomicInteger(0)

    /** When the newest refresh request was raised (System.nanoTime). */
    @Volatile private var refreshRequestedNs = 0L
    /** Start time of the newest property read that completed successfully. */
    @Volatile private var lastReadStartNs = 0L
    /** Setting changes from SCAI between their request and their read-back. */
    private val settingsInFlight = java.util.concurrent.atomic.AtomicInteger(0)

    private fun requestRefresh(urgent: Boolean) {
        if (urgent) urgentRefresh.set(true)
        refreshRequestedNs = System.nanoTime()
        refreshSignal.trySend(Unit)
    }
    private val objectSignal = Channel<Unit>(Channel.CONFLATED)
    private val drainMutex = Mutex()
    private var jobs = mutableListOf<Job>()
    @Volatile private var closed = false
    @Volatile private var captureInProgress = false
    /** Shutter and AF buttons SCAI holds down on the camera right now. */
    private val buttonsDown = java.util.concurrent.ConcurrentHashMap.newKeySet<Int>()

    suspend fun start() {
        val info = session.open()
        identity = CameraIdentity(info.manufacturer.ifBlank { "Sony" }, info.model, info.deviceVersion, info.serialNumber)
        movieTracker = MovieStateTracker(cameraKey = "${info.model}#${info.serialNumber}")
        bodyModes = ShootingModes.of(info.model)?.tags.orEmpty().filter { ModeKind.of(it) != ModeKind.RECALL }
        if (!info.supports(PtpOp.SonySdioConnect)) {
            throw UnsupportedByCameraException("The camera is not in PC Remote mode.")
        }
        connectRemote()
        applySaving(connecting = true)
        updateCapabilities()
        ScaiLog.i(TAG, "Capabilities: ${_capabilities.value.sorted().joinToString()}")
        jobs += scope.launch(Dispatchers.IO) { pollLoop() }
        jobs += scope.launch(Dispatchers.IO) { eventLoop() }
        jobs += scope.launch(Dispatchers.IO) { drainLoop() }
    }

    /**
     * Sony's remote control has two protocol levels, and a camera speaks the one it is asked for. In 3.00, which Sony
     * describes as "for 2020 models or later", such a body reports about ten times as many settings and takes ISO, shutter
     * speed and aperture as values; asked for 2.00, it hides nearly all of that. Older bodies answer the question for 3.00
     * with 2.00 (libgphoto2, ptp.c: ptp_sony_get_vendorpropcodes). So SCAI asks for 3.00 and, should the camera then not
     * work as it should, starts again exactly as it did before it knew 3.00. See docs/PROTOCOL_LEVELS.md.
     */
    private suspend fun connectRemote() {
        val camera = "${identity.model}#${identity.serial}"
        if (newestProtocol() && camera !in onlyOlderProtocol) {
            val trouble = tryNewestProtocol()
            if (trouble == null) { lostInNewest.remove(camera); return }
            try {
                session.reopen()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                // The connection itself is gone. A cable that was pulled is no reason to speak another protocol, but a camera that hangs up each time is.
                if (lostInNewest.merge(camera, 1, Int::plus)!! >= LOST_IN_NEWEST_MAX) onlyOlderProtocol += camera
                throw trouble
            }
            ScaiLog.w(TAG, "Protocol 3.00 did not work with this camera (${trouble.message}). Connecting again with 2.00.")
            onlyOlderProtocol += camera
            levelNote = "after 3.00 did not work: ${trouble.message}"
        } else levelNote = if (newestProtocol()) "3.00 did not work with this camera before" else "as set in SCAI"
        handshake(SonyAccess.LEVEL_2)
        firstTable()
    }

    /** Connects with 3.00, or with what the camera makes of it. Returns why that is not usable, or null when all is well. */
    private suspend fun tryNewestProtocol(): Exception? {
        levelNote = "asked for 3.00"
        try {
            handshake(SonyAccess.LEVEL_3)
            firstTable()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            return e
        }
        val error = tableError
        return when {
            level < SonyAccess.LEVEL_3 -> null
            descs.isEmpty() -> PtpException("The camera sent no settings.")
            error != null && ESSENTIAL.any { it !in descs } -> PtpException(error)
            else -> null
        }
    }

    private suspend fun handshake(wanted: Int) = session.exclusive {
        sdio(1); sdio(2)
        vendor = vendorInfo(wanted)
        level = if (vendor.protocolVersion >= SonyAccess.LEVEL_3) SonyAccess.LEVEL_3 else SonyAccess.LEVEL_2
        ScaiLog.i(TAG, "SDIO protocol ${vendor.protocolVersion / 100.0} ($levelNote), ${vendor.propertyCodes.size} property codes, ${vendor.controlCodes.size} control codes")
        var ok = false
        for (attempt in 0 until 10) {
            val r = tx(PtpOp.SonySdioConnect, 3L, 0L, 0L, sink = ByteArraySink())
            if (r.ok) { ok = true; break }
            Thread.sleep(200)
        }
        if (!ok) throw PtpException("The camera did not finish switching to remote control.")
        readyAtNs = System.nanoTime()
        refreshDeviceInfo()
        Unit
    }

    /** What the camera offers in the [wanted] protocol. The list can still be empty right after the handshake began. */
    private fun PtpSession.vendorInfo(wanted: Int): SonyVendorInfo {
        if (wanted >= SonyAccess.LEVEL_3) for (i in 0 until 20) {
            val sink = ByteArraySink()
            if (!tx(PtpOp.SonyGetSdioExtDeviceInfo, wanted.toLong(), 1L, sink = sink).ok) { levelNote = "3.00 refused, asked for 2.00"; break }
            val info = SonyVendorInfo.parse(sink.bytes())
            if (info.propertyCodes.isNotEmpty()) return info
            Thread.sleep(50)
        }
        return SonyVendorInfo.parse(txData(PtpOp.SonyGetSdioExtDeviceInfo, SonyAccess.LEVEL_2.toLong()))
    }

    /** Properties become available shortly after the handshake. */
    private suspend fun firstTable() {
        for (i in 0 until 20) {
            refreshProperties()
            if (descs.isNotEmpty()) break
            delay(150)
        }
    }

    private fun PtpSession.sdio(phase: Long) {
        tx(PtpOp.SonySdioConnect, phase, 0L, 0L, sink = ByteArraySink())
    }

    private var reportedTable: Set<Int> = emptySet()

    /** Recomputed whenever the camera's property table changes (e.g. still ↔ movie mode). */
    private fun updateCapabilities() {
        val table = descs.keys
        if (table == reportedTable && report.capabilities.isNotEmpty()) return
        reportedTable = table
        report = SonyCapabilityDetector.detect(session.deviceInfo.operations, session.deviceInfo.properties, vendor, table)
        _capabilities.value = report.capabilities
    }

    /** Saving settings already handled. Each is sent once, as soon as the camera allows it: what is chosen on the camera later stays. */
    private val savingDone = java.util.Collections.synchronizedSet(HashSet<Int>())
    @Volatile private var smallCopyTold = false
    @Volatile private var cardOnlyTold = false
    @Volatile private var spotAreaTold = false

    override fun savingChanged() { savingDone.clear(); smallCopyTold = false; cardOnlyTold = false; requestRefresh(urgent = true) }

    /**
     * Makes the camera send the files the user chose in SCAI ([SonySaving]). A setting can be locked at first, as the still
     * settings are in movie mode, so this runs again after every read until each one has been handled. While [connecting],
     * the destination is asked for even if the camera calls it locked: without it no photo reaches the phone.
     */
    private suspend fun applySaving(connecting: Boolean = false) {
        val confirmed = HashSet<Int>()
        for (code in SonySaving.codes) {
            val d = descs[code] ?: continue
            val isDestination = code == SonyCode.StillImageSaveDestination
            if (!isDestination && descs[SonyCode.StillImageSaveDestination]?.current?.asLong != SonySaving.PHONE_AND_CARD) continue
            if (d.writable) { if (!savingDone.add(code)) continue } else if (!isDestination || !connecting) continue
            val now = d.current.asLong; val choices = d.choices.map { it.asLong }
            val want = when (code) {
                SonyCode.StillImageSaveDestination -> saveDestination().toLong().takeIf { it != now && (choices.isEmpty() || it in choices) }
                SonyCode.PcSaveImageSize -> wantedFiles()?.let { SonySaving.size(now, choices, it) }
                else -> wantedFiles()?.let { SonySaving.format(now, choices, it) }
            } ?: continue
            ScaiLog.i(TAG, "${SonyCode.name(code)}: ${SonyFormat.format(code, d.current)} → ${SonyFormat.format(code, PtpValue.Num(want, d.dataType))}, as set in SCAI")
            try { setRaw(code, PtpValue.Num(want, d.dataType), d.dataType) }
            catch (e: PtpException) { ScaiLog.w(TAG, "${SonyCode.name(code)} not applied", e); continue }
            // The camera may need a moment to show the new value. Only what it shows is reported.
            for (i in 1..4) {
                delay(80L * i)
                refreshProperties()
                if (descs[code]?.current?.asLong == want) { confirmed += code; break }
            }
        }
        if (SonyCode.PcSaveImageSize in confirmed) tell(ORIGINALS_NOW) else if (SonyCode.PcSaveImageFormat in confirmed) tell(TYPES_NOW)
    }

    /** A message that can come up while the connection is still being set up, before anybody listens. */
    private fun tell(text: String) {
        scope.launch { withTimeoutOrNull(5000) { _events.subscriptionCount.first { it > 0 } }; _events.tryEmit(SessionEvent.Message(text)) }
    }

    // ---------------------------------------------------------------- properties

    private suspend fun refreshProperties() {
        val started = System.nanoTime()
        try {
            readTable()
        } catch (e: Exception) {
            // The values on screen are the last ones read; say so instead of showing them as current.
            _status.update { it.copy(propertiesStale = true) }
            throw e
        }
        lastReadStartNs = started
        _status.update { it.copy(propertiesStale = false, propertiesReadAtMillis = System.currentTimeMillis()) }
        publishProperties()
    }

    /** Reads every setting and state of the camera. */
    private suspend fun readTable() {
        val (number, data) = session.exclusive { ++tableRequests to txData(PtpOp.SonyGetAllDevicePropData, timeoutMs = 5000) }
        useTable(number, data)
    }

    /** Two reads can finish in another order than they were sent; the older one must not bring old values back. */
    @Synchronized private fun useTable(number: Long, data: ByteArray) {
        if (number < tableInUse) return
        tableInUse = number
        if (data.contentEquals(tableBytes)) return
        val table = SonyPropParser.parse(data, level)
        if (table.error != null && table.error != tableError) ScaiLog.w(TAG, "Property table: ${table.error}")
        tableError = table.error
        tableBytes = data
        descs = table.entries
    }

    @Synchronized private fun publishList() {
        val table = descs
        if (table === published) return
        _properties.value = propList.build(table, level, bodyModes)
        published = table
    }

    private fun publishProperties() {
        publishList()
        if (vendor !== SonyVendorInfo.EMPTY || reportedTable.isNotEmpty()) updateCapabilities()

        val battery = descs[SonyCode.BatteryLevel]?.current?.asLong?.toInt()?.toByte()?.toInt()
        val focus = focusReported() ?: _status.value.focus.takeIf { it == FocusState.FOCUSING } ?: FocusState.IDLE
        _status.update { it.copy(batteryPercent = battery?.takeIf { b -> b in 0..100 }, focus = focus) }
        updateMovieState()
    }

    /** What the camera itself says about focus (0xD213); null when it says nothing. */
    private fun focusReported(): FocusState? = when (descs[SonyCode.FocusFound]?.current?.asLong) {
        2L, 6L -> FocusState.FOCUSED          // libgphoto2: focus locked / tracking focused
        3L, 7L -> FocusState.FAILED           // no focus / tracking no focus (low contrast)
        5L -> FocusState.FOCUSING             // tracking acquire
        else -> null
    }

    /** Recording state from the camera's own property (0xD21D), interpreted by [MovieStateTracker]. */
    private fun updateMovieState() {
        val value = descs[SonyCode.MovieRecordingState]?.current?.asLong
        val now = System.currentTimeMillis()
        val event = movieTracker.observe(value, now)
        _status.update { it.copy(recordingStateReported = value != null) }
        when (event) {
            MovieStateTracker.Event.CONFIRMED_START -> {
                _status.update { it.copy(recording = true, recordingConfirmed = true, recordingIssue = null, recordingSinceMillis = it.recordingSinceMillis ?: now) }
                ScaiLog.i(TAG, "Recording confirmed by the camera")
            }
            MovieStateTracker.Event.CONFIRMED_STOP -> {
                _status.update { it.copy(recording = false, recordingConfirmed = true, recordingIssue = null, recordingSinceMillis = null) }
                ScaiLog.i(TAG, "Recording stop confirmed by the camera")
            }
            MovieStateTracker.Event.CAMERA_STARTED -> {
                _status.update { it.copy(recording = true, recordingConfirmed = true, recordingIssue = null, recordingSinceMillis = now) }
                _events.tryEmit(SessionEvent.RecordingChanged(true))
                _events.tryEmit(SessionEvent.Message("Recording started on the camera"))
            }
            MovieStateTracker.Event.CAMERA_STOPPED -> {
                _status.update { it.copy(recording = false, recordingConfirmed = true, recordingIssue = null, recordingSinceMillis = null) }
                _events.tryEmit(SessionEvent.RecordingChanged(false))
                _events.tryEmit(SessionEvent.Message("Recording stopped on the camera. $MOVIE_TRANSFER_NOTE"))
            }
            MovieStateTracker.Event.NOT_CONFIRMED -> {
                val issue = "The camera did not confirm whether it is recording. Check the REC mark on its screen."
                // If the camera's state is known (learned mapping), show what it actually does.
                val actual = movieTracker.recordingNow
                _status.update { it.copy(recording = actual ?: it.recording, recordingConfirmed = actual != null, recordingIssue = issue,
                    recordingSinceMillis = if (actual == false) null else it.recordingSinceMillis) }
                ScaiLog.w(TAG, issue)
                _events.tryEmit(SessionEvent.Message(issue))
            }
            MovieStateTracker.Event.UNKNOWN_CHANGE -> if (!unknownChangeReported) {
                unknownChangeReported = true
                ScaiLog.w(TAG, "Movie recording state changed on the camera (0x%X); meaning learned after the first REC from SCAI".format(value ?: 0))
                _events.tryEmit(SessionEvent.Message("Recording was started or stopped on the camera. Use the record button in SCAI once so that SCAI can follow it from now on."))
            }
            null -> {
                // A known mapping (learned earlier this run, e.g. before a reconnection) tells the state at connect.
                val rec = movieTracker.recordingNow
                if (rec != null && rec != _status.value.recording && !_status.value.recordingConfirmed) {
                    _status.update { it.copy(recording = rec, recordingConfirmed = true, recordingSinceMillis = if (rec) it.recordingSinceMillis ?: now else null) }
                }
            }
        }
    }

    private fun codeOf(code: String): Int = code.removePrefix("0x").toInt(16)

    override suspend fun setProperty(id: PropId, code: String, key: String) {
        val c = codeOf(code)
        val d = descs[c] ?: throw UnsupportedByCameraException("The camera does not report this setting.")
        val value = SonyFormat.parseKey(key, d.dataType)
        settingsInFlight.incrementAndGet()
        try {
            if (SonyNotches.applies(c, level)) turnTo(c, value.asLong) else setRaw(c, value, d.dataType)
            if (c == SonyCode.PriorityMode && d.current.asLong == PRIORITY_CAMERA) priorityTaken = value.asLong == PRIORITY_APPLICATION
            delay(80)
            refreshProperties()
        } finally { settingsInFlight.decrementAndGet() }
    }

    /** The user let SCAI take over the settings that the dials on the camera decide; the camera gets them back at the end. */
    @Volatile private var priorityTaken = false

    private suspend fun setRaw(code: Int, value: PtpValue, type: Int) {
        // libgphoto2 sends the aperture with 32 bits in 3.00, though the camera describes it with 16. The other width is the second try.
        val types = if (code == SonyCode.FNumber && level >= SonyAccess.LEVEL_3) listOf(PtpType.UINT32, type) else listOf(type)
        var answer = PtpRc.OK
        for (t in types) {
            val payload = PtpWriter().value(value, t).toByteArray()
            val r = busyRetry { tx(PtpOp.SonySetControlDeviceA, code.toLong(), dataOut = payload) }
            if (r.ok) return
            answer = r.code
        }
        throw refusedChange(answer)
    }

    private fun refusedChange(code: Int) = PtpException("The camera refused the change (${PtpRc.name(code)}).", code)

    /**
     * Protocol 2.00 takes no value for ISO, shutter speed, aperture and exposure compensation, only turns ([SonyNotches]). So
     * SCAI turns and reads along until the value is there, or until the camera goes no further or skips it: it does not offer
     * every usual value in every mode. What it shows in the end is what the user sees.
     */
    private suspend fun turnTo(code: Int, target: Long) {
        for (i in 0 until SonyNotches.MAX_TURNS) {
            val d = descs[code] ?: return
            val now = d.current.asLong
            val distance = SonyNotches.distance(d, now, target)
            if (distance == 0) return
            val turns = if (i == 0 && SonyNotches.canJump(code)) distance.coerceIn(-127, 127) else distance.coerceIn(-1, 1)
            val answer = turn(code, turns)
            if (!answer.ok) {
                if (i > 0) throw refusedChange(answer.code)
                // A camera that knows no turning may take the value itself.
                return setRaw(code, PtpValue.Num(target, d.dataType), d.dataType)
            }
            val after = valueAfter(code, now, settles = turns !in -1..1) ?: return
            val left = SonyNotches.distance(d, after, target)
            if (turns in -1..1 && left != 0 && (left > 0) != (turns > 0)) return
        }
    }

    private suspend fun turn(code: Int, turns: Int): PtpResponse {
        val payload = PtpWriter().u8(turns and 0xFF).toByteArray()
        return busyRetry { tx(PtpOp.SonySetControlDeviceB, code.toLong(), dataOut = payload) }
    }

    /**
     * The value after a turn; older bodies need up to 0.7 s for it. After several turns at once ([settles]) the camera can pass
     * other values on the way, so it has to rest. Null when nothing moves.
     */
    private suspend fun valueAfter(code: Int, before: Long, settles: Boolean): Long? {
        val end = System.nanoTime() + TURN_TIMEOUT_MS * 1_000_000L
        var last = before
        while (System.nanoTime() < end) {
            delay(TURN_POLL_MS)
            readTable()
            val v = descs[code]?.current?.asLong ?: return null
            if (v != before && (!settles || v == last)) return v
            last = v
        }
        return last.takeIf { it != before }
    }

    /** Setting changes answered DeviceBusy and retried (diagnostics). */
    @Volatile var busyRetries = 0L; private set

    /**
     * Runs a setting change; when the camera answers DeviceBusy (still applying an earlier change),
     * retries at most [BUSY_RETRIES] times, [BUSY_RETRY_MS] × attempt apart. The session lock is
     * released between attempts, so live view keeps running. Any other answer is returned as is.
     */
    private suspend fun busyRetry(block: PtpSession.() -> PtpResponse): PtpResponse {
        var attempt = 0
        while (true) {
            val r = session.exclusive { block() }
            if (r.code != PtpRc.DeviceBusy || attempt >= BUSY_RETRIES) return r
            attempt++; busyRetries++
            delay(BUSY_RETRY_MS * attempt)
        }
    }

    /** Relative change for bodies that only accept +1/-1 steps (form = none). */
    override suspend fun stepProperty(id: PropId, code: String, delta: Int) {
        val c = codeOf(code)
        val steps = kotlin.math.abs(delta).coerceAtMost(30)
        settingsInFlight.incrementAndGet()
        try {
            repeat(steps) {
                val r = turn(c, if (delta > 0) 1 else -1)
                if (!r.ok) throw refusedChange(r.code)
                delay(60)
            }
            refreshProperties()
        } finally { settingsInFlight.decrementAndGet() }
    }

    private fun PtpSession.button(code: Int, value: Int, timeoutMs: Int = 10_000) {
        val held = code == SonyCode.ShutterButton || code == SonyCode.AutoFocusButton
        if (held && value == 2) buttonsDown += code
        val r = tx(PtpOp.SonySetControlDeviceB, code.toLong(), dataOut = PtpWriter().u16(value).toByteArray(), timeoutMs = timeoutMs)
        if (!r.ok) throw PtpException("The camera refused the request (${PtpRc.name(r.code)}).", r.code)
        if (held && value == 1) buttonsDown -= code
    }

    /**
     * Presses and releases one focus-magnifier key, as libgphoto2 does (SetControlDeviceB, u16
     * 2 then 1). The camera decides what happens (magnification steps, area movement); the result
     * is visible in its live view and in the magnifier status properties it reports. Arrow keys
     * are only sent when the camera lists them. Bodies without these keys get a value ([SonyMagnifier]).
     */
    override suspend fun focusMagnifier(action: MagnifierAction) {
        if (Capability.FOCUS_MAGNIFY !in _capabilities.value) throw UnsupportedByCameraException("The camera does not offer this on the current connection.")
        if (!SonyCapabilityDetector.magnifierKeys(session.deviceInfo.operations, vendor.allCodes + session.deviceInfo.properties)) return magnifierValue(action)
        val code = when (action) {
            MagnifierAction.STEP -> SonyCode.FocusMagnifier
            MagnifierAction.EXIT -> SonyCode.FocusMagnifierCancel
            MagnifierAction.UP -> SonyCode.RemoteKeyUp
            MagnifierAction.DOWN -> SonyCode.RemoteKeyDown
            MagnifierAction.LEFT -> SonyCode.RemoteKeyLeft
            MagnifierAction.RIGHT -> SonyCode.RemoteKeyRight
        }
        if (code !in vendor.allCodes && code !in session.deviceInfo.properties) throw UnsupportedByCameraException("The camera does not offer this on the current connection.")
        settingsInFlight.incrementAndGet()
        try {
            val r = busyRetry {
                val press = tx(PtpOp.SonySetControlDeviceB, code.toLong(), dataOut = PtpWriter().u16(2).toByteArray())
                if (!press.ok) press
                else tx(PtpOp.SonySetControlDeviceB, code.toLong(), dataOut = PtpWriter().u16(1).toByteArray())
            }
            if (!r.ok) throw refusedChange(r.code)
        } finally { settingsInFlight.decrementAndGet() }
        requestRefresh(urgent = true)
    }

    private suspend fun magnifierValue(action: MagnifierAction) {
        val d = descs[SonyCode.FocusMagnifierSetting] ?: throw UnsupportedByCameraException("The camera does not offer this on the current connection.")
        val target = SonyMagnifier.target(d.current.asLong, d.choices.map { it.asLong }, action) ?: return
        settingsInFlight.incrementAndGet()
        try {
            setRaw(SonyCode.FocusMagnifierSetting, PtpValue.Num(target, PtpType.UINT64), PtpType.UINT64)
            delay(80)
            refreshProperties()
        } finally { settingsInFlight.decrementAndGet() }
    }

    // ---------------------------------------------------------------- shooting

    override suspend fun halfPress(pressed: Boolean) {
        session.exclusive { button(SonyCode.AutoFocusButton, if (pressed) 2 else 1) }
        if (pressed) _status.update { it.copy(focus = FocusState.FOCUSING) }
        requestRefresh(urgent = true)
    }

    /** Best-effort release of shutter and AF, so a failed or cancelled command never leaves the shutter pressed. */
    private suspend fun releaseButtons(timeoutMs: Int = 10_000) = withContext(NonCancellable) {
        runCatching {
            session.exclusive {
                runCatching { button(SonyCode.ShutterButton, 1, timeoutMs) }
                runCatching { button(SonyCode.AutoFocusButton, 1, timeoutMs) }
            }
        }.onFailure { ScaiLog.w(TAG, "Could not release the shutter buttons", it) }
        Unit
    }

    /**
     * Keeps the shutter pressed until the camera has focused, as a finger does: with focus priority a camera takes no photo
     * when the button comes up earlier. libgphoto2 waits for the same sign (0xD213). A photo that arrives ends the wait too,
     * for cameras that report nothing; [waiting] photos were already in the camera's buffer before the press.
     * Returns false when the camera found no focus.
     */
    private suspend fun holdUntilFocused(plan: DrivePlan, waiting: Int): Boolean {
        val pressed = System.nanoTime()
        // While the camera shoots continuously, or in a way SCAI does not know, every moment longer can mean another photo.
        val longestMs = if (plan.kind == DrivePlan.Kind.CONTINUOUS || plan.kind == DrivePlan.Kind.UNKNOWN) FOCUS_HOLD_SHORT_MS else FOCUS_HOLD_MS
        var before = waiting
        delay(SHUTTER_HOLD_MS)
        while (descs[SonyCode.FocusMode]?.current?.asLong != MANUAL_FOCUS) {
            val inBuffer = pendingObjects()
            if (inBuffer > before) return true
            before = inBuffer
            val focus = focusReported()
            if (focus != null) _status.update { it.copy(focus = focus) }
            if (focus == FocusState.FOCUSED) return true
            val heldMs = (System.nanoTime() - pressed) / 1_000_000L
            // "No focus" right after the press can still be the answer to an earlier try; while tracking, the camera goes on looking.
            val gaveUp = descs[SonyCode.FocusFound]?.current?.asLong == NO_FOCUS && heldMs >= FOCUS_FAILED_AFTER_MS
            if (gaveUp || heldMs >= longestMs) return focus != FocusState.FAILED
            objectSignalOrDelay(40)
        }
        return true
    }

    /** The camera keeps its photos on the memory card: none arrives here. */
    private fun cardOnly() = descs[SonyCode.StillImageSaveDestination]?.current?.asLong == SonySaving.CARD_ONLY

    /** What one press does in the camera's current drive mode (only the camera's own value is used). */
    internal fun drivePlan(): DrivePlan = SonyDrive.plan(descs[SonyCode.DriveMode]?.current?.asLong)

    private fun exposureMs(): Long? = SonyDrive.exposureMs(descs[SonyCode.ShutterSpeed]?.current?.asLong)
    private fun quietMs(): Long = SonyDrive.quietMs(exposureMs())

    /**
     * Many bodies do not react to the shutter in the first three seconds after the handshake; libgphoto2 found that 2.5 s are
     * not enough (library.c, camera_sony_capture). Later nothing is left to wait for.
     */
    private suspend fun untilShutterReady() {
        val left = shutterReadyMs - (System.nanoTime() - readyAtNs) / 1_000_000L
        if (left > 0) delay(left)
    }

    override suspend fun capture() {
        captureInProgress = true
        try {
            untilShutterReady()
            val plan = drivePlan()
            val waiting = objectsInMemory()
            var focused = true
            try {
                session.exclusive {
                    button(SonyCode.AutoFocusButton, 2)
                    button(SonyCode.ShutterButton, 2)
                }
                if (!plan.holdShutter) {
                    focused = holdUntilFocused(plan, waiting)
                    session.exclusive {
                        button(SonyCode.ShutterButton, 1)
                        button(SonyCode.AutoFocusButton, 1)
                    }
                }
            } catch (e: Exception) {
                releaseButtons(); throw e
            }
            _events.tryEmit(SessionEvent.ShutterReleased)
            if (plan.holdShutter) holdUntilSetComplete(plan.frames)
            if (cardOnly()) {
                if (focused && !cardOnlyTold) { cardOnlyTold = true; _events.tryEmit(SessionEvent.Message(CARD_ONLY)) }
                return
            }
            // Long exposures can take a while; wait for the first object then drain everything.
            // Without focus the camera may have taken none (its focus priority decides), so the answer comes sooner.
            val timer = plan.kind == DrivePlan.Kind.SELF_TIMER || plan.kind == DrivePlan.Kind.SELF_TIMER_MULTI
            // Most cameras take no photo in a video mode, and some start recording with the shutter (REC w/ Shutter).
            val video = ModeKind.current(_properties.value)?.rolls == true
            val waitMs = if (video) VIDEO_MODE_WAIT_MS else if (focused || timer) CAPTURE_TIMEOUT_MS else minOf(CAPTURE_TIMEOUT_MS, 2 * (exposureMs() ?: 0L) + NO_FOCUS_WAIT_MS)
            val first = withTimeoutOrNull(waitMs) {
                while (isActive) {
                    if (pendingObjects() > 0) return@withTimeoutOrNull true
                    objectSignalOrDelay(120)
                }
                false
            } ?: false
            if (!first && !(video && _status.value.recording)) {
                _events.tryEmit(SessionEvent.Message(if (video) "The camera took no photo in this video mode. Choose a photo mode first."
                    else if (focused) "No photo arrived from the camera. In Settings, check where the camera saves files, then check the memory card."
                    else "The camera could not focus and sent no photo. Choose another focus point, or set the focus mode to MF."))
            }
            // Multi-frame drive modes (multi self-timer, WB/DRO bracket) deliver several images.
            drain(TransferOrigin.REMOTE_CAPTURE, expectFrames = plan.frames, quietMs = if (plan.frames > 1) quietMs() else 250)
        } finally {
            captureInProgress = false
        }
    }

    /**
     * Continuous exposure bracket: the camera completes the set only while the shutter is held.
     * Holds until at least [frames] images are waiting and no new image arrived for [quietMs]
     * (RAW+JPEG gives two per frame, so the count alone is not enough), then releases. Holding a
     * little longer than needed is harmless: the camera stops after the set.
     */
    private suspend fun holdUntilSetComplete(frames: Int) {
        try {
            val quiet = quietMs()
            // Photos that stay on the card do not arrive here, so the set gets the time it is likely to need.
            if (cardOnly()) { delay((frames * ((exposureMs() ?: 0L) + 500L) + quiet).coerceAtMost(BRACKET_HOLD_MAX_MS)); return }
            val t0 = System.currentTimeMillis()
            var last = 0; var lastChange = t0
            while (System.currentTimeMillis() - t0 < BRACKET_HOLD_MAX_MS) {
                val n = pendingObjects()
                val now = System.currentTimeMillis()
                if (n != last) { last = n; lastChange = now }
                val idle = now - lastChange
                if (n >= frames && idle >= quiet) break
                if (n > 0 && idle >= 4 * quiet) break // the camera stopped early (e.g. buffer full)
                if (n == 0 && now - t0 >= CAPTURE_TIMEOUT_MS) break
                objectSignalOrDelay(150)
            }
        } finally {
            releaseButtons()
        }
    }

    override suspend fun startContinuous() {
        captureInProgress = true
        try {
            untilShutterReady()
            session.exclusive {
                button(SonyCode.AutoFocusButton, 2)
                button(SonyCode.ShutterButton, 2)
            }
        } catch (e: Exception) {
            // Without this the poll/auto-transfer loops stayed paused for the rest of the session.
            releaseButtons()
            captureInProgress = false
            throw e
        }
        _events.tryEmit(SessionEvent.ShutterReleased)
    }

    override suspend fun stopContinuous() {
        try {
            try {
                session.exclusive {
                    button(SonyCode.ShutterButton, 1)
                    button(SonyCode.AutoFocusButton, 1)
                }
            } catch (e: Exception) {
                releaseButtons(); throw e
            }
            delay(300)
            // The camera keeps writing its buffer after the shutter is released.
            drain(TransferOrigin.REMOTE_CAPTURE, expectFrames = 1, quietMs = quietMs())
        } finally {
            captureInProgress = false
        }
    }

    private suspend fun objectSignalOrDelay(ms: Long) {
        withTimeoutOrNull(ms) { objectSignal.receive() }
    }

    private suspend fun pendingObjects(): Int {
        readTable()
        return objectsInMemory()
    }

    /** Photos waiting in the camera's transfer buffer, as of the last read. */
    private fun objectsInMemory(): Int {
        val v = descs[SonyCode.ObjectInMemory]?.current?.asLong ?: 0L
        return if (v > 0x8000L) (v - 0x8000L).toInt() else 0
    }

    /**
     * Downloads every object waiting in the camera's transfer buffer. When the buffer is empty it
     * waits up to [quietMs] for more (RAW+JPEG's second object, the next frame of a multi-frame
     * drive mode) until at least [expectFrames] objects were downloaded, then 250 ms.
     */
    private suspend fun drain(origin: TransferOrigin, expectFrames: Int = 1, quietMs: Long = 250) = drainMutex.withLock {
        var guard = 0
        var downloaded = 0
        while (guard++ < MAX_DRAIN_OBJECTS && !closed) {
            if (pendingObjects() <= 0) {
                val wait = if (downloaded < expectFrames) quietMs else 250L
                val end = System.currentTimeMillis() + wait
                var more = false
                while (!more && System.currentTimeMillis() < end) { delay(minOf(250L, wait)); more = pendingObjects() > 0 }
                if (!more) break
            }
            downloadInMemoryObject(origin)
            downloaded++
        }
        publishProperties()
    }

    private suspend fun downloadInMemoryObject(origin: TransferOrigin) {
        session.exclusive {
            val info = objectInfo(IN_MEMORY_HANDLE)
            val name = info.filename.ifBlank { "SCAI_%d.JPG".format(System.currentTimeMillis()) }
            val destination = descs[SonyCode.StillImageSaveDestination]?.current?.asLong
            // With save destination "PC only" (0x0001) the camera keeps no copy on its card.
            val onlyCopy = destination == SAVE_PHONE_ONLY
            // Read just before this download, so a choice made on the camera body meanwhile counts too.
            val small = MediaKind.fromName(name) == MediaKind.PHOTO && wantedFiles()?.original == true &&
                SonySaving.sendsSmallCopies(destination, descs[SonyCode.PcSaveImageSize]?.current?.asLong)
            if (small && !smallCopyTold) { smallCopyTold = true; _events.tryEmit(SessionEvent.Message(SMALL_COPIES)) }
            val size = info.compressedSize.takeIf { it != PtpObjectInfo.SIZE_4GB_OR_MORE } ?: 0L // here that value can only mean "not known"
            val handle = receiver.open(
                IncomingFile(name, size, MediaKind.fromName(name), origin, identity,
                    "ptp:$IN_MEMORY_HANDLE:$name:${info.captureDate}", reducedPostview = small, onlyCopy = onlyCopy, connection = kind)
            )
            val out = if (handle.keep) handle.output else NullOutput
            val sink = StreamSink(out, onProgress = { w, t -> handle.progress(w, if (t > 0) t else size) })
            try {
                getObject(IN_MEMORY_HANDLE, sink, timeoutMs = 60_000)
                handle.complete(sink.written)
            } catch (e: Exception) {
                handle.fail(ErrorMapper.map(e, fallback = ErrorMapper.FILE).message)
                throw e
            }
        }
    }

    /**
     * Movie REC via MovieRecButtonHold (0xD2C8): 2 = on, 1 = off, as libgphoto2 does. Whether the
     * camera actually started is confirmed from its recording-state property when reported.
     */
    override suspend fun startRecording() {
        // Fresh baseline: the confirmation compares against the value right before the command.
        if (descs.containsKey(SonyCode.MovieRecordingState)) runCatching { refreshProperties() }
        movieTracker.commandSent(true, System.currentTimeMillis())
        session.exclusive { button(SonyCode.MovieButton, 2) }
        _status.update { it.copy(recording = true, recordingConfirmed = false, recordingIssue = null, recordingSinceMillis = System.currentTimeMillis()) }
        _events.tryEmit(SessionEvent.RecordingChanged(true))
        requestRefresh(urgent = true)
    }

    override suspend fun stopRecording() {
        // Fresh baseline: the confirmation compares against the value right before the command.
        if (descs.containsKey(SonyCode.MovieRecordingState)) runCatching { refreshProperties() }
        movieTracker.commandSent(false, System.currentTimeMillis())
        session.exclusive { button(SonyCode.MovieButton, 1) }
        _status.update { it.copy(recording = false, recordingConfirmed = false, recordingIssue = null, recordingSinceMillis = null) }
        _events.tryEmit(SessionEvent.RecordingChanged(false))
        _events.tryEmit(SessionEvent.Message(MOVIE_TRANSFER_NOTE))
        requestRefresh(urgent = true)
    }

    override suspend fun touchFocus(x: Float, y: Float) {
        val px = (x.coerceIn(0f, 1f) * 639).toLong()
        val py = (y.coerceIn(0f, 1f) * 479).toLong()
        val packed = (px shl 16) or py
        val payload = PtpWriter().u32(packed).toByteArray()
        // The camera needs a focus area that can stand somewhere (libgphoto2: "one of the Spot Focus modes").
        val area = descs[SonyCode.FocusArea]?.current?.asLong
        if (area != null && area in WHOLE_FRAME_AREAS && !spotAreaTold) { spotAreaTold = true; _events.tryEmit(SessionEvent.Message(SPOT_AREA)) }
        session.exclusive {
            // As a control, the way libgphoto2 sends it (_put_Sony_SpotFocusArea). As a setting it is the second try.
            val r = tx(PtpOp.SonySetControlDeviceB, SonyCode.AfAreaPosition.toLong(), dataOut = payload)
            if (!r.ok) {
                val r2 = tx(PtpOp.SonySetControlDeviceA, SonyCode.AfAreaPosition.toLong(), dataOut = payload)
                if (!r2.ok) throw PtpException("The camera refused the focus point (${PtpRc.name(r2.code)}).", r2.code)
            }
            button(SonyCode.AutoFocusButton, 2)
        }
        _status.update { it.copy(focus = FocusState.FOCUSING) }
        try {
            withTimeoutOrNull(1500) {
                while (true) {
                    refreshProperties()
                    if (_status.value.focus == FocusState.FOCUSED || _status.value.focus == FocusState.FAILED) break
                    delay(120)
                }
            }
        } catch (e: Exception) {
            releaseButtons(); throw e
        }
        session.exclusive { button(SonyCode.AutoFocusButton, 1) }
    }

    override suspend fun driveFocus(step: Int) {
        val s = step.coerceIn(-7, 7)
        if (s == 0) return
        session.exclusive {
            val r = tx(PtpOp.SonySetControlDeviceB, SonyCode.FocusNearFar.toLong(), dataOut = PtpWriter().u16(s and 0xFFFF).toByteArray())
            if (!r.ok) throw PtpException("The camera refused to move the focus (${PtpRc.name(r.code)}).", r.code)
        }
    }

    // ---------------------------------------------------------------- live view

    /** Live-view loop measurements (diagnostics only). */
    val liveViewMetrics = LiveViewMetrics()

    /**
     * PTP live view: one GetObject(0xFFFFC002) per frame, paced by [PtpPullScheduler] from the
     * classified reply (new frame, duplicate, no JPEG, busy, other code, transport failure).
     * The camera decides the frame rate; SCAI only decides when to ask again.
     */
    override fun liveView(): Flow<LiveFrame> = flow {
        var frames = 0
        var windowStart = System.nanoTime()
        val scheduler = PtpPullScheduler()
        var lastFingerprint = 0L
        var lastEmitNs = 0L
        var lastRequestNs = 0L
        // Receive buffers are reused across frames; the pipeline releases each after decoding it.
        val pool = FrameBufferPool()
        liveViewMetrics.reset()
        liveViewMetrics.attachPool(pool)
        liveStreams.incrementAndGet()
        try { while (coroutineContext.isActive && !closed) {
            // Minimum spacing between request starts (≤ 200 requests/s), measured separately from retries.
            if (lastRequestNs != 0L) {
                val early = PtpPullScheduler.MIN_INTERVAL_NS - (System.nanoTime() - lastRequestNs)
                if (early > 0) {
                    val w0 = System.nanoTime()
                    delay((early + 999_999) / 1_000_000)
                    liveViewMetrics.pacingWait((System.nanoTime() - w0) / 1000)
                }
            }
            val sink = pool.acquire()
            // Ownership: this loop releases the lease unless it handed the frame on with emit().
            var handedOn = false
            var wait = 0L
            try {
            val asked = System.nanoTime()
            lastRequestNs = asked
            var locked = 0L
            val r = runCatching {
                session.exclusive {
                    locked = System.nanoTime()
                    tx(PtpOp.GetObject, LIVE_VIEW_HANDLE, sink = sink, timeoutMs = 3000)
                }
            }
            r.exceptionOrNull()?.let { if (it is CancellationException) throw it }
            val done = System.nanoTime()
            if (locked == 0L) locked = done
            liveViewMetrics.request((locked - asked) / 1000, (done - locked) / 1000)
            val resp = r.getOrNull()
            var bytes: ByteArray? = null
            var range: IntRange? = null
            var fingerprint = 0L
            val cls = when {
                resp == null -> { liveViewMetrics.exception(); ReplyClass.HARD }
                !resp.ok -> { liveViewMetrics.notOk(resp.code); ReplyClass.ofCode(resp.code) }
                else -> {
                    val b = sink.bytes; bytes = b
                    range = JpegLocator.locate(b, sink.length)
                    val rg = range
                    if (rg == null) { liveViewMetrics.noJpeg(sink.length); ReplyClass.NO_JPEG }
                    else {
                        fingerprint = FrameFingerprint.of(b, rg.first, rg.last - rg.first + 1)
                        if (fingerprint == lastFingerprint) ReplyClass.FRAME_DUP else ReplyClass.FRAME_NEW
                    }
                }
            }
            val now = System.nanoTime()
            wait = scheduler.onReply(cls, now, lockWaitNs = locked - asked)
            liveViewMetrics.reply(cls, scheduler.tcamMs)
            when (cls) {
                ReplyClass.FRAME_NEW -> {
                    val b = bytes!!; val rg = range!!
                    lastFingerprint = fingerprint
                    liveViewMetrics.frame(b, sink.length, rg.first, rg.last - rg.first + 1)
                    handedOn = true
                    emit(LiveFrame(b, rg.first, rg.last - rg.first + 1, now, onRelease = sink::release))
                    lastEmitNs = now
                    frames++
                    if (now - windowStart > 1_000_000_000L) {
                        val fps = frames * 1e9f / (now - windowStart)
                        _status.update { it.copy(liveViewFps = fps) }
                        frames = 0; windowStart = now
                    }
                }
                // A static picture must not look like a stall: re-show the same frame now and then.
                ReplyClass.FRAME_DUP -> if (now - lastEmitNs > PtpPullScheduler.DUP_KEEPALIVE_NS) {
                    val b = bytes!!; val rg = range!!
                    handedOn = true
                    emit(LiveFrame(b, rg.first, rg.last - rg.first + 1, now, onRelease = sink::release))
                    lastEmitNs = now
                }
                ReplyClass.HARD -> if (!session.transport.isOpen || scheduler.consecutiveHard >= PtpPullScheduler.MAX_HARD) {
                    throw r.exceptionOrNull() ?: PtpException("Live view: session not open", resp?.code ?: 0)
                }
                else -> {}
            }
            } finally { if (!handedOn) sink.release() }
            if (wait > 0) {
                val w0 = System.nanoTime()
                delay(wait)
                liveViewMetrics.retryWait((System.nanoTime() - w0) / 1000)
            }
        } } finally { liveStreams.decrementAndGet() }
    }.flowOn(Dispatchers.IO)

    // ---------------------------------------------------------------- background loops

    /**
     * Property refresh: on a property-changed event, after a user action, or on a backup timer.
     * While live view runs, event-driven refreshes are coalesced to at most one per
     * max([LIVE_MIN_REFRESH_GAP_MS], 3 × the last table-read time), so full 0x9209 reads hold the
     * session for at most about a quarter of the time, and the backup poll slows to
     * [LIVE_BACKUP_POLL_MS] (decision D3 default). User actions are never delayed by coalescing.
     */
    private suspend fun pollLoop() {
        var errors = 0
        var lastRefreshEndNs = 0L
        var lastReadMs = 0L
        while (scope.isActive && !closed) {
            val interval = if (liveStreams.get() > 0) maxOf(pollIntervalMs(), LIVE_BACKUP_POLL_MS) else pollIntervalMs()
            val signalled = withTimeoutOrNull(interval) { refreshSignal.receive() } != null
            if (closed) break
            if (liveStreams.get() > 0 && !urgentRefresh.getAndSet(false) && lastRefreshEndNs != 0L) {
                val gapMs = maxOf(LIVE_MIN_REFRESH_GAP_MS, 3 * lastReadMs)
                val sinceMs = (System.nanoTime() - lastRefreshEndNs) / 1_000_000L
                if (sinceMs < gapMs) {
                    // Wait out the gap, but let a user action cut it short.
                    val until = System.nanoTime() + (gapMs - sinceMs) * 1_000_000L
                    while (System.nanoTime() < until && !urgentRefresh.get() && !closed) delay(minOf(20L, (until - System.nanoTime()) / 1_000_000L + 1))
                    urgentRefresh.set(false)
                    liveViewMetrics.propertyRefreshDeferred()
                }
            } else urgentRefresh.set(false)
            if (closed) break
            // A camera event (e.g. the one that follows SCAI's own setting change) needs no extra read
            // when a read that started after the event has completed meanwhile: that read saw the change.
            if (signalled) {
                // SCAI's own change is being applied: its read-back follows within ~0.1–0.3 s.
                var waited = 0
                while (settingsInFlight.get() > 0 && waited < 1000 && !closed) { delay(10); waited += 10 }
            }
            if (signalled && lastReadStartNs > refreshRequestedNs) {
                liveViewMetrics.propertyRefreshDeferred()
                continue
            }
            try {
                if (!captureInProgress) {
                    val t0 = System.nanoTime()
                    refreshProperties()
                    lastRefreshEndNs = System.nanoTime()
                    lastReadMs = (lastRefreshEndNs - t0) / 1_000_000L
                    if (liveStreams.get() > 0) liveViewMetrics.propertyRead((lastRefreshEndNs - t0) / 1000)
                    val pending = (descs[SonyCode.ObjectInMemory]?.current?.asLong ?: 0L)
                    if (pending > 0x8000L) objectSignal.trySend(Unit) else applySaving()
                }
                errors = 0
            } catch (e: Exception) {
                errors++
                ScaiLog.w(TAG, "Property poll failed (${errors}/4)", e)
                if (errors >= 4 || !session.transport.isOpen) {
                    fail("Lost contact with the camera")
                    break
                }
            }
        }
    }

    /**
     * Drains photos taken with the camera's own shutter button while tethered. A download that
     * keeps failing is retried with a growing pause (instead of every poll, which created a new
     * failed transfer every 0.7 s), and the user is told once.
     */
    private suspend fun drainLoop() {
        var failures = 0
        while (scope.isActive && !closed) {
            objectSignal.receive()
            if (captureInProgress) continue
            runCatching { drain(TransferOrigin.AUTO_IMPORT) }
                .onSuccess { failures = 0 }
                .onFailure {
                    failures++
                    ScaiLog.w(TAG, "Auto drain failed ($failures)", it)
                    if (failures == DRAIN_FAILURES_BEFORE_BACKOFF) {
                        _events.tryEmit(SessionEvent.Message("A photo has not arrived yet. It waits in the camera while SCAI keeps trying."))
                    }
                    if (failures >= DRAIN_FAILURES_BEFORE_BACKOFF) {
                        delay(minOf(5_000L shl minOf(failures - DRAIN_FAILURES_BEFORE_BACKOFF, 6), 300_000L))
                    }
                }
        }
    }

    private suspend fun eventLoop() {
        while (scope.isActive && !closed) {
            val ev = runCatching { session.transport.pollEvent(250) }.getOrNull()
            if (ev == null) { if (!session.transport.isOpen) break; delay(10); continue }
            when (ev.code) {
                PtpEvent.SonyObjectAdded, PtpEvent.ObjectAdded -> objectSignal.trySend(Unit)
                PtpEvent.SonyPropertyChanged, PtpEvent.DevicePropChanged -> requestRefresh(urgent = false)
            }
        }
    }

    private fun fail(reason: String) {
        if (closed) return
        ScaiLog.w(TAG, "Session failed: $reason")
        _status.update { it.copy(lastError = reason) }
        _events.tryEmit(SessionEvent.Disconnected(reason))
    }

    override suspend fun close() {
        closed = true
        jobs.forEach { it.cancel() }
        // Never leave the camera with its shutter pressed, for example when the user disconnects during a burst.
        if (buttonsDown.isNotEmpty() && session.transport.isOpen) releaseButtons(timeoutMs = 1000)
        if (priorityTaken && session.transport.isOpen) runCatching {
            val back = PtpWriter().u8(PRIORITY_CAMERA.toInt()).toByteArray()
            session.exclusive { tx(PtpOp.SonySetControlDeviceA, SonyCode.PriorityMode.toLong(), dataOut = back, timeoutMs = 1000) }
        }
        session.close()
    }

    override val linkInfo: String? get() = session.transport.linkInfo
    override val protocolLevel: Int? get() = vendor.protocolVersion.takeIf { it > 0 }
    override val linkSpeed: app.scai.core.ptp.LinkSpeed get() = session.transport.linkSpeed

    override fun liveViewSummary(): String? = liveViewMetrics.summary()

    override fun liveViewCounters(): app.scai.core.live.LiveViewCounters? = liveViewMetrics.counters()

    override fun diagnostics(): String = buildString {
        fun hx(v: Int) = "0x%04X".format(v)
        fun hexList(codes: Collection<Int>) = codes.sorted().joinToString(" ") { hx(it) }
        val t = session.transport
        appendLine("Transport: ${t.description}")
        t.linkInfo?.let { appendLine("Link: $it") }
        appendLine("Setting changes: DeviceBusy retries $busyRetries; property reads stale ${_status.value.propertiesStale}")
        val di = runCatching { session.deviceInfo }.getOrNull()
        if (di != null) {
            appendLine("DeviceInfo: PTP ${di.standardVersion / 100.0} · vendor ext 0x%08X v%d \"%s\" · functional mode %d"
                .format(di.vendorExtensionId, di.vendorExtensionVersion, di.vendorExtensionDesc, di.functionalMode))
            appendLine("  model ${di.model} · firmware ${di.deviceVersion}")
            appendLine("  operations (${di.operations.size}): ${hexList(di.operations)}")
            appendLine("  events (${di.events.size}): ${hexList(di.events)}")
            appendLine("  device properties (${di.properties.size}): ${hexList(di.properties)}")
            appendLine("  capture formats: ${hexList(di.captureFormats)} · image formats: ${hexList(di.imageFormats)}")
        }
        appendLine("Sony SDIO: protocol ${vendor.protocolVersion / 100.0} ($levelNote) · ${vendor.propertyCodes.size} property codes · controls: ${hexList(vendor.controlCodes)}")
        val table = descs
        appendLine("Property table: ${table.size} entries${tableError?.let { ", $it" } ?: ""}")
        for (code in listOf(SonyCode.LiveViewStatus, SonyCode.LiveViewImageQuality, SonyCode.ObjectInMemory, SonyCode.StillImageSaveDestination))
            if (code !in table) appendLine("  ${hx(code)} ${SonyCode.name(code)}: not reported")
        // The whole table as sent: only this shows what the values of a certain camera mean.
        appendLine("  code type access/enabled current [can be set now] {all values} or min..max/step")
        for (d in table.values) appendLine("  " + SonyTableText.line(d))
        appendLine("Live-view loop (GetObject 0x%08X):".format(LIVE_VIEW_HANDLE))
        append(liveViewMetrics.report())
    }

    private object NullOutput : java.io.OutputStream() {
        override fun write(b: Int) {}
        override fun write(b: ByteArray, off: Int, len: Int) {}
    }

    companion object {
        private const val TAG = "SonyPtpCamera"
        const val IN_MEMORY_HANDLE = 0xFFFFC001L
        const val LIVE_VIEW_HANDLE = 0xFFFFC002L
        const val SAVE_PHONE_ONLY = 0x0001L
        const val POLL_FOREGROUND_MS = 700L
        const val POLL_BACKGROUND_MS = 2500L
        /** Backup property poll while live view runs (events drive refreshes in between). [EST] */
        const val LIVE_BACKUP_POLL_MS = 2000L
        /** DeviceBusy retries for a setting change (bounded: at most 0.6 s of waiting) [EST]. */
        const val BUSY_RETRIES = 3
        const val BUSY_RETRY_MS = 100L
        /** Minimum gap between event-driven property refreshes while live view runs. [EST] */
        const val LIVE_MIN_REFRESH_GAP_MS = 300L
        /** Cameras (model and serial number) that did not work in protocol 3.00 since SCAI was started. */
        internal val onlyOlderProtocol: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
        /** How often in a row the connection was lost while SCAI began with 3.00, per camera. */
        internal val lostInNewest = java.util.concurrent.ConcurrentHashMap<String, Int>()
        private const val LOST_IN_NEWEST_MAX = 2
        /** Without these SCAI cannot do its work: a table that breaks off before them is not usable. */
        private val ESSENTIAL = listOf(SonyCode.Iso, SonyCode.ShutterSpeed, SonyCode.ObjectInMemory)
        /** From the handshake until the shutter works. Zero in tests that do not look at it. */
        @Volatile internal var shutterReadyMs = 3_000L
        private const val TURN_TIMEOUT_MS = 3_000L
        private const val TURN_POLL_MS = 100L
        private const val PRIORITY_CAMERA = 0L
        private const val PRIORITY_APPLICATION = 1L
        /** Wide, Zone and Center Fix: areas without a place of their own. */
        private val WHOLE_FRAME_AREAS = setOf(1L, 2L, 3L)
        private const val CAPTURE_TIMEOUT_MS = 35_000L
        private const val SHUTTER_HOLD_MS = 60L
        private const val FOCUS_HOLD_MS = 2_000L
        private const val FOCUS_HOLD_SHORT_MS = 1_000L
        private const val FOCUS_FAILED_AFTER_MS = 250L
        private const val NO_FOCUS_WAIT_MS = 5_000L
        /** In a video mode a photo is either there soon or not at all. */
        private const val VIDEO_MODE_WAIT_MS = 8_000L
        private const val MANUAL_FOCUS = 1L
        private const val NO_FOCUS = 3L
        private const val BRACKET_HOLD_MAX_MS = 90_000L
        private const val MAX_DRAIN_OBJECTS = 256
        private const val DRAIN_FAILURES_BEFORE_BACKOFF = 3
        const val CARD_ONLY = "Photos stay on the camera's memory card. To receive them on the phone, set Still image save destination to Phone + camera card."
        const val ORIGINALS_NOW = "The camera was set to send small 2M copies. It now sends the original files, as you chose in SCAI's settings."
        const val TYPES_NOW = "The camera now sends the file types you chose in SCAI's settings."
        const val SMALL_COPIES = "The camera sends small 2M copies. To get the originals, open MENU → Network → Cnct./Remote Sht. → Remote Shoot Setting on the camera and set Save Image Size to Original."
        const val SPOT_AREA = "To focus exactly where you tap, set Focus area to one of the Spot sizes."
        const val MOVIE_TRANSFER_NOTE =
            "The movie is on the memory card. To copy it, set the camera's USB mode to MTP."
    }
}
