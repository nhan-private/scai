package app.scai.core.remoteapi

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
import app.scai.core.camera.MediaKind
import app.scai.core.camera.ModeKind
import app.scai.core.camera.PropId
import app.scai.core.camera.PropOption
import app.scai.core.camera.RemoteMediaItem
import app.scai.core.camera.SessionEvent
import app.scai.core.camera.TransferOrigin
import app.scai.core.camera.UnsupportedByCameraException
import app.scai.core.camera.ValueTag
import app.scai.core.error.ErrorMapper
import app.scai.core.error.UserFacingException
import app.scai.core.live.FrameBufferPool
import app.scai.core.live.LiveViewMetrics
import app.scai.core.log.ScaiLog
import app.scai.core.transfer.TransferManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStream
import java.net.SocketTimeoutException
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.coroutines.coroutineContext

/**
 * Sony Camera Remote API (Wi-Fi, 2013–2018 bodies with "Smart Remote" / "Ctrl with Smartphone").
 *
 * Direct saving: actTakePicture returns a postview URL. When the camera supports the
 * "Original" postview size SCAI selects it, so the URL serves the original JPEG. When it does
 * not, the file is still saved but explicitly labelled as a reduced postview in history.
 * RAW files cannot be transferred through this API (Sony limitation).
 */
class RemoteApiCamera(
    private val client: RemoteApiClient,
    private val discovered: DiscoveredCamera?,
    private val receiver: CaptureReceiver,
    private val scope: CoroutineScope,
) : CameraSession {
    override val kind = ConnectionKind.WIFI_REMOTE_API
    override var identity = CameraIdentity("Sony", discovered?.camera ?: "Sony camera")
        private set

    private val _caps = MutableStateFlow<Set<Capability>>(emptySet())
    override val capabilities: StateFlow<Set<Capability>> = _caps
    private val _status = MutableStateFlow(CameraStatus())
    override val status: StateFlow<CameraStatus> = _status
    private val _props = MutableStateFlow<List<CameraProp>>(emptyList())
    override val properties: StateFlow<List<CameraProp>> = _props
    private val _events = MutableSharedFlow<SessionEvent>(extraBufferCapacity = 32)
    override val events = _events.asSharedFlow()

    @Volatile private var apis: Set<String> = emptySet()
    private val state = LinkedHashMap<String, JSONObject>()
    private val wbCandidates = mutableListOf<String>()
    private var eventVersion = "1.0"
    private var eventJob: Job? = null
    @Volatile private var closed = false
    private val functionMutex = Mutex()
    private var postviewOriginal = false

    suspend fun start() = withContext(Dispatchers.IO) {
        // The camera must answer before the session counts as connected: a failure here is thrown,
        // not swallowed (an unreachable host previously attached as "connected" with no capabilities).
        apis = parseApiList(client.camera("getAvailableApiList"))
            ?: throw RemoteApiException(-1, "The camera answered getAvailableApiList without an API list")
        if ("startRecMode" in apis) {
            runCatching { client.camera("startRecMode", timeoutMs = 15_000) }
            for (i in 0 until 20) {
                delay(300)
                apis = availableApis()
                if ("actTakePicture" in apis || "startMovieRec" in apis) break
            }
        }
        runCatching {
            val info = client.camera("getApplicationInfo")
            identity = identity.copy(firmware = "${info.optString(0)} ${info.optString(1)}".trim())
        }
        selectOriginalPostview()
        refreshWhiteBalanceCandidates()
        firstEvent()
        recomputeCapabilities()
        eventJob = scope.launch(Dispatchers.IO) { eventLoop() }
    }

    private fun availableApis(): Set<String> =
        runCatching { parseApiList(client.camera("getAvailableApiList")) }.getOrNull() ?: apis

    private fun parseApiList(result: org.json.JSONArray): Set<String>? =
        result.optJSONArray(0)?.let { arr -> (0 until arr.length()).map { arr.getString(it) }.toSet() }

    private fun recomputeCapabilities() {
        val c = mutableSetOf<Capability>()
        if ("startLiveview" in apis || "startLiveviewWithSize" in apis) c += Capability.LIVE_VIEW
        if ("actTakePicture" in apis || "setShootMode" in apis) {
            c += Capability.STILL_CAPTURE
            c += if (postviewOriginal) Capability.DIRECT_TRANSFER_ORIGINAL else Capability.DIRECT_TRANSFER_POSTVIEW
        }
        if ("actHalfPressShutter" in apis) c += Capability.HALF_PRESS
        if ("startMovieRec" in apis || shootModes().contains("movie")) c += Capability.MOVIE_RECORD
        if ("setTouchAFPosition" in apis) c += Capability.TOUCH_AF
        if ("actZoom" in apis) c += Capability.ZOOM
        if ("startContShooting" in apis) c += Capability.CONTINUOUS_SHOOTING
        if ("setCameraFunction" in apis || "getContentList" in apis) {
            c += Capability.CONTENT_BROWSE; c += Capability.CONTENT_TRANSFER; c += Capability.MOVIE_TRANSFER
        }
        c += Capability.PROPERTY_CONTROL
        if (state.containsKey("batteryInfo")) c += Capability.BATTERY_INFO
        if (state.containsKey("storageInformation")) c += Capability.STORAGE_INFO
        _caps.value = c
    }

    private fun selectOriginalPostview() {
        if ("setPostviewImageSize" !in apis) return
        val candidates = runCatching { client.camera("getAvailablePostviewImageSize") }.getOrNull()
        val list = candidates?.optJSONArray(1)?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()
        if ("Original" in list) {
            postviewOriginal = runCatching { client.camera("setPostviewImageSize", "Original") }.isSuccess
        }
        val cur = candidates?.optString(0)
        if (cur == "Original") postviewOriginal = true
    }

    private fun refreshWhiteBalanceCandidates() {
        if ("getAvailableWhiteBalance" !in apis) return
        runCatching {
            val r = client.camera("getAvailableWhiteBalance")
            val arr = r.optJSONArray(1) ?: return
            wbCandidates.clear()
            for (i in 0 until arr.length()) wbCandidates += arr.getJSONObject(i).optString("whiteBalanceMode")
        }
    }

    // ---------------------------------------------------------------- events / state

    private fun firstEvent() {
        for (v in listOf("1.2", "1.1", "1.0")) {
            val r = runCatching { client.camera("getEvent", false, version = v) }
            if (r.isSuccess) { eventVersion = v; ingest(r.getOrThrow()); return }
        }
    }

    private suspend fun eventLoop() {
        var errors = 0
        while (scope.isActive && !closed) {
            try {
                val r = client.camera("getEvent", true, version = eventVersion, timeoutMs = 70_000)
                ingest(r)
                errors = 0
                _status.update { it.copy(propertiesStale = false, propertiesReadAtMillis = System.currentTimeMillis()) }
            } catch (_: SocketTimeoutException) {
            } catch (e: RemoteApiException) {
                // 40402 = "already polling"; 1 = not available now. Back off briefly.
                delay(500)
            } catch (e: Exception) {
                if (closed) break
                // Settings shown are from the last good event; mark them as possibly out of date.
                _status.update { it.copy(propertiesStale = true) }
                if (++errors >= 3) {
                    _events.tryEmit(SessionEvent.Disconnected("Lost contact with the camera"))
                    break
                }
                delay(800)
            }
        }
    }

    /**
     * Event results are a heterogeneous array; index by each element's "type".
     * Synchronised: called from the long-poll event loop and from command callers.
     */
    @Synchronized
    private fun ingest(result: JSONArray) {
        for (i in 0 until result.length()) {
            when (val el = result.opt(i)) {
                is JSONObject -> el.optString("type").takeIf { it.isNotEmpty() }?.let { state[it] = el }
                is JSONArray -> {
                    val first = el.optJSONObject(0) ?: continue
                    val type = first.optString("type")
                    if (type.isNotEmpty()) state[type] = JSONObject().put("type", type).put("items", el)
                }
            }
        }
        state["availableApiList"]?.optJSONArray("names")?.let { a -> apis = (0 until a.length()).map { a.getString(it) }.toSet() }
        updateStatus()
        publishProps()
        recomputeCapabilities()
        handleContShooting()
    }

    private fun updateStatus() {
        val camStatus = state["cameraStatus"]?.optString("cameraStatus")
        val battery = state["batteryInfo"]?.optJSONArray("items")?.optJSONObject(0)?.let { b ->
            val num = b.optInt("levelNumer", -1); val den = b.optInt("levelDenom", -1)
            if (num >= 0 && den > 0) num * 100 / den else null
        }
        val storage = state["storageInformation"]?.optJSONArray("items")?.optJSONObject(0)
        val focus = when (state["focusStatus"]?.optString("focusStatus")) {
            "Focused" -> FocusState.FOCUSED
            "Focusing" -> FocusState.FOCUSING
            "Failed" -> FocusState.FAILED
            else -> FocusState.IDLE
        }
        val recording = camStatus in ROLLING
        _status.update {
            it.copy(
                cameraState = camStatus,
                batteryPercent = battery ?: it.batteryPercent,
                remainingShots = storage?.optLong("numberOfRecordableImages", -1)?.takeIf { n -> n >= 0 },
                remainingRecordSeconds = storage?.optLong("recordableTime", -1)?.takeIf { n -> n >= 0 }?.times(60),
                recording = recording,
                // cameraStatus is reported by the camera itself, so the recording state is confirmed.
                recordingConfirmed = camStatus != null,
                recordingSinceMillis = if (recording) it.recordingSinceMillis ?: System.currentTimeMillis() else null,
                focus = focus,
                busy = camStatus == "StillCapturing" || camStatus == "SavingPicture",
            )
        }
    }

    private fun shootModes(): List<String> =
        state["shootMode"]?.optJSONArray("shootModeCandidates")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()

    private fun strings(arr: JSONArray?): List<String> = arr?.let { a -> (0 until a.length()).map { a.get(it).toString() } } ?: emptyList()

    private fun publishProps() {
        val props = mutableListOf<CameraProp>()
        fun add(id: PropId, type: String, label: String, current: String?, candidates: List<String>, setter: String) {
            if (current == null) return
            props += CameraProp(
                id = id, code = "$type|$setter", label = label, valueLabel = current, currentKey = current,
                options = candidates.map { PropOption(it, it, remoteTag(type, it)) }, writable = setter in apis && candidates.isNotEmpty(), enabled = true,
                currentTag = remoteTag(type, current),
            )
        }
        state["shootMode"]?.let { add(PropId.SHOOT_MODE, "shootMode", "Photo or movie", it.optString("currentShootMode"), strings(it.optJSONArray("shootModeCandidates")), "setShootMode") }
        state["exposureMode"]?.let { add(PropId.EXPOSURE_MODE, "exposureMode", "Exposure mode", it.optString("currentExposureMode"), strings(it.optJSONArray("exposureModeCandidates")), "setExposureMode") }
        state["isoSpeedRate"]?.let { add(PropId.ISO, "isoSpeedRate", "ISO", it.optString("currentIsoSpeedRate"), strings(it.optJSONArray("isoSpeedRateCandidates")), "setIsoSpeedRate") }
        state["shutterSpeed"]?.let { add(PropId.SHUTTER, "shutterSpeed", "Shutter speed", it.optString("currentShutterSpeed"), strings(it.optJSONArray("shutterSpeedCandidates")), "setShutterSpeed") }
        state["fNumber"]?.let { add(PropId.APERTURE, "fNumber", "Aperture", it.optString("currentFNumber").let { f -> "F$f" }, strings(it.optJSONArray("fNumberCandidates")).map { f -> "F$f" }, "setFNumber") }
        state["exposureCompensation"]?.let { ec ->
            val min = ec.optInt("minExposureCompensation"); val max = ec.optInt("maxExposureCompensation")
            val step = ec.optInt("stepIndexOfExposureCompensation", 1)
            val div = if (step == 2) 2.0 else 3.0
            val cur = ec.optInt("currentExposureCompensation")
            if (max > min) {
                props += CameraProp(PropId.EXPOSURE_COMP, "exposureCompensation|setExposureCompensation", "Exposure compensation",
                    evLabel(cur / div), cur.toString(), (min..max).map { PropOption(it.toString(), evLabel(it / div)) },
                    "setExposureCompensation" in apis, true)
            }
        }
        state["whiteBalance"]?.let { add(PropId.WHITE_BALANCE, "whiteBalance", "White balance", it.optString("currentWhiteBalanceMode"), wbCandidates, "setWhiteBalance") }
        state["whiteBalance"]?.optInt("currentColorTemperature", -1)?.takeIf { it > 0 }?.let { k ->
            props += CameraProp(PropId.COLOR_TEMP, "colorTemperature|setWhiteBalance", "Colour temperature", "${k}K", k.toString(),
                (2500..9900 step 100).map { PropOption(it.toString(), "${it}K") }, "setWhiteBalance" in apis, true, numericRange = 2500..9900)
        }
        state["focusMode"]?.let { add(PropId.FOCUS_MODE, "focusMode", "Focus mode", it.optString("currentFocusMode"), strings(it.optJSONArray("focusModeCandidates")), "setFocusMode") }
        state["selfTimer"]?.let { add(PropId.SELF_TIMER, "selfTimer", "Self-timer", it.optInt("currentSelfTimer").toString(), strings(it.optJSONArray("selfTimerCandidates")), "setSelfTimer") }
        state["contShootingMode"]?.let { add(PropId.DRIVE_MODE, "contShootingMode", "Drive mode", it.optString("contShootingMode"), strings(it.optJSONArray("candidate")), "setContShootingMode") }
        state["stillQuality"]?.let { add(PropId.IMAGE_QUALITY, "stillQuality", "File format / quality", it.optString("stillQuality"), strings(it.optJSONArray("candidate")), "setStillQuality") }
        state["postviewImageSize"]?.let { add(PropId.POSTVIEW_SIZE, "postviewImageSize", "Transfer size", it.optString("currentPostviewImageSize"), strings(it.optJSONArray("postviewImageSizeCandidates")), "setPostviewImageSize") }
        state["movieQuality"]?.let { add(PropId.MOVIE_QUALITY, "movieQuality", "Movie quality", it.optString("currentMovieQuality"), strings(it.optJSONArray("movieQualityCandidates")), "setMovieQuality") }
        state["movieFileFormat"]?.let { add(PropId.MOVIE_FORMAT, "movieFileFormat", "Movie file format", it.optString("movieFileFormat"), strings(it.optJSONArray("candidate")), "setMovieFileFormat") }
        state["flashMode"]?.let { add(PropId.FLASH_MODE, "flashMode", "Flash mode", it.optString("currentFlashMode"), strings(it.optJSONArray("flashModeCandidates")), "setFlashMode") }
        state["sceneSelection"]?.let { add(PropId.OTHER, "sceneSelection", "Scene", it.optString("scene"), strings(it.optJSONArray("candidate")), "setSceneSelection") }
        _props.value = props
        postviewOriginal = state["postviewImageSize"]?.optString("currentPostviewImageSize")?.let { it == "Original" } ?: postviewOriginal
    }

    /** Value meanings for the strings defined in Sony's Camera Remote API reference. */
    private fun remoteTag(type: String, v: String): String? = when (type) {
        "isoSpeedRate" -> if (v == "AUTO") ValueTag.ISO_AUTO else null
        "shootMode" -> when (v) {
            "still" -> ModeKind.STILL; "movie" -> ModeKind.MOVIE; "intervalstill" -> ModeKind.TIMELAPSE; "looprec" -> ModeKind.LOOP; else -> null
        }?.tag
        "exposureMode" -> when (v) {
            "Program Auto" -> ModeKind.P; "Aperture" -> ModeKind.A; "Shutter" -> ModeKind.S; "Manual" -> ModeKind.M
            "Intelligent Auto" -> ModeKind.AUTO; "Superior Auto" -> ModeKind.AUTO_PLUS; else -> null
        }?.tag
        "focusMode" -> when (v) { "AF-S" -> ValueTag.FOCUS_AFS; "AF-C" -> ValueTag.FOCUS_AFC; "DMF" -> ValueTag.FOCUS_DMF; "MF" -> ValueTag.FOCUS_MF; else -> null }
        "whiteBalance" -> when {
            v == "Auto WB" -> ValueTag.WB_AUTO; v == "Daylight" -> ValueTag.WB_DAYLIGHT; v == "Shade" -> ValueTag.WB_SHADE
            v == "Cloudy" -> ValueTag.WB_CLOUDY; v == "Incandescent" -> ValueTag.WB_INCANDESCENT; v.startsWith("Fluorescent") -> ValueTag.WB_FLUORESCENT
            v == "Flash" -> ValueTag.WB_FLASH; v == "Color Temperature" -> ValueTag.WB_COLOR_TEMP; v.startsWith("Custom") -> ValueTag.WB_CUSTOM
            else -> null
        }
        "contShootingMode" -> when (v) {
            "Single" -> ValueTag.DRIVE_SINGLE
            "Continuous", "Spd Priority Cont.", "Burst", "MotionShot" -> ValueTag.DRIVE_CONTINUOUS
            else -> null
        }
        else -> null
    }

    private fun evLabel(ev: Double) = when {
        ev == 0.0 -> "±0.0"
        ev > 0 -> "+%.1f".format(Locale.US, ev)
        else -> "%.1f".format(Locale.US, ev)
    }

    override suspend fun setProperty(id: PropId, code: String, key: String) = withContext(Dispatchers.IO) {
        val (type, setter) = code.split('|').let { it[0] to it.getOrElse(1) { "" } }
        if (setter !in apis) throw UnsupportedByCameraException("The camera does not allow this change right now.")
        when (type) {
            "fNumber" -> client.camera(setter, key.removePrefix("F"))
            "exposureCompensation", "selfTimer" -> client.camera(setter, key.toInt())
            "whiteBalance" -> client.camera(setter, key, false, -1)
            "colorTemperature" -> client.camera(setter, "Color Temperature", true, key.toInt())
            "contShootingMode" -> client.camera(setter, JSONObject().put("contShootingMode", key))
            "stillQuality" -> client.camera(setter, JSONObject().put("stillQuality", key))
            "movieFileFormat" -> client.camera(setter, JSONObject().put("movieFileFormat", key))
            "sceneSelection" -> client.camera(setter, JSONObject().put("scene", key))
            else -> client.camera(setter, key)
        }
        runCatching { ingest(client.camera("getEvent", false, version = eventVersion)) }
        Unit
    }

    override suspend fun stepProperty(id: PropId, code: String, delta: Int) {
        val prop = _props.value.firstOrNull { it.code == code } ?: return
        val idx = prop.options.indexOfFirst { it.key == prop.currentKey }
        if (idx < 0) return
        val target = prop.options.getOrNull((idx + delta).coerceIn(0, prop.options.lastIndex)) ?: return
        setProperty(id, code, target.key)
    }

    // ---------------------------------------------------------------- shooting

    private suspend fun ensureShootMode(mode: String) {
        val cur = synchronized(this) { state["shootMode"]?.optString("currentShootMode") }
        if (cur != null && cur != mode && "setShootMode" in apis) {
            client.camera("setShootMode", mode)
            delay(400)
        }
    }

    override suspend fun halfPress(pressed: Boolean) = withContext(Dispatchers.IO) {
        if (pressed) client.camera("actHalfPressShutter") else client.camera("cancelHalfPressShutter")
        Unit
    }

    override suspend fun capture() = withContext(Dispatchers.IO) {
        ensureShootMode("still")
        _events.tryEmit(SessionEvent.ShutterReleased)
        var urls = runCatching { client.camera("actTakePicture", timeoutMs = 40_000) }
        while (urls.exceptionOrNull() is RemoteApiException && (urls.exceptionOrNull() as RemoteApiException).code == RemoteApiClient.ERR_LONG_SHOOTING) {
            urls = runCatching { client.camera("awaitTakePicture", timeoutMs = 40_000) }
        }
        val arr = urls.getOrThrow().optJSONArray(0) ?: JSONArray()
        // Download every image even if one fails (each failure is recorded in transfer history).
        var firstError: Exception? = null
        for (i in 0 until arr.length()) {
            try { downloadPostview(arr.getString(i), TransferOrigin.REMOTE_CAPTURE) } catch (e: Exception) { if (firstError == null) firstError = e }
        }
        if (firstError != null) throw firstError
    }

    private fun downloadPostview(url: String, origin: TransferOrigin) {
        val c = client.open(url)
        c.connectTimeout = 5000; c.readTimeout = 30_000
        try {
            val len = c.contentLengthLong
            val name = url.substringAfterLast('/').substringBefore('?').let {
                if (it.contains('.')) it else "SCAI_${System.currentTimeMillis()}.JPG"
            }
            val reduced = !postviewOriginal
            val handle = receiver.open(IncomingFile(name, len, MediaKind.fromName(name), origin, identity, "http:$url", reducedPostview = reduced, connection = kind))
            try {
                var written = 0L
                c.inputStream.use { input ->
                    val buf = ByteArray(128 * 1024)
                    while (true) {
                        val n = input.read(buf); if (n < 0) break
                        if (handle.keep) handle.output.write(buf, 0, n)
                        written += n
                        handle.progress(written, len)
                    }
                }
                handle.complete(written)
            } catch (e: Exception) {
                handle.fail(ErrorMapper.map(e, fallback = ErrorMapper.FILE).message); throw e
            }
        } finally {
            c.disconnect()
        }
    }

    override suspend fun startContinuous() = withContext(Dispatchers.IO) {
        ensureShootMode("still")
        client.camera("startContShooting"); Unit
    }

    override suspend fun stopContinuous() = withContext(Dispatchers.IO) { client.camera("stopContShooting"); Unit }

    private val seenContUrls = HashSet<String>()
    private fun handleContShooting() {
        val items = state["contShooting"]?.optJSONArray("contShootingUrl") ?: state["contShooting"]?.optJSONArray("items") ?: return
        for (i in 0 until items.length()) {
            val url = items.optJSONObject(i)?.optString("postviewUrl")?.takeIf { it.isNotEmpty() } ?: continue
            if (seenContUrls.add(url)) scope.launch(Dispatchers.IO) {
                runCatching { downloadPostview(url, TransferOrigin.REMOTE_CAPTURE) }
            }
        }
    }

    /** Photos at intervals and loop recording have their own commands; every other mode records a movie. */
    private fun recording(): Recording {
        val mode = synchronized(this) { state["shootMode"]?.optString("currentShootMode") }
        return Recording.entries.firstOrNull { it.shootMode == mode } ?: Recording.MOVIE
    }

    override suspend fun startRecording() = withContext(Dispatchers.IO) {
        val rec = recording()
        ensureShootMode(rec.shootMode)
        client.camera(rec.start)
        _status.update { it.copy(recording = true, recordingSinceMillis = System.currentTimeMillis()) }
        _events.tryEmit(SessionEvent.RecordingChanged(true))
        Unit
    }

    override suspend fun stopRecording() = withContext(Dispatchers.IO) {
        val rec = recording()
        client.camera(rec.stop)
        _status.update { it.copy(recording = false, recordingSinceMillis = null) }
        _events.tryEmit(SessionEvent.RecordingChanged(false))
        if (rec == Recording.INTERVAL) {
            _events.tryEmit(SessionEvent.Message("The photos are on the memory card. Open Library to copy them."))
        } else if ("setCameraFunction" in apis) {
            scope.launch(Dispatchers.IO) { runCatching { importLatestMovie() }.onFailure {
                _events.tryEmit(SessionEvent.Message("The movie is on the memory card. SCAI could not copy it over Wi-Fi."))
            } }
        } else {
            _events.tryEmit(SessionEvent.Message("The movie is on the memory card. This camera cannot send movies over Wi-Fi."))
        }
        Unit
    }

    /** Switches to Contents Transfer, finds the newest movie and offers it for import. */
    private suspend fun importLatestMovie() {
        delay(1500)
        val items = listMedia()
        val movie = items.filter { it.kind == MediaKind.VIDEO }.maxByOrNull { it.dateMillis ?: 0 }
        if (movie == null) {
            _events.tryEmit(SessionEvent.Message("The movie is on the memory card. The camera does not offer this format over Wi-Fi."))
        } else {
            _events.tryEmit(SessionEvent.NewRemoteMedia(movie))
        }
    }

    override suspend fun touchFocus(x: Float, y: Float) = withContext(Dispatchers.IO) {
        _status.update { it.copy(focus = FocusState.FOCUSING) }
        val r = client.camera("setTouchAFPosition", (x * 100.0), (y * 100.0))
        val ok = r.optJSONObject(1)?.optBoolean("AFResult") ?: r.optJSONObject(0)?.optBoolean("AFResult") ?: false
        _status.update { it.copy(focus = if (ok) FocusState.FOCUSED else FocusState.FAILED) }
    }

    override suspend fun driveFocus(step: Int) {
        throw UnsupportedByCameraException("The camera does not offer this on the current connection.")
    }

    suspend fun zoom(direction: String) = withContext(Dispatchers.IO) { client.camera("actZoom", direction, "1shot"); Unit }

    // ---------------------------------------------------------------- live view

    /** Live-view stream measurements (export v2 `loop.*` fields; Phase 06 closes known issue K-3 for Remote API). */
    private val liveViewMetrics = LiveViewMetrics("Remote API live view", pushed = true)

    override fun liveViewSummary(): String? = liveViewMetrics.summary()

    override fun liveViewCounters(): app.scai.core.live.LiveViewCounters? = liveViewMetrics.counters()

    /** The camera has one live view. A stream that ends when the next one has begun already must not switch it off. */
    private val liveSwitch = Any()
    private var liveTurn = 0

    override fun liveView(): Flow<LiveFrame> = flow {
        val (mine, url) = synchronized(liveSwitch) {
            ++liveTurn to runCatching { client.camera("startLiveviewWithSize", "L").getString(0) }
                .recoverCatching { client.camera("startLiveview").getString(0) }.getOrThrow()
        }
        // Focus/face frames are optional; cameras without the method simply send none.
        if ("setLiveviewFrameInfo" in apis) runCatching { client.camera("setLiveviewFrameInfo", JSONObject().put("frameInfo", true)) }
        val c = client.open(url)
        c.connectTimeout = 5000; c.readTimeout = 8000
        try {
            val parser = LiveviewStreamParser(c.inputStream.buffered(256 * 1024))
            var frames = 0; var t0 = System.nanoTime()
            var focusFrames = emptyList<app.scai.core.camera.FocusFrame>()
            var focusAt = 0L
            // Phase 06: JPEG payloads are read into reused arrays; the pipeline releases each after decoding.
            val pool = FrameBufferPool()
            liveViewMetrics.reset()
            liveViewMetrics.attachPool(pool)
            while (coroutineContext.isActive && !closed) {
                val lease = pool.acquire()
                var handedOn = false
                try {
                    val t0 = System.nanoTime()
                    val p = parser.next { size -> lease.ensureCapacity(size) } ?: break
                    // The camera pushes frames, so the "request" time is the wait for the next packet.
                    liveViewMetrics.request(0, (System.nanoTime() - t0) / 1000)
                    if (p.type == 0x02) {
                        focusFrames = LiveviewFrameInfo.parse(p.header ?: ByteArray(0), p.data, p.size)
                        focusAt = System.nanoTime()
                        continue
                    }
                    if (p.type != 0x01) { liveViewMetrics.noJpeg(p.size); continue }
                    liveViewMetrics.reply(app.scai.core.live.ReplyClass.FRAME_NEW, null)
                    liveViewMetrics.frame(p.data, p.size, 0, p.size)
                    // Frame info older than 1 s is stale (the camera stopped sending it).
                    val ff = if (System.nanoTime() - focusAt < 1_000_000_000L) focusFrames else emptyList()
                    handedOn = true
                    emit(LiveFrame(p.data, 0, p.size, System.nanoTime(), ff, onRelease = lease::release))
                } finally { if (!handedOn) lease.release() }
                frames++
                val now = System.nanoTime()
                if (now - t0 > 1_000_000_000L) {
                    val fps = frames * 1e9f / (now - t0)
                    _status.update { it.copy(liveViewFps = fps) }
                    frames = 0; t0 = now
                }
            }
        } finally {
            c.disconnect()
            synchronized(liveSwitch) { if (liveTurn == mine) runCatching { client.camera("stopLiveview") } }
        }
    }.flowOn(Dispatchers.IO)

    // ---------------------------------------------------------------- contents transfer

    private suspend fun <T> inContentsTransfer(block: suspend () -> T): T = functionMutex.withLock {
        val switch = "setCameraFunction" in apis
        if (switch) {
            client.camera("setCameraFunction", "Contents Transfer")
            delay(2500)
        }
        try { block() } finally {
            if (switch) runCatching { client.camera("setCameraFunction", "Remote Shooting") }
        }
    }

    override suspend fun listMedia(): List<RemoteMediaItem> = withContext(Dispatchers.IO) {
        inContentsTransfer {
            val src = runCatching {
                client.avContent("getSourceList", JSONObject().put("scheme", "storage")).optJSONArray(0)?.optJSONObject(0)?.optString("source")
            }.getOrNull() ?: "storage:memoryCard1"
            val out = mutableListOf<RemoteMediaItem>()
            var idx = 0
            while (out.size < 2000) {
                val r = client.avContent("getContentList",
                    JSONObject().put("uri", src).put("stIdx", idx).put("cnt", 100).put("view", "flat").put("sort", "descending"),
                    version = "1.3").optJSONArray(0) ?: break
                if (r.length() == 0) break
                for (i in 0 until r.length()) parseContent(r.getJSONObject(i))?.let { out += it }
                idx += r.length()
                if (r.length() < 100) break
            }
            contentCache.clear(); out.forEach { contentCache[it.id] = it }
            out
        }
    }

    private val contentCache = HashMap<String, RemoteMediaItem>()
    private val contentUrls = HashMap<String, Pair<String, String?>>() // id -> (originalUrl, thumbUrl)

    private fun parseContent(o: JSONObject): RemoteMediaItem? {
        val content = o.optJSONObject("content") ?: return null
        val original = content.optJSONArray("original")?.optJSONObject(0) ?: return null
        val url = original.optString("url").takeIf { it.isNotEmpty() } ?: return null
        val name = original.optString("fileName").ifEmpty { url.substringAfterLast('/') }
        val id = o.optString("uri").ifEmpty { url }
        contentUrls[id] = url to content.optString("thumbnailUrl").takeIf { it.isNotEmpty() }
        val created = runCatching {
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US).parse(o.optString("createdTime"))?.time
        }.getOrNull()
        return RemoteMediaItem(id, name, -1, created, MediaKind.fromName(name))
    }

    override suspend fun thumbnail(item: RemoteMediaItem): ByteArray? = withContext(Dispatchers.IO) {
        val url = contentUrls[item.id]?.second ?: return@withContext null
        runCatching { client.open(url).run { connectTimeout = 3000; readTimeout = 8000; inputStream.use { it.readBytes() } } }.getOrNull()
    }

    override suspend fun download(item: RemoteMediaItem, out: OutputStream, onProgress: (Long, Long) -> Unit): Long =
        withContext(Dispatchers.IO) {
            inContentsTransfer {
                val url = contentUrls[item.id]?.first ?: throw UnsupportedByCameraException("The camera does not offer the original file.")
                val c = client.open(url)
                c.connectTimeout = 5000; c.readTimeout = 60_000
                try {
                    val total = c.contentLengthLong
                    var written = 0L
                    c.inputStream.use { input ->
                        val buf = ByteArray(256 * 1024)
                        while (true) {
                            val n = input.read(buf); if (n < 0) break
                            out.write(buf, 0, n); written += n; onProgress(written, total)
                        }
                    }
                    if (total > 0 && written != total) throw UserFacingException(TransferManager.INCOMPLETE)
                    written
                } finally { c.disconnect() }
            }
        }

    override suspend fun close() {
        closed = true
        eventJob?.cancel()
        withContext(Dispatchers.IO) { runCatching { if ("stopRecMode" in apis) client.camera("stopRecMode", timeoutMs = 3000) } }
        ScaiLog.i("RemoteApiCamera", "closed")
    }

    private enum class Recording(val shootMode: String, val start: String, val stop: String) {
        MOVIE("movie", "startMovieRec", "stopMovieRec"),
        INTERVAL("intervalstill", "startIntervalStillRec", "stopIntervalStillRec"),
        LOOP("looprec", "startLoopRec", "stopLoopRec"),
    }

    private companion object {
        /** Camera states in which one of [Recording] runs. */
        val ROLLING = setOf("MovieRecording", "IntervalRecording", "LoopRecording")
    }
}
