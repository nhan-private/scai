package app.scai.settings

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONObject
import java.util.UUID
import app.scai.core.video.MovieSettings

enum class FormatFilter { ALL, JPEG_ONLY, RAW_ONLY }
enum class TransferSize { ORIGINAL, OPTIMIZED_PREVIEW }
enum class StorageDestination { GALLERY, SCAI_PRIVATE, FOLDER }
enum class CameraSaveTarget(val ptpValue: Int) { PHONE_AND_CARD(0x0011), PHONE_ONLY(0x0001) }

data class TransferSettings(
    val autoTransfer: Boolean = true,
    val formatFilter: FormatFilter = FormatFilter.ALL,
    val size: TransferSize = TransferSize.ORIGINAL,
    val destination: StorageDestination = StorageDestination.GALLERY,
    val albumName: String = "SCAI",
    val folderUri: String? = null,
    val folderLabel: String? = null,
    val cameraSaveTarget: CameraSaveTarget = CameraSaveTarget.PHONE_AND_CARD,
    val overWifi: Boolean = true,
    val overUsb: Boolean = true,
    val autoImportNewCardFiles: Boolean = true,
    val transferVideos: Boolean = true,
    val maxRetries: Int = 3,
    val paused: Boolean = false,
    /** Gallery and chosen-folder saves go into a <album>/yyyy-MM-dd subfolder (capture date). */
    val organizeByDate: Boolean = false,
)

/** 0.3.0-compatible profile / signal / aspect identifiers. */
enum class InputProfile { Rec709, SLog3, Hlg }
enum class SignalFormat { Auto, Bt709Legal, Bt709Full, Bt601Full }
enum class AspectGuide(val ratio: Float?, val label: String) {
    None(null, "None"), Scope(2.39f, "2.39:1"), Flat(1.85f, "1.85:1"), Wide(2.0f, "2:1"),
    FourThree(4f / 3f, "4:3"), Square(1f, "1:1"), FourFive(0.8f, "4:5"), Vertical(0.5625f, "9:16"),
    // --- Phase 09 ---
    Dci(256f / 135f, "1.90:1"), Academy(1.66f, "1.66:1"),
    /** Ratio from [MonitorSettings.customAspect]. */
    Custom(null, "Custom")
}
/** Which channels the RGB histogram shows. */
enum class HistogramChannels { RGB, RED, GREEN, BLUE }
enum class GridType { Off, Thirds, Quarters, Crosshair, Square, Custom }
/** Safe-area frames: Classic = 90 % action / 80 % title; Modern = 93 % / 90 % (SMPTE ST 2046-1). */
enum class SafeAreaPreset { Classic, Modern }
/** Live view layout: whole frame letterboxed (Fit) or cropped to fill the screen (Fill). */
enum class PreviewLayout { Fit, Fill }
/** What the scopes and exposure tools measure: the displayed image (after LUT / log curve) or the camera signal. */
enum class ScopesSource { Display, Signal }
enum class ScopeMode { LUMA, RGB_OVERLAY, RGB_PARADE, RED, GREEN, BLUE }
/** Waveform graticule: percent of full scale or 8-bit code values (same signal, different labels). */
enum class WaveformScale { PERCENT, CODE8 }
/** Where the scopes dock sits on the Monitor screen. */
enum class ScopePosition { BottomStart, BottomEnd, TopStart, TopEnd }
/** Scope panel size. */
enum class ScopeSize(val factor: Float) { Small(0.8f), Medium(1f), Large(1.35f) }

data class MonitorSettings(
    // --- fields stored by SCAI 0.3.0 (same JSON keys) ---
    val lutFile: String? = null,
    val lutIntensity: Float = 1f,
    /** bit 1 zebra, 2 false colour, 4 peaking (0.3.0 layout) */
    val tools: Int = 0,
    /** bit 1 histogram, 2 waveform, 4 vectorscope (0.3.0 layout) */
    val scopes: Int = 1,
    val profile: InputProfile = InputProfile.Rec709,
    val signal: SignalFormat = SignalFormat.Auto,
    val grid: Boolean = false,
    val safeAreas: Boolean = false,
    val centerMark: Boolean = false,
    val aspect: AspectGuide = AspectGuide.None,
    val extraRotation: Int = 0,
    val mirror: Boolean = false,
    // --- new in 0.4.0 ---
    val gridType: GridType = GridType.Thirds,
    /** Percent of full scale of the 8-bit preview; more than 100 % (possible until 0.7.1) never marks anything. */
    val zebraLevel: Int = 95,
    val zebraLowLevel: Int = 0,
    val peakingSensitivity: Float = 0.5f,
    val peakingColor: Int = 0xFFFF2D55.toInt(),
    val falseColorOpacity: Float = 1f,
    val scopeMode: ScopeMode = ScopeMode.LUMA,
    val scopeOpacity: Float = 0.85f,
    val exposureMeter: Boolean = false,
    val audioMeters: Boolean = false,
    val anamorphic: Float = 1f,
    val magnification: Float = 1f,
    val lutEnabled: Boolean = true,
    val showInfoBar: Boolean = true,
    // --- new in STEP 3 ---
    /** Master switch: hides every composition guide at once without losing the configuration. */
    val overlaysVisible: Boolean = true,
    val diagonals: Boolean = false,
    /** Columns/rows for the Custom grid; rows for the Square grid. */
    val gridCols: Int = 4,
    val gridRows: Int = 4,
    val guideOpacity: Float = 0.45f,
    val safeAreaPreset: SafeAreaPreset = SafeAreaPreset.Classic,
    val previewLayout: PreviewLayout = PreviewLayout.Fit,
    /** Touch-AF marker and camera-reported focus frames. */
    val focusIndicators: Boolean = true,
    // --- new in STEP 6 ---
    /** RGB histogram as its own tool (the luma histogram is [histogram]). */
    val rgbHistogram: Boolean = false,
    val scopesSource: ScopesSource = ScopesSource.Display,
    // --- new in Phase 09 ---
    /** Solid highlight / shadow clipping warning (separate from zebra stripes). */
    val clipWarning: Boolean = false,
    /** Highlight warning at or above this percent of full scale. */
    val highlightWarnLevel: Int = 98,
    /** Shadow warning at or below this percent of full scale (0 = off). */
    val shadowWarnLevel: Int = 2,
    /** Peaking marks only edge pixels that touch another edge pixel (drops isolated noise specks). */
    val peakingNoiseFilter: Boolean = true,
    val histogramChannels: HistogramChannels = HistogramChannels.RGB,
    /** Display sharpening amount, 0 = off. Applied to the displayed picture only, never to the tools. */
    val sharpen: Float = 0f,
    /** Colour of composition guides (ARGB, alpha from [guideOpacity]). */
    val guideColor: Int = 0xFFFFFFFF.toInt(),
    /** Width : height for [AspectGuide.Custom]. */
    val customAspect: Float = 2f,
    // --- new in Phase 10 ---
    val waveformScale: WaveformScale = WaveformScale.PERCENT,
    val scopePosition: ScopePosition = ScopePosition.BottomStart,
    val scopeSize: ScopeSize = ScopeSize.Medium,
    /** Vectorscope magnification (1 or 2): 2× spreads low-saturation (e.g. log) footage. */
    val vectorscopeZoom: Int = 1,
    /** Hue and saturation distribution panel (derived from the vectorscope data). */
    val hueSatPanel: Boolean = false,
    /** LUT before/after split view (left: before, right: after). */
    val lutCompare: Boolean = false,
) {
    /** Active aspect guide ratio, including the custom one (null = no guide). */
    val aspectRatio: Float? get() = if (aspect == AspectGuide.Custom) customAspect else aspect.ratio

    val zebra get() = tools and 1 != 0
    val falseColor get() = tools and 2 != 0
    val peaking get() = tools and 4 != 0
    val histogram get() = scopes and 1 != 0
    val waveform get() = scopes and 2 != 0
    val vectorscope get() = scopes and 4 != 0

    fun withTool(bit: Int, on: Boolean) = copy(tools = if (on) tools or bit else tools and bit.inv())
    fun withScope(bit: Int, on: Boolean) = copy(scopes = if (on) scopes or bit else scopes and bit.inv())

    fun toJson(): JSONObject = JSONObject()
        .put("lutFile", lutFile ?: JSONObject.NULL).put("lutIntensity", lutIntensity.toDouble())
        .put("tools", tools).put("scopes", scopes).put("profile", profile.name).put("signal", signal.name)
        .put("grid", grid).put("safeAreas", safeAreas).put("centerMark", centerMark)
        .put("aspect", aspect.name).put("extraRotation", extraRotation).put("mirror", mirror)
        .put("gridType", gridType.name).put("zebraLevel", zebraLevel).put("zebraLowLevel", zebraLowLevel)
        .put("peakingSensitivity", peakingSensitivity.toDouble()).put("peakingColor", peakingColor)
        .put("falseColorOpacity", falseColorOpacity.toDouble()).put("scopeMode", scopeMode.name)
        .put("scopeOpacity", scopeOpacity.toDouble()).put("exposureMeter", exposureMeter)
        .put("audioMeters", audioMeters).put("anamorphic", anamorphic.toDouble())
        .put("lutEnabled", lutEnabled).put("showInfoBar", showInfoBar)
        .put("overlaysVisible", overlaysVisible).put("diagonals", diagonals).put("gridCols", gridCols).put("gridRows", gridRows)
        .put("guideOpacity", guideOpacity.toDouble()).put("safeAreaPreset", safeAreaPreset.name)
        .put("previewLayout", previewLayout.name).put("focusIndicators", focusIndicators)
        .put("rgbHistogram", rgbHistogram).put("scopesSource", scopesSource.name)
        .put("clipWarning", clipWarning).put("highlightWarnLevel", highlightWarnLevel).put("shadowWarnLevel", shadowWarnLevel)
        .put("peakingNoiseFilter", peakingNoiseFilter).put("histogramChannels", histogramChannels.name)
        .put("sharpen", sharpen.toDouble()).put("guideColor", guideColor).put("customAspect", customAspect.toDouble())
        .put("waveformScale", waveformScale.name).put("scopePosition", scopePosition.name).put("scopeSize", scopeSize.name)
        .put("vectorscopeZoom", vectorscopeZoom).put("hueSatPanel", hueSatPanel).put("lutCompare", lutCompare)

    companion object {
        private inline fun <reified E : Enum<E>> enumOr(name: String?, def: E): E =
            enumValues<E>().firstOrNull { it.name == name } ?: def

        fun fromJson(o: JSONObject): MonitorSettings = MonitorSettings(
            lutFile = if (o.isNull("lutFile")) null else o.optString("lutFile").ifEmpty { null },
            lutIntensity = o.optDouble("lutIntensity", 1.0).toFloat().coerceIn(0f, 1f),
            tools = o.optInt("tools", 0),
            scopes = o.optInt("scopes", 1),
            profile = enumOr(o.optString("profile"), InputProfile.Rec709),
            signal = enumOr(o.optString("signal"), SignalFormat.Auto),
            grid = o.optBoolean("grid"),
            safeAreas = o.optBoolean("safeAreas"),
            centerMark = o.optBoolean("centerMark"),
            aspect = enumOr(o.optString("aspect"), AspectGuide.None),
            extraRotation = Math.floorMod(o.optInt("extraRotation", 0), 4),
            mirror = o.optBoolean("mirror"),
            gridType = enumOr(o.optString("gridType"), GridType.Thirds),
            zebraLevel = o.optInt("zebraLevel", 95).coerceIn(50, 100),
            zebraLowLevel = o.optInt("zebraLowLevel", 0).coerceIn(0, 100),
            peakingSensitivity = o.optDouble("peakingSensitivity", 0.5).toFloat().coerceIn(0f, 1f),
            peakingColor = o.optInt("peakingColor", 0xFFFF2D55.toInt()),
            falseColorOpacity = o.optDouble("falseColorOpacity", 1.0).toFloat().coerceIn(0.2f, 1f),
            scopeMode = enumOr(o.optString("scopeMode"), ScopeMode.LUMA),
            scopeOpacity = o.optDouble("scopeOpacity", 0.85).toFloat().coerceIn(0.3f, 1f),
            exposureMeter = o.optBoolean("exposureMeter"),
            audioMeters = o.optBoolean("audioMeters"),
            anamorphic = o.optDouble("anamorphic", 1.0).toFloat().coerceIn(1f, 2f),
            lutEnabled = o.optBoolean("lutEnabled", true),
            showInfoBar = o.optBoolean("showInfoBar", true),
            overlaysVisible = o.optBoolean("overlaysVisible", true),
            diagonals = o.optBoolean("diagonals", false),
            gridCols = o.optInt("gridCols", 4).coerceIn(2, 12),
            gridRows = o.optInt("gridRows", 4).coerceIn(2, 12),
            guideOpacity = o.optDouble("guideOpacity", 0.45).toFloat().coerceIn(0.15f, 1f),
            safeAreaPreset = enumOr(o.optString("safeAreaPreset"), SafeAreaPreset.Classic),
            previewLayout = enumOr(o.optString("previewLayout"), PreviewLayout.Fit),
            focusIndicators = o.optBoolean("focusIndicators", true),
            rgbHistogram = o.optBoolean("rgbHistogram", false),
            scopesSource = enumOr(o.optString("scopesSource"), ScopesSource.Display),
            clipWarning = o.optBoolean("clipWarning", false),
            highlightWarnLevel = o.optInt("highlightWarnLevel", 98).coerceIn(80, 100),
            shadowWarnLevel = o.optInt("shadowWarnLevel", 2).coerceIn(0, 20),
            peakingNoiseFilter = o.optBoolean("peakingNoiseFilter", true),
            histogramChannels = enumOr(o.optString("histogramChannels"), HistogramChannels.RGB),
            sharpen = o.optDouble("sharpen", 0.0).toFloat().coerceIn(0f, 1f),
            guideColor = o.optInt("guideColor", 0xFFFFFFFF.toInt()),
            customAspect = o.optDouble("customAspect", 2.0).toFloat().coerceIn(MIN_CUSTOM_ASPECT, MAX_CUSTOM_ASPECT),
            waveformScale = enumOr(o.optString("waveformScale"), WaveformScale.PERCENT),
            scopePosition = enumOr(o.optString("scopePosition"), ScopePosition.BottomStart),
            scopeSize = enumOr(o.optString("scopeSize"), ScopeSize.Medium),
            vectorscopeZoom = if (o.optInt("vectorscopeZoom", 1) == 2) 2 else 1,
            hueSatPanel = o.optBoolean("hueSatPanel", false),
            lutCompare = o.optBoolean("lutCompare", false),
        )

        const val MIN_CUSTOM_ASPECT = 0.5f
        const val MAX_CUSTOM_ASPECT = 3f
    }
}

/** Appearance of the app. Live View always keeps a black background so colours are judged correctly. */
enum class ThemeMode { SYSTEM, DARK, LIGHT }

data class InterfaceSettings(
    val theme: ThemeMode = ThemeMode.DARK,
    val reduceTransparency: Boolean = false,
    val reduceMotion: Boolean = false,
    val haptics: Boolean = true,
    val keepScreenOn: Boolean = true,
    /** 0 = solid, 1 = as designed, 2 = as clear as letters on it allow. The slider shows it as 0 to 100 %. */
    val glassIntensity: Float = 1f,
    val shutterSound: Boolean = false,
    val halfPressBeforeCapture: Boolean = true,
    /**
     * Phase 11: names of the camera settings on the monitor's exposure strip, in order (custom control
     * layout). Null = SCAI's default layout. A SCAI display preference only; it never changes the camera.
     */
    val stripLayout: List<String>? = null,
)

data class AppSettings(
    val language: String? = null,
    val processingWidth: Int = 960,
    val videoSource: String? = null,
    val monitor: MonitorSettings = MonitorSettings(),
    val transfer: TransferSettings = TransferSettings(),
    val ui: InterfaceSettings = InterfaceSettings(),
    val lastWifiHost: String? = null,
    val lastBleAddress: String? = null,
    val onboardingDone: Boolean = false,
    /** Asks Sony cameras for their newest protocol (3.00). Off: always 2.00, as before SCAI 0.8.0. */
    val newestProtocol: Boolean = true,
    /** Photo frames load Sony's own pictures of cameras and lenses from Sony's site. */
    val gearPictures: Boolean = true,
    /** The same for the lenses of SIGMA, TAMRON, VILTROX, ZEISS and ARRI: off until the person has read whose pictures they are. */
    val makerPictures: Boolean = false,
    /** How framed videos are saved. */
    val movie: MovieSettings = MovieSettings(),
)

/**
 * Settings persistence. Uses the same SharedPreferences files and keys as SCAI 0.3.0
 * ("scai_store": processing / source / monitor, "scai_language": language) so existing user
 * settings carry over, and adds new keys alongside them.
 */
class SettingsRepository(context: Context) {
    private val store: SharedPreferences = context.getSharedPreferences("scai_store", Context.MODE_PRIVATE)
    private val lang: SharedPreferences = context.getSharedPreferences("scai_language", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AppSettings> = _settings
    val current: AppSettings get() = _settings.value

    /** Stable PTP/IP GUID so cameras remember this phone after first pairing. */
    val installationGuid: UUID by lazy {
        store.getString("ptpip_guid", null)?.let { runCatching { UUID.fromString(it) }.getOrNull() }
            ?: UUID.randomUUID().also { store.edit().putString("ptpip_guid", it.toString()).apply() }
    }

    private fun load(): AppSettings {
        val processingRaw = store.getInt("processing", 960)
        val processing = when {
            processingRaw in listOf(640, 960, 1280) -> processingRaw
            processingRaw in 0..2 -> listOf(640, 960, 1280)[processingRaw]
            else -> 960
        }
        val monitor = store.getString("monitor", null)?.let { runCatching { MonitorSettings.fromJson(JSONObject(it)) }.getOrNull() }
            ?: MonitorSettings()
        val t = store.getString("v4.transfer", null)?.let { runCatching { JSONObject(it) }.getOrNull() }
        val transfer = if (t == null) TransferSettings() else TransferSettings(
            autoTransfer = t.optBoolean("autoTransfer", true),
            formatFilter = FormatFilter.entries.firstOrNull { it.name == t.optString("formatFilter") } ?: FormatFilter.ALL,
            size = TransferSize.entries.firstOrNull { it.name == t.optString("size") } ?: TransferSize.ORIGINAL,
            destination = StorageDestination.entries.firstOrNull { it.name == t.optString("destination") } ?: StorageDestination.GALLERY,
            albumName = t.optString("albumName", "SCAI").ifBlank { "SCAI" },
            folderUri = t.optString("folderUri").ifEmpty { null },
            folderLabel = t.optString("folderLabel").ifEmpty { null },
            cameraSaveTarget = CameraSaveTarget.entries.firstOrNull { it.name == t.optString("cameraSaveTarget") } ?: CameraSaveTarget.PHONE_AND_CARD,
            overWifi = t.optBoolean("overWifi", true),
            overUsb = t.optBoolean("overUsb", true),
            autoImportNewCardFiles = t.optBoolean("autoImportNewCardFiles", true),
            transferVideos = t.optBoolean("transferVideos", true),
            maxRetries = t.optInt("maxRetries", 3).coerceIn(0, 10),
            paused = t.optBoolean("paused", false),
            organizeByDate = t.optBoolean("organizeByDate", false),
        )
        val u = store.getString("v4.ui", null)?.let { runCatching { JSONObject(it) }.getOrNull() }
        val ui = if (u == null) InterfaceSettings() else InterfaceSettings(
            theme = ThemeMode.entries.firstOrNull { it.name == u.optString("theme") } ?: ThemeMode.DARK,
            reduceTransparency = u.optBoolean("reduceTransparency"),
            reduceMotion = u.optBoolean("reduceMotion"),
            haptics = u.optBoolean("haptics", true),
            keepScreenOn = u.optBoolean("keepScreenOn", true),
            glassIntensity = u.optDouble("glassIntensity", 1.0).toFloat().coerceIn(0f, 2f),
            shutterSound = u.optBoolean("shutterSound", false),
            halfPressBeforeCapture = u.optBoolean("halfPressBeforeCapture", true),
            stripLayout = u.optJSONArray("stripLayout")?.let { a -> List(a.length()) { a.optString(it) }.filter { it.isNotBlank() } },
        )
        return AppSettings(
            language = lang.getString("language", null),
            processingWidth = processing,
            videoSource = store.getString("source", null),
            monitor = monitor,
            transfer = transfer,
            ui = ui,
            lastWifiHost = store.getString("v4.lastWifiHost", null),
            lastBleAddress = store.getString("v4.lastBle", null),
            onboardingDone = store.getBoolean("v4.onboarding", false),
            newestProtocol = store.getBoolean("v4.newestProtocol", true),
            gearPictures = store.getBoolean("v5.gearPictures", true),
            makerPictures = store.getBoolean("v5.makerPictures", false),
            movie = store.getString("v5.movie", null)?.let { runCatching { MovieSettings.of(JSONObject(it)) }.getOrNull() } ?: MovieSettings(),
        )
    }

    fun updateMonitor(f: (MonitorSettings) -> MonitorSettings) {
        _settings.update { it.copy(monitor = f(it.monitor)) }
        store.edit().putString("monitor", current.monitor.toJson().toString()).apply()
    }

    fun updateTransfer(f: (TransferSettings) -> TransferSettings) {
        _settings.update { it.copy(transfer = f(it.transfer)) }
        val t = current.transfer
        store.edit().putString("v4.transfer", JSONObject()
            .put("autoTransfer", t.autoTransfer).put("formatFilter", t.formatFilter.name).put("size", t.size.name)
            .put("destination", t.destination.name).put("albumName", t.albumName)
            .put("folderUri", t.folderUri ?: "").put("folderLabel", t.folderLabel ?: "")
            .put("cameraSaveTarget", t.cameraSaveTarget.name).put("overWifi", t.overWifi).put("overUsb", t.overUsb)
            .put("autoImportNewCardFiles", t.autoImportNewCardFiles).put("transferVideos", t.transferVideos)
            .put("maxRetries", t.maxRetries).put("paused", t.paused).put("organizeByDate", t.organizeByDate).toString()).apply()
    }

    fun updateUi(f: (InterfaceSettings) -> InterfaceSettings) {
        _settings.update { it.copy(ui = f(it.ui)) }
        val u = current.ui
        store.edit().putString("v4.ui", JSONObject()
            .put("theme", u.theme.name)
            .put("reduceTransparency", u.reduceTransparency).put("reduceMotion", u.reduceMotion)
            .put("haptics", u.haptics).put("keepScreenOn", u.keepScreenOn)
            .put("glassIntensity", u.glassIntensity.toDouble()).put("shutterSound", u.shutterSound)
            .put("halfPressBeforeCapture", u.halfPressBeforeCapture)
            .apply { u.stripLayout?.let { put("stripLayout", org.json.JSONArray(it)) } }.toString()).apply()
    }

    fun setProcessingWidth(w: Int) {
        _settings.update { it.copy(processingWidth = w) }
        store.edit().putInt("processing", w).apply()
    }

    fun setVideoSource(id: String?) {
        _settings.update { it.copy(videoSource = id) }
        store.edit().putString("source", id).apply()
    }

    fun setLanguage(code: String?) {
        _settings.update { it.copy(language = code) }
        lang.edit().putString("language", code).commit()
    }

    fun setLastWifiHost(host: String?) {
        _settings.update { it.copy(lastWifiHost = host) }
        store.edit().putString("v4.lastWifiHost", host).apply()
    }

    fun setLastBle(address: String?) {
        _settings.update { it.copy(lastBleAddress = address) }
        store.edit().putString("v4.lastBle", address).apply()
    }

    fun setNewestProtocol(on: Boolean) {
        _settings.update { it.copy(newestProtocol = on) }
        store.edit().putBoolean("v4.newestProtocol", on).apply()
    }

    fun setGearPictures(on: Boolean) {
        _settings.update { it.copy(gearPictures = on) }
        store.edit().putBoolean("v5.gearPictures", on).apply()
    }

    fun setMakerPictures(on: Boolean) {
        _settings.update { it.copy(makerPictures = on) }
        store.edit().putBoolean("v5.makerPictures", on).apply()
    }

    /** The next video starts with these. Its bitrate and its pictures per second are its own matter. */
    fun setMovie(m: MovieSettings) {
        _settings.update { it.copy(movie = m.copy(mbps = null, fps = null)) }
        store.edit().putString("v5.movie", m.toJson().toString()).apply()
    }

    fun setOnboardingDone() {
        _settings.update { it.copy(onboardingDone = true) }
        store.edit().putBoolean("v4.onboarding", true).apply()
    }

    fun restoreMonitorDefaults() = updateMonitor { MonitorSettings(lutFile = it.lutFile) }

    companion object {
        /** Language preference as stored by 0.3.0 ("vi" or "en"); null = follow the device. */
        fun storedLanguage(context: Context): String? =
            context.getSharedPreferences("scai_language", Context.MODE_PRIVATE).getString("language", null)
                ?.takeIf { it == "vi" || it == "en" }

        /** The same context with SCAI's own language setting, for texts that Android shows (notification, crash report). */
        fun localized(base: Context): Context {
            val locale = java.util.Locale.forLanguageTag(storedLanguage(base) ?: return base)
            java.util.Locale.setDefault(locale)
            return base.createConfigurationContext(android.content.res.Configuration(base.resources.configuration).apply { setLocales(android.os.LocaleList(locale)) })
        }
    }
}
