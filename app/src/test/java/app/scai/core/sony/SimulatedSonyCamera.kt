package app.scai.core.sony

import app.scai.core.ptp.PtpFormat
import app.scai.core.ptp.PtpOp
import app.scai.core.ptp.PtpRc
import app.scai.core.ptp.PtpType
import app.scai.core.ptp.PtpValue
import app.scai.core.ptp.PtpWriter
import java.io.DataInputStream
import java.io.OutputStream
import java.net.ServerSocket
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentLinkedDeque
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread
import kotlin.random.Random

/**
 * Test double: a PTP/IP responder that behaves like a Sony body in "PC Remote" mode, following
 * the same protocol description SCAI implements (libgphoto2's Sony PTP notes). It validates SCAI's
 * framing, session handling and capture/transfer logic end-to-end. It cannot prove that a real
 * camera behaves identically — that requires hardware testing.
 */
class SimulatedSonyCamera(
    /** A body from 2020 on: speaks protocol 3.00 when asked for it, and 2.00 when asked for that. False: 2.00 is all it knows. */
    private val knowsNewest: Boolean = true,
    /** Adds the photography property table (exposure mode, focus, WB, Kelvin, metering, DRO, drive…). */
    photoProps: Boolean = false,
    /** Adds the movie-recording-state property 0xD21D (values are deliberately arbitrary: 0x10 idle, 0x20 rec). */
    val recordingStateProp: Boolean = false,
    /** Adds video properties (movie/S&Q modes, movie format, recording setting, picture profile, AF tracking). */
    videoProps: Boolean = false,
    /** 0 = any free port; 15740 lets the real ConnectionManager connect as to a real camera. */
    listenPort: Int = 0,
    /** The one address it answers at; null = every address of this computer. */
    listenAddress: String? = null,
    /** MTP card browsing: lists the standard storage/object operations (and DeleteObject when [cardDelete]). */
    val mtp: Boolean = false,
    /** Whether DeviceInfo lists DeleteObject (only with [mtp]). */
    val cardDelete: Boolean = false,
    /** Whether DeviceInfo lists the MTP operation GetObjectPropValue, which gives sizes in 64 bits (only with [mtp]). */
    val objectProps: Boolean = false,
    /** Lists the focus-magnifier controls 0xD2CB/0xD2CC (libgphoto2-documented) in the SDIO control list. */
    val magnifier: Boolean = false,
    /** With [magnifier]: also lists the remote arrow keys 0xD2CD–0xD2D0. */
    val magnifierKeys: Boolean = false,
    /** PTP DeviceInfo model string and PTP/IP responder name (a persona; it does not make the simulator behave like that body). */
    val model: String = "ILCE-7M4",
    /** PTP DeviceInfo device version (the camera firmware on Sony bodies). */
    val firmware: String = "3.00",
    val serial: String = "SIM0001",
) : AutoCloseable {
    private val server = ServerSocket().apply { reuseAddress = true; bind(if (listenAddress == null) java.net.InetSocketAddress(listenPort) else java.net.InetSocketAddress(listenAddress, listenPort)) }
    val port: Int get() = server.localPort

    data class StoredFile(val name: String, val bytes: ByteArray)

    /** A file on the simulated memory card (MTP mode). */
    class CardFile(val handle: Int, val name: String, val bytes: ByteArray, val date: String = "20261201T101500", @Volatile var protected: Boolean = false,
        /** The size that the camera states; from 4 GB on ObjectInfo only has room for 0xFFFFFFFF. */
        val statedSize: Long = bytes.size.toLong())
    val card = CopyOnWriteArrayList<CardFile>()
    /** DeleteObject answers OK but the file stays (a camera that does not really delete). */
    @Volatile var deleteKeepsFile = false
    val deleteCalls = java.util.concurrent.atomic.AtomicInteger(0)

    val pending = ConcurrentLinkedDeque<StoredFile>()
    val delivered = CopyOnWriteArrayList<StoredFile>()
    val setCalls = CopyOnWriteArrayList<Pair<Int, Long>>()
    /** Bytes of the last value sent for a setting. */
    val setWidths = java.util.concurrent.ConcurrentHashMap<Int, Int>()
    /** Values with this many bytes are refused. */
    @Volatile var refusedWidth = 0
    val buttonCalls = CopyOnWriteArrayList<Pair<Int, Int>>()
    /** Touched focus points. */
    val focusPoints = CopyOnWriteArrayList<Pair<Int, Int>>()
    val stepCalls = CopyOnWriteArrayList<Pair<Int, Int>>()
    /**
     * One simulated device property. [enumVals] = enumeration form, [range] = (min, max, step),
     * neither = form "none". [stepList] makes it a step-only property (SetControlDeviceB ±1), as on
     * older bodies. [ignoreSets] accepts SetControlDeviceA but keeps the value (camera ignored it).
     */
    class SimProp(
        val code: Int, val type: Int, @Volatile var current: Long,
        val enumVals: List<Long>? = null, val range: Triple<Long, Long, Long>? = null,
        @Volatile var writable: Boolean = true, @Volatile var enabled: Int = 1,
        val stepList: List<Long>? = null, @Volatile var ignoreSets: Boolean = false,
        /** 3.00 only: what can be set right now when that is less than all values in [enumVals]. */
        @Volatile var settable: List<Long>? = null,
        /** The value of a text property. */
        @Volatile var text: String? = null,
        /** The byte that says whether the setting can be changed at all, when it does not follow [writable] (older bodies). */
        val getSet: Int? = null,
    )

    /** What goes wrong in 3.00, on a body that says it knows it. */
    enum class Trouble { REFUSED, HANDSHAKE, NO_TABLE, CUT_TABLE, STRANGE_TABLE }
    @Volatile var troubleInNewest: Trouble? = null
    /** The versions the client asked for, in order. */
    val versionRequests = CopyOnWriteArrayList<Int>()
    /** Opened PTP sessions. */
    val sessions = java.util.concurrent.atomic.AtomicInteger(0)
    /** The next N version replies in 3.00 come with empty lists, as right after the handshake began. */
    val emptyVersionReplies = java.util.concurrent.atomic.AtomicInteger(0)
    /** The protocol this session runs in: 200 or 300. */
    @Volatile var level = 200
        private set
    /** The table in 2.00 when it is another one than in 3.00: a new body hides most settings there. */
    @Volatile var olderProps: List<SimProp>? = null
    private fun table(): List<SimProp> = olderProps?.takeIf { level < 300 } ?: props
    /** Time between a turn of a step-only setting and its new value, up to 0.7 s on older bodies. */
    @Volatile var turnDelayMs = 0L
    /** Called after a setting was accepted: code and value. */
    @Volatile var onSet: ((Int, Long) -> Unit)? = null

    val props: MutableList<SimProp> = CopyOnWriteArrayList(listOf(
        SimProp(SonyCode.Iso, PtpType.UINT32, 400, listOf(100, 200, 400, 800, 1600, 0x00FFFFFF)),
        SimProp(SonyCode.ShutterSpeed, PtpType.UINT32, (1L shl 16) or 125, listOf((1L shl 16) or 60, (1L shl 16) or 125, (1L shl 16) or 250)),
        SimProp(SonyCode.FNumber, PtpType.UINT16, 400, listOf(280, 400, 560)),
        SimProp(SonyCode.ObjectInMemory, PtpType.UINT16, 0, writable = false),
        SimProp(SonyCode.BatteryLevel, PtpType.INT8, 77, writable = false),
        SimProp(SonyCode.StillImageSaveDestination, PtpType.UINT16, 0x0010, listOf(0x0001, 0x0010, 0x0011)),
        SimProp(SonyCode.ExposureBias, PtpType.INT16, 0, listOf(-1000L and 0xFFFF, -700L and 0xFFFF, -300L and 0xFFFF, 0, 300, 700, 1000)),
    ) + (if (!photoProps) emptyList() else listOf(
        SimProp(SonyCode.ExposureProgram, PtpType.UINT16, 0x0001, listOf(0x0002, 0x0003, 0x0004, 0x0001, 0x8000)),
        SimProp(SonyCode.FocusMode, PtpType.UINT16, 0x0002, listOf(0x0002, 0x8005, 0x8004, 0x8006, 0x0001)),
        SimProp(SonyCode.FocusArea, PtpType.UINT16, 0x0001, listOf(0x0001, 0x0002, 0x0003, 0x0101, 0x0102, 0x0103)),
        SimProp(SonyCode.WhiteBalance, PtpType.UINT16, 0x0002, listOf(0x0002, 0x0004, 0x8011, 0x8010, 0x0006, 0x8001, 0x0007, 0x8012, 0x8020)),
        SimProp(SonyCode.ColorTemp, PtpType.UINT16, 5500, range = Triple(2500L, 9900L, 100L)),
        SimProp(SonyCode.AbFilter, PtpType.INT16, 0, listOf(-2L and 0xFFFF, -1L and 0xFFFF, 0, 1, 2)),
        SimProp(SonyCode.CcFilter, PtpType.INT16, 0, listOf(-2L and 0xFFFF, -1L and 0xFFFF, 0, 1, 2)),
        SimProp(SonyCode.MeteringMode, PtpType.UINT16, 0x8001, listOf(0x8001, 0x8002, 0x8003, 0x8004, 0x8006)),
        SimProp(SonyCode.DRangeOptimize, PtpType.UINT8, 0x01, listOf(0x01, 0x1F, 0x11, 0x12, 0x13, 0x14, 0x15, 0x20)),
        SimProp(SonyCode.DriveMode, PtpType.UINT16, 0x0001, listOf(0x0001, 0x0002, 0x8015, 0x8012, 0x8004, 0x8003, 0x8337, 0x8018, 0x8019, 0x9999)),
    )) + (if (!recordingStateProp) emptyList() else listOf(
        SimProp(SonyCode.MovieRecordingState, PtpType.UINT8, IDLE_VALUE, writable = false),
    )) + (if (!videoProps) emptyList() else listOf(
        SimProp(SonyCode.ExposureProgram, PtpType.UINT16, 0x8053, listOf(0x0002, 0x0003, 0x0004, 0x0001,
            0x8050, 0x8051, 0x8052, 0x8053, 0x8084, 0x8085, 0x8086, 0x8087)),
        SimProp(SonyCode.FocusMode, PtpType.UINT16, 0x8004, listOf(0x0002, 0x8004, 0x0001)),
        SimProp(SonyCode.FileFormatMovie, PtpType.UINT8, 0x01, listOf(0x00, 0x01, 0x02)),
        SimProp(SonyCode.RecordingSettingMovie, PtpType.UINT16, 0x0101, listOf(0x0101, 0x0102, 0x0201)),
        SimProp(SonyCode.PictureProfile, PtpType.UINT8, 0x00, listOf(0x00, 0x01, 0x07, 0x0B)),
        SimProp(SonyCode.AfTrackingSensitivity, PtpType.UINT8, 0x03, listOf(0x01, 0x02, 0x03, 0x04, 0x05)),
    )))

    fun prop(code: Int): SimProp = props.first { it.code == code }
    var iso: Long get() = prop(SonyCode.Iso).current; set(v) { prop(SonyCode.Iso).current = v }
    var saveDest: Long get() = prop(SonyCode.StillImageSaveDestination).current; set(v) { prop(SonyCode.StillImageSaveDestination).current = v }

    /** Applies SetControlDeviceA like a camera: refuses read-only / unknown values, may ignore. */
    private fun applySet(code: Int, raw: Long): Int {
        val pr = table().firstOrNull { it.code == code } ?: return PtpRc.OK
        if (!pr.writable || pr.enabled != 1) return PtpRc.AccessDenied
        // In 2.00 these four know no value, only turns.
        if (level < 300 && SonyNotches.applies(code, level) || pr.stepList != null) return PtpRc.AccessDenied
        val v = when (PtpType.scalarSize(pr.type)) { 1 -> raw and 0xFF; 2 -> raw and 0xFFFF; 4 -> raw and 0xFFFFFFFFL; else -> raw }
        val ok = if (code == SonyCode.FocusMagnifierSetting) pr.enumVals!!.any { it ushr 32 == v ushr 32 } else (pr.settable ?: pr.enumVals)?.contains(v) ?: pr.range?.let { (lo, hi, st) -> v in lo..hi && (v - lo) % st == 0L } ?: true
        if (!ok) return INVALID_VALUE
        if (!pr.ignoreSets) pr.current = v
        return PtpRc.OK
    }
    @Volatile var recording = false
        set(v) { field = v; props.firstOrNull { it.code == SonyCode.MovieRecordingState }?.current = if (v) REC_VALUE else IDLE_VALUE }
    /** REC button semantics: false = level (2 starts, 1 stops, as libgphoto2 assumes); true = each press (2) toggles. */
    @Volatile var movieButtonToggles = false

    /** The REC button pressed on the camera body. */
    fun cameraRec(on: Boolean) { recording = on }
    /** What the next shutter release produces. */
    @Volatile var produceRawPlusJpeg = true
    /** Sizes of the RAW and JPEG files a shot produces. */
    @Volatile var rawBytes = 250_000
    @Volatile var jpegBytes = 180_000
    @Volatile var smallJpegBytes = 40_000
    /** > 0: the captured-object transfer (0xFFFFC001) is paced to this many bytes per second (a slower link). */
    @Volatile var objectBytesPerSecond = 0L
    /** Refuse the shutter button (e.g. camera busy / in a menu). */
    @Volatile var refuseShutter = false
    /** Accepts the shutter button and takes no photo, as most bodies do in a video mode. */
    @Volatile var noPhotos = false
    /** The next N GetObject requests for the in-memory object fail (object stays in the buffer). */
    val failGetObject = java.util.concurrent.atomic.AtomicInteger(0)
    val getObjectCalls = java.util.concurrent.atomic.AtomicInteger(0)
    @Volatile var shutterHeld = false
    @Volatile private var pressNo = 0
    @Volatile private var pressedAtNs = 0L
    /** When the shutter went down, by System.nanoTime(). */
    val pressedAt = CopyOnWriteArrayList<Long>()
    /** How long the shutter was held at each press. */
    val shutterHeldMs = CopyOnWriteArrayList<Long>()
    /** Time the autofocus needs once the shutter is pressed, for a camera set to focus priority; null = always in focus. */
    @Volatile private var focusMs: Long? = null
    @Volatile private var focusFails = false
    /** Interval between frames of a multi-frame drive mode (camera writing its buffer). */
    @Volatile var frameIntervalMs = 300L
    private fun drive() = SonyDrive.plan(props.firstOrNull { it.code == SonyCode.DriveMode }?.current)
    private var shotNo = 1
    /** Live-view JPEG the camera streams (tests may set a decodable image). */
    @Volatile var liveJpeg: ByteArray = fakeJpeg(3000)
    /** Test hook: time the "camera" needs to produce each live-view frame / answer each property-table read. */
    @Volatile var liveFrameDelayMs = 0L
    @Volatile var propertyDelayMs = 0L
    /**
     * Test hook modelling a camera that produces one new live-view frame every [liveNewFrameEveryMs] and answers a
     * request made before the next frame is ready with [liveNotReadyCode] instead of data (0 = always answer).
     */
    @Volatile var liveNewFrameEveryMs = 0L
    @Volatile var liveNotReadyCode = PtpRc.DeviceBusy
    @Volatile private var liveLastFrameAt = 0L
    val liveNotReadyCount = java.util.concurrent.atomic.AtomicInteger(0)
    /** How an early request (before the next frame is ready) is answered. */
    enum class LiveEarly { CODE, DUPLICATE, NO_JPEG }
    @Volatile var liveEarly = LiveEarly.CODE
    /** Stamp a frame counter into each new live-view JPEG (COM segment) so frames differ like real ones. */
    @Volatile var liveUniqueFrames = false
    /** Test hook: send a property-changed event on the event channel every N ms (0 = never). */
    @Volatile var propertyEventEveryMs = 0L
    /** ≥ 0: after an accepted SetControlDeviceA, send a property-changed event this many ms later (as bodies do). */
    @Volatile var eventAfterSetMs = -1L
    /** The next N SetControlDeviceA requests are answered DeviceBusy without applying the value. */
    val busySets = java.util.concurrent.atomic.AtomicInteger(0)
    /** The next N full property reads (0x9209) are answered GeneralError. */
    val failPropertyReads = java.util.concurrent.atomic.AtomicInteger(0)
    /** Drop the link as soon as a SetControlDeviceA arrives (disconnection while sending a command). */
    @Volatile var dropLinkOnSet = false
    val liveRequests = java.util.concurrent.atomic.AtomicInteger(0)
    val eventsSent = java.util.concurrent.atomic.AtomicInteger(0)
    @Volatile private var lastLiveObject: ByteArray? = null
    @Volatile private var evtOut: OutputStream? = null
    val liveFramesServed = java.util.concurrent.atomic.AtomicInteger(0)
    val propertyPolls = java.util.concurrent.atomic.AtomicInteger(0)
    @Volatile private var running = true

    /** When set, the PTP/IP handshake is refused with this InitFail reason (e.g. authentication required). */
    @Volatile var rejectInitReason: Int? = null
    /** Time before the first request is answered, as when the camera asks the person to confirm. */
    @Volatile var answerDelayMs = 0L
    /** Number of completed PTP/IP handshakes (each reconnection adds one). */
    @Volatile var connections = 0
    private val live = CopyOnWriteArrayList<Socket>()

    /** PTP/IP Event packet (length, type 8, code 0xC203, transaction id, one parameter) on the event channel. */
    private fun sendPropertyEvent(code: Int) {
        val o = evtOut ?: return
        val pkt = ByteBuffer.allocate(18).order(ByteOrder.LITTLE_ENDIAN).putInt(18).putInt(8).putShort(0xC203.toShort()).putInt(0).putInt(code).array()
        runCatching { synchronized(o) { o.write(pkt); o.flush() } }.onSuccess { eventsSent.incrementAndGet() }
    }

    init {
        // This camera is ready at once, and hundreds of tests need not wait for it.
        SonyPtpCamera.shutterReadyMs = 0
        thread(isDaemon = true, name = "sim-events") {
            while (running) {
                val every = propertyEventEveryMs
                if (every <= 0) { Thread.sleep(20); continue }
                Thread.sleep(every)
                sendPropertyEvent(SonyCode.Iso)
            }
        }
    }

    private val acceptor = thread(isDaemon = true, name = "sim-accept") {
        while (running) {
            val cmd = runCatching { server.accept() }.getOrNull() ?: break
            runCatching { session(cmd) }
            live.forEach { runCatching { it.close() } }; live.clear()
        }
    }

    private fun session(cmd: Socket) {
        // Like a camera's network stack, send small PTP/IP packets immediately; with Nagle on, every
        // data phase waited ~40 ms for the client's delayed ACK and capped simulated live view (~22 fps).
        cmd.tcpNoDelay = true
        live += cmd
        val cin = DataInputStream(cmd.getInputStream()); val cout = cmd.getOutputStream()
        // Init Command Request
        val len = le32(cin); val type = le32(cin)
        check(type == 1) { "expected init command request" }
        cin.skipBytes(len - 8)
        if (answerDelayMs > 0) Thread.sleep(answerDelayMs)
        rejectInitReason?.let { reason ->
            cout.write(ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN).putInt(12).putInt(5).putInt(reason).array()); cout.flush()
            return
        }
        val name = "$model\u0000".toByteArray(Charsets.UTF_16LE)
        val ack = ByteBuffer.allocate(8 + 4 + 16 + name.size + 4).order(ByteOrder.LITTLE_ENDIAN)
        ack.putInt(ack.capacity()).putInt(2).putInt(1).put(ByteArray(16)).put(name).putInt(0x00010000)
        cout.write(ack.array()); cout.flush()
        val evt = server.accept()
        evt.tcpNoDelay = true
        live += evt
        val ein = DataInputStream(evt.getInputStream())
        val elen = le32(ein); le32(ein); ein.skipBytes(elen - 8)
        evt.getOutputStream().apply { write(ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putInt(8).putInt(4).array()); flush() }
        evtOut = evt.getOutputStream()
        connections++
        serve(cin, cout)
    }

    /** Sony live-view object: 16-byte header (offset, size, …) followed by the JPEG. */
    private fun liveObject(jpeg: ByteArray) = PtpWriter().u32(16).u32(jpeg.size.toLong()).u32(0).u32(0).bytes(jpeg).toByteArray()

    /** Inserts a COM segment with the frame number after SOI, so consecutive frames are not byte-identical. */
    private fun stamp(jpeg: ByteArray, n: Int): ByteArray {
        val com = byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 0, 6, (n ushr 24).toByte(), (n ushr 16).toByte(), (n ushr 8).toByte(), n.toByte())
        return jpeg.copyOfRange(0, 2) + com + jpeg.copyOfRange(2, jpeg.size)
    }

    /** Simulates the camera vanishing (power off, out of Wi-Fi range): the active link is cut. */
    fun dropLink() { live.forEach { runCatching { it.close() } } }

    private fun serve(cin: DataInputStream, out: OutputStream) {
        while (running) {
            val len = runCatching { le32(cin) }.getOrNull() ?: return
            val type = le32(cin)
            if (type != 6) { cin.skipBytes(len - 8); continue }
            val phase = le32(cin); val op = le16(cin); val tid = le32(cin)
            val params = IntArray((len - 18) / 4) { le32(cin) }
            var dataOut: ByteArray? = null
            if (phase == 2) {
                // StartData
                val sl = le32(cin); le32(cin); cin.skipBytes(sl - 8)
                // EndData with payload
                val el = le32(cin); le32(cin); le32(cin)
                dataOut = ByteArray(el - 12).also { cin.readFully(it) }
            }
            handle(op, tid, params, dataOut, out)
        }
    }

    private fun handle(op: Int, tid: Int, p: IntArray, data: ByteArray?, out: OutputStream) {
        when (op) {
            PtpOp.GetDeviceInfo -> sendData(out, tid, deviceInfo())
            PtpOp.OpenSession -> { level = 200; sessions.incrementAndGet() }
            PtpOp.CloseSession -> {}
            PtpOp.SonySdioConnect -> {
                if (p[0] == 3 && level >= 300 && troubleInNewest == Trouble.HANDSHAKE) return respond(out, tid, PtpRc.AccessDenied)
                sendData(out, tid, ByteArray(8))
            }
            PtpOp.SonyGetSdioExtDeviceInfo -> {
                versionRequests += p[0]
                if (p[0] >= 300 && troubleInNewest == Trouble.REFUSED) return respond(out, tid, PtpRc.ParameterNotSupported)
                level = if (knowsNewest && p[0] >= 300) 300 else 200
                if (level >= 300 && emptyVersionReplies.get() > 0) {
                    emptyVersionReplies.decrementAndGet()
                    sendData(out, tid, PtpWriter().u16(level).u32(0).u32(0).toByteArray())
                } else sendData(out, tid, PtpWriter().u16(level)
                    .u32(4).u16(SonyCode.Iso).u16(SonyCode.ShutterSpeed).u16(SonyCode.FNumber).u16(SonyCode.ObjectInMemory)
                    .apply {
                        val controls = mutableListOf(SonyCode.ShutterButton, SonyCode.AutoFocusButton, SonyCode.MovieButton)
                        if (magnifier) controls += listOf(SonyCode.FocusMagnifier, SonyCode.FocusMagnifierCancel)
                        if (magnifier && magnifierKeys) controls += listOf(SonyCode.RemoteKeyUp, SonyCode.RemoteKeyDown, SonyCode.RemoteKeyLeft, SonyCode.RemoteKeyRight)
                        u32(controls.size.toLong()); controls.forEach { u16(it) }
                    }.toByteArray())
            }
            PtpOp.SonyGetAllDevicePropData -> { propertyPolls.incrementAndGet()
                if (failPropertyReads.get() > 0 && failPropertyReads.getAndDecrement() > 0) return respond(out, tid, PtpRc.GeneralError)
                if (propertyDelayMs > 0) Thread.sleep(propertyDelayMs); sendData(out, tid, allProps()) }
            PtpOp.SonySetControlDeviceA -> {
                val v = ByteBuffer.wrap(data!!).order(ByteOrder.LITTLE_ENDIAN).let { b -> when (data.size) { 1 -> b.get().toLong(); 2 -> b.short.toLong() and 0xFFFF; 4 -> b.int.toLong() and 0xFFFFFFFFL; else -> b.long } }
                if (data.size == refusedWidth) return respond(out, tid, INVALID_VALUE)
                setWidths[p[0]] = data.size
                if (dropLinkOnSet) { dropLink(); return }
                setCalls += p[0] to v
                if (busySets.get() > 0 && busySets.getAndDecrement() > 0) return respond(out, tid, PtpRc.DeviceBusy)
                val rc = applySet(p[0], v)
                if (rc != PtpRc.OK) return respond(out, tid, rc)
                onSet?.invoke(p[0], v)
                val after = eventAfterSetMs
                if (after >= 0) { val code = p[0]; thread(isDaemon = true) { Thread.sleep(after); sendPropertyEvent(code) } }
            }
            PtpOp.SonySetControlDeviceB -> {
                table().firstOrNull { it.code == p[0] && (it.stepList != null || SonyNotches.applies(p[0], level)) }?.let { pr ->
                    // One byte: 0x01 is one step up, 0xFF one step down; ISO and shutter speed take several at once.
                    val steps = data!!.single().toInt()
                    stepCalls += p[0] to steps
                    val list = pr.stepList ?: pr.enumVals ?: return respond(out, tid, PtpRc.AccessDenied)
                    val next = list[(list.indexOf(pr.current) + steps).coerceIn(0, list.lastIndex)]
                    if (turnDelayMs > 0) thread(isDaemon = true) { Thread.sleep(turnDelayMs); pr.current = next } else pr.current = next
                    return respond(out, tid, PtpRc.OK)
                }
                if (p[0] == SonyCode.AfAreaPosition && data!!.size == 4) {
                    val point = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN).int
                    focusPoints += (point ushr 16) to (point and 0xFFFF)
                    return respond(out, tid, PtpRc.OK)
                }
                val v = ByteBuffer.wrap(data!!).order(ByteOrder.LITTLE_ENDIAN).short.toInt()
                buttonCalls += p[0] to v
                if (p[0] == SonyCode.ShutterButton && refuseShutter) return respond(out, tid, PtpRc.AccessDenied)
                if (p[0] == SonyCode.ShutterButton) shutter(v == 2)
                if (p[0] == SonyCode.MovieButton) {
                    if (movieButtonToggles) { if (v == 2) recording = !recording } else recording = v == 2
                }
            }
            PtpOp.GetStorageIDs -> sendData(out, tid, PtpWriter().u32(1).u32(0x00010001).toByteArray())
            PtpOp.GetStorageInfo -> sendData(out, tid, PtpWriter().u16(4).u16(2).u16(0).u64(64L shl 30).u64(32L shl 30).u32(0xFFFFFFFFL)
                .string("Memory Card").string("").toByteArray())
            PtpOp.GetObjectHandles -> sendData(out, tid, PtpWriter().u32(card.size.toLong()).apply { card.forEach { u32(it.handle.toLong()) } }.toByteArray())
            PtpOp.GetThumb -> card.firstOrNull { it.handle == p[0] }?.let { sendData(out, tid, fakeJpeg(2000)) } ?: return respond(out, tid, PtpRc.InvalidObjectHandle)
            PtpOp.DeleteObject -> {
                deleteCalls.incrementAndGet()
                if (!cardDelete) return respond(out, tid, PtpRc.OperationNotSupported)
                val f = card.firstOrNull { it.handle == p[0] } ?: return respond(out, tid, PtpRc.InvalidObjectHandle)
                if (f.protected) return respond(out, tid, OBJECT_WRITE_PROTECTED)
                if (!deleteKeepsFile) card.remove(f)
            }
            PtpOp.GetObjectPropValue -> {
                if (!objectProps || p[1] != 0xDC04) return respond(out, tid, PtpRc.OperationNotSupported)
                val f = card.firstOrNull { it.handle == p[0] } ?: return respond(out, tid, PtpRc.InvalidObjectHandle)
                sendData(out, tid, PtpWriter().u64(f.statedSize).toByteArray())
            }
            PtpOp.GetObjectInfo -> {
                card.firstOrNull { it.handle == p[0] }?.let { f ->
                    sendData(out, tid, PtpWriter().u32(0x00010001).u16(if (f.name.endsWith("ARW")) PtpFormat.SonyRaw else PtpFormat.ExifJpeg)
                        .u16(if (f.protected) 1 else 0).u32(minOf(f.statedSize, 0xFFFFFFFFL)).u16(PtpFormat.ExifJpeg).u32(2000).u32(160).u32(120)
                        .u32(6000).u32(4000).u32(0).u32(0).u16(0).u32(0).u32(0).string(f.name).string(f.date).string(f.date).toByteArray())
                    return respond(out, tid, PtpRc.OK)
                }
                val f = pending.peekFirst()
                if (p[0] != 0xFFFFC001.toInt() || f == null) return respond(out, tid, PtpRc.InvalidObjectHandle)
                sendData(out, tid, PtpWriter().u32(0).u16(if (f.name.endsWith("ARW")) PtpFormat.SonyRaw else PtpFormat.ExifJpeg).u16(0)
                    .u32(f.bytes.size.toLong()).u16(0).u32(0).u32(0).u32(0).u32(6000).u32(4000).u32(0).u32(0).u16(0).u32(0).u32(0)
                    .string(f.name).string("20261130T120000").string("").string("").toByteArray())
            }
            PtpOp.GetObject -> when (p[0]) {
                0xFFFFC001.toInt() -> {
                    getObjectCalls.incrementAndGet()
                    if (failGetObject.get() > 0) { failGetObject.decrementAndGet(); return respond(out, tid, PtpRc.GeneralError) }
                    val f = pending.pollFirst() ?: return respond(out, tid, PtpRc.InvalidObjectHandle)
                    sendData(out, tid, f.bytes, chunk = if (objectBytesPerSecond > 0) 64 * 1024 else 4096, bytesPerSecond = objectBytesPerSecond)
                    delivered += f
                }
                0xFFFFC002.toInt() -> {
                    liveRequests.incrementAndGet()
                    if (liveNewFrameEveryMs > 0 && System.nanoTime() - liveLastFrameAt < liveNewFrameEveryMs * 1_000_000L) {
                        liveNotReadyCount.incrementAndGet()
                        when (liveEarly) {
                            LiveEarly.CODE -> return respond(out, tid, liveNotReadyCode)
                            LiveEarly.DUPLICATE -> sendData(out, tid, lastLiveObject ?: liveObject(liveJpeg))
                            LiveEarly.NO_JPEG -> sendData(out, tid, liveObject(ByteArray(64)))
                        }
                    } else {
                        val n = liveFramesServed.incrementAndGet()
                        liveLastFrameAt = System.nanoTime()
                        if (liveFrameDelayMs > 0) Thread.sleep(liveFrameDelayMs)
                        val obj = liveObject(if (liveUniqueFrames) stamp(liveJpeg, n) else liveJpeg)
                        lastLiveObject = obj
                        sendData(out, tid, obj)
                    }
                }
                else -> {
                    val f = card.firstOrNull { it.handle == p[0] } ?: return respond(out, tid, PtpRc.InvalidObjectHandle)
                    sendData(out, tid, f.bytes, chunk = 64 * 1024)
                }
            }
            else -> return respond(out, tid, PtpRc.OperationNotSupported)
        }
        respond(out, tid, PtpRc.OK)
    }

    /**
     * Shutter semantics as documented for Sony bodies: the photo is taken once the camera has focused, while the button is
     * down; a button that comes up earlier takes none (focus priority). A continuous exposure bracket shoots its set only
     * while the shutter is held and stops after the set; WB/DRO brackets and multi self-timers record several images for one
     * press (written to the buffer one after another). Images reach the PC buffer only if the save destination includes it.
     */
    private fun shutter(down: Boolean) {
        if (!down) {
            if (shutterHeld) shutterHeldMs += (System.nanoTime() - pressedAtNs) / 1_000_000L
            shutterHeld = false
            indicateFocus(1)
            return
        }
        val plan = drive()
        val press = ++pressNo
        pressedAtNs = System.nanoTime(); shutterHeld = true; pressedAt += pressedAtNs
        if (noPhotos) return
        fun held() = shutterHeld && pressNo == press
        if (focusMs == null && plan.frames <= 1 && plan.kind != DrivePlan.Kind.CONTINUOUS) { shoot(); return }
        thread(isDaemon = true) {
            if (!focused(::held)) return@thread
            when {
                plan.holdShutter -> { var n = 0; while (held() && n < plan.frames) { Thread.sleep(frameIntervalMs); if (!held()) break; shoot(); n++ } }
                plan.kind == DrivePlan.Kind.CONTINUOUS -> while (held()) { shoot(); Thread.sleep(frameIntervalMs) }
                else -> repeat(plan.frames) { i -> if (i > 0) Thread.sleep(frameIntervalMs); shoot() }
            }
        }
    }

    private fun focused(held: () -> Boolean): Boolean {
        val end = System.nanoTime() + (focusMs ?: return true) * 1_000_000L
        if (props.firstOrNull { it.code == SonyCode.FocusMode }?.current == 1L) return true // MF
        while (System.nanoTime() < end) { if (!held()) return false; Thread.sleep(5) }
        indicateFocus(if (focusFails) 3 else 2)
        return !focusFails
    }

    private fun indicateFocus(v: Long) { props.firstOrNull { it.code == SonyCode.FocusFound }?.current = v }

    /** An autofocus that needs [ms], or finds nothing in that time ([fails]). The camera shows its state in 0xD213 unless [silent]. */
    fun addAutofocus(ms: Long, fails: Boolean = false, silent: Boolean = false) {
        focusMs = ms; focusFails = fails
        if (!silent) props += SimProp(SonyCode.FocusFound, PtpType.UINT8, 1, writable = false)
    }

    /** The shutter button on the camera body (not through SCAI). */
    fun bodyShutter() = shoot()

    private fun shoot() {
        if ((saveDest and 0x0001L) == 0L) return
        val n = "DSC%05d".format(shotNo++)
        // Remote Shoot Setting (FX30 Help Guide): size and types count only while the card keeps a copy, the types only with RAW & JPEG.
        fun saving(code: Int) = if (saveDest == 0x0011L) props.firstOrNull { it.code == code }?.current else null
        val types = saving(SonyCode.PcSaveImageFormat).takeIf { produceRawPlusJpeg }
        if (produceRawPlusJpeg && types != 2L) pending += StoredFile("$n.ARW", fakeArw(rawBytes))
        if (types != 3L) pending += StoredFile("$n.JPG", fakeJpeg(if (saving(SonyCode.PcSaveImageSize) == 2L) smallJpegBytes else jpegBytes))
    }

    /** Adds the two saving settings with the values a new FX30 has: small 2M copies, JPEG only. */
    fun addSavingSettings(enabled: Int = 1) {
        props += SimProp(SonyCode.PcSaveImageSize, PtpType.UINT8, 2, listOf(1, 2), enabled = enabled)
        props += SimProp(SonyCode.PcSaveImageFormat, PtpType.UINT8, 2, listOf(1, 2, 3), enabled = enabled)
    }

    private fun write(w: PtpWriter, p: SimProp) {
        val cur = if (p.code == SonyCode.ObjectInMemory) (if (pending.isEmpty()) 0 else 0x8000L + pending.size) else p.current
        fun list(values: List<Long>) { w.u16(values.size); values.forEach { w.value(PtpValue.Num(it, p.type), p.type) } }
        w.u16(p.code).u16(p.type).u8(p.getSet ?: if (p.writable) 1 else 0).u8(p.enabled)
        p.text?.let { w.string(it).string(it).u8(0); return }
        if (p.type !in PtpType.INT8..PtpType.UINT128) { w.u32(cur); return } // a type nobody knows
        w.value(PtpValue.Num(cur, p.type), p.type).value(PtpValue.Num(cur, p.type), p.type)
        when {
            // 3.00: first what can be set right now, then every value there is. A locked setting has an empty first list.
            p.enumVals != null -> { w.u8(2); if (level >= 300) { list(p.settable ?: if (p.enabled == 1) p.enumVals else emptyList()); list(p.enumVals) } else list(p.enumVals) }
            p.range != null -> {
                w.u8(1)
                listOf(p.range.first, p.range.second, p.range.third).forEach { w.value(PtpValue.Num(it, p.type), p.type) }
            }
            else -> w.u8(0)
        }
    }

    private fun allProps(): ByteArray {
        val list = table().toList()
        val trouble = troubleInNewest.takeIf { level >= 300 }
        if (trouble == Trouble.NO_TABLE) return PtpWriter().u32(0).u32(0).toByteArray()
        val w = PtpWriter().u32(list.size.toLong()).u32(0)
        // A property of a type nobody knows: nothing after it can be read.
        if (trouble == Trouble.STRANGE_TABLE) w.u16(0xD0FF).u16(0x0077).u8(1).u8(1).u32(1)
        list.forEach { write(w, it) }
        val all = w.toByteArray()
        return if (trouble == Trouble.CUT_TABLE) all.copyOf(20) else all
    }

    private fun deviceInfo(): ByteArray {
        val ops = listOf(PtpOp.GetDeviceInfo, PtpOp.OpenSession, PtpOp.GetObjectInfo, PtpOp.GetObject,
            PtpOp.SonySdioConnect, PtpOp.SonyGetSdioExtDeviceInfo, PtpOp.SonySetControlDeviceA, PtpOp.SonySetControlDeviceB) +
            (if (mtp) listOf(PtpOp.GetStorageIDs, PtpOp.GetStorageInfo, PtpOp.GetObjectHandles, PtpOp.GetThumb) else emptyList()) +
            (if (mtp && cardDelete) listOf(PtpOp.DeleteObject) else emptyList()) +
            (if (mtp && objectProps) listOf(PtpOp.GetObjectPropValue) else emptyList())
        return PtpWriter().u16(100).u32(0x11).u16(100).string("").u16(0)
        .u32(ops.size.toLong()).apply { ops.forEach { u16(it) } }
        .u32(1).u16(0xC201).u32(1).u16(SonyCode.MovieButton).u32(0).u32(0)
        .string("Sony Corporation").string(model).string(firmware).string(serial).toByteArray()
    }

    private fun sendData(out: OutputStream, tid: Int, payload: ByteArray, chunk: Int = payload.size.coerceAtLeast(1), bytesPerSecond: Long = 0) {
        val t0 = System.nanoTime()
        val start = ByteBuffer.allocate(20).order(ByteOrder.LITTLE_ENDIAN).putInt(20).putInt(9).putInt(tid).putLong(payload.size.toLong())
        out.write(start.array())
        var off = 0
        while (payload.size - off > chunk) {
            val h = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN).putInt(12 + chunk).putInt(10).putInt(tid)
            out.write(h.array()); out.write(payload, off, chunk); off += chunk
            if (bytesPerSecond > 0) {
                val due = t0 + off * 1_000_000_000L / bytesPerSecond
                val wait = (due - System.nanoTime()) / 1_000_000L
                if (wait > 0) Thread.sleep(wait)
            }
        }
        val h = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN).putInt(12 + payload.size - off).putInt(12).putInt(tid)
        out.write(h.array()); out.write(payload, off, payload.size - off)
    }

    private fun respond(out: OutputStream, tid: Int, code: Int) {
        val b = ByteBuffer.allocate(14).order(ByteOrder.LITTLE_ENDIAN).putInt(14).putInt(7).putShort(code.toShort()).putInt(tid)
        out.write(b.array()); out.flush()
    }

    /** Returns once the port is free: the system keeps it until the thread that waits on it has ended. */
    override fun close() { running = false; runCatching { server.close() }; dropLink(); acceptor.join(2_000) }

    companion object {
        const val IDLE_VALUE = 0x10L
        const val REC_VALUE = 0x20L
        /** PTP InvalidDevicePropValue. */
        const val INVALID_VALUE = 0x201C
        /** PTP ObjectWriteProtected. */
        const val OBJECT_WRITE_PROTECTED = 0x200D
        private fun le32(i: DataInputStream) = Integer.reverseBytes(i.readInt())
        private fun le16(i: DataInputStream) = java.lang.Short.reverseBytes(i.readShort()).toInt() and 0xFFFF

        fun fakeJpeg(size: Int): ByteArray = Random(size).nextBytes(size).also {
            it[0] = 0xFF.toByte(); it[1] = 0xD8.toByte(); it[size - 2] = 0xFF.toByte(); it[size - 1] = 0xD9.toByte()
        }

        fun fakeArw(size: Int): ByteArray = Random(size + 1).nextBytes(size).also {
            it[0] = 0x49; it[1] = 0x49; it[2] = 0x2A; it[3] = 0x00
        }
    }
}
