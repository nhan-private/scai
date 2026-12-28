package app.scai.domain

import app.scai.core.camera.CameraProp
import app.scai.core.camera.Capability
import app.scai.core.camera.ControlDomain
import app.scai.core.camera.PropId
import app.scai.core.error.ErrorMapper
import app.scai.core.error.ErrorReporter
import app.scai.core.error.UserFacingException
import app.scai.core.log.ScaiLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Phase 11 preset system. A preset is a snapshot of the values the connected camera itself reported
 * (never values SCAI invents), saved on the phone. Applying one sends only values the camera offers
 * right now, one at a time, each confirmed by the camera's read-back; anything it does not offer is
 * skipped and listed, and a partial apply is reported as partial.
 *
 * SCAI ships no built-in presets and creates none by itself, so nothing ever changes the camera
 * unless the user applies a preset they saved.
 */
enum class PresetKind { PHOTO, VIDEO }

data class PresetValue(
    val propId: PropId,
    val code: String,
    /** Setting name as the camera session labelled it when saved. */
    val label: String,
    /** The camera's own value key (raw value for PTP). */
    val key: String,
    val valueLabel: String,
)

data class ShootingPreset(
    val id: String,
    val name: String,
    val kind: PresetKind,
    val values: List<PresetValue>,
    /** Camera model it was saved from ("" when unknown). Values are camera-specific keys. */
    val cameraModel: String,
    val createdAtMillis: Long,
)

enum class PlanStatus {
    /** Will be sent. */
    READY,
    /** The camera already reports this value: nothing is sent. */
    ALREADY,
    /** The camera does not report this setting now (other mode, other body, other connection). */
    NOT_REPORTED,
    /** Reported, but read-only right now. */
    READ_ONLY,
    /** Reported, but the saved value is not in the camera's current list. */
    NOT_OFFERED,
    /** The camera accepts only relative steps for this setting, so a saved value cannot be set directly. */
    STEP_ONLY,
}

data class PlanItem(val value: PresetValue, val status: PlanStatus, val currentLabel: String?)

data class PresetPlan(
    val preset: ShootingPreset,
    val items: List<PlanItem>,
    val connectedModel: String?,
    /** Why nothing can be applied now (not connected, recording, no property control); null = can apply. */
    val blockedReason: String?,
) {
    val modelMatches: Boolean get() = connectedModel != null && (preset.cameraModel.isBlank() || preset.cameraModel == connectedModel)
    val toSend: Int get() = items.count { it.status == PlanStatus.READY }
    val skipped: Int get() = items.count { it.status != PlanStatus.READY && it.status != PlanStatus.ALREADY }
}

enum class ApplyStatus { APPLIED, ALREADY, SKIPPED, FAILED }

data class ApplyItem(val value: PresetValue, val status: ApplyStatus, val detail: String?)

data class PresetResult(val preset: ShootingPreset, val items: List<ApplyItem>, val blockedReason: String? = null) {
    val applied: Int get() = items.count { it.status == ApplyStatus.APPLIED }
    val failed: Int get() = items.count { it.status == ApplyStatus.FAILED }
    val skipped: Int get() = items.count { it.status == ApplyStatus.SKIPPED }
    /** True only when every saved value is now on the camera (applied or already set). */
    val complete: Boolean get() = blockedReason == null && items.isNotEmpty() && items.all { it.status == ApplyStatus.APPLIED || it.status == ApplyStatus.ALREADY }
}

object Presets {
    /** Settings never stored in a preset: zoom position and who decides; save destination and postview size belong to the transfer path (Phase 08). */
    val EXCLUDED = setOf(PropId.ZOOM, PropId.OTHER, PropId.SAVE_DESTINATION, PropId.POSTVIEW_SIZE, PropId.CONTROL_PRIORITY)
    const val MAX_NAME = 40
    const val MAX_PRESETS = 50

    fun included(id: PropId, kind: PresetKind): Boolean = id !in EXCLUDED && when (kind) {
        PresetKind.PHOTO -> id.domain != ControlDomain.VIDEO
        PresetKind.VIDEO -> id.domain != ControlDomain.PHOTO
    }

    /**
     * Apply order: shooting/exposure mode first (it decides which other settings exist and are
     * writable), white-balance mode before Kelvin and shift, then the rest in saved order.
     */
    fun order(id: PropId): Int = when (id) {
        PropId.SHOOT_MODE -> 0
        PropId.EXPOSURE_MODE -> 1
        PropId.WHITE_BALANCE -> 2
        PropId.FOCUS_MODE -> 3
        PropId.ISO -> 4
        else -> 10
    }

    /** Snapshot of the writable settings the camera reports, for [kind]. */
    fun capture(name: String, kind: PresetKind, props: List<CameraProp>, model: String, now: Long = System.currentTimeMillis()): ShootingPreset {
        val values = props.filter { it.writable && !it.stepOnly && included(it.id, kind) && it.currentKey.isNotEmpty() }
            .filter { p -> p.options.isEmpty() || p.options.any { it.key == p.currentKey } }
            .distinctBy { it.code }
            .map { PresetValue(it.id, it.code, it.label, it.currentKey, it.valueLabel) }
        return ShootingPreset(UUID.randomUUID().toString(), name.trim().take(MAX_NAME), kind, values, model, now)
    }

    /**
     * The setting [v] was saved from, and its value the way this connection writes it. The same camera uses other codes and
     * numbers in Sony's older protocol (Movie M is 0x8053 there and 0x78053 in 3.00), so a preset saved in one is found in the
     * other by the setting and by the name of the value, and only when exactly one fits.
     */
    fun find(v: PresetValue, props: List<CameraProp>): Pair<CameraProp, String>? {
        val p = props.firstOrNull { it.code == v.code && it.id == v.propId } ?: props.filter { it.id == v.propId }.singleOrNull() ?: return null
        if (p.currentKey == v.key || p.options.any { it.key == v.key }) return p to v.key
        return p to (p.options.filter { it.label == v.valueLabel && !it.isCode }.singleOrNull()?.key ?: v.key)
    }

    fun planItem(v: PresetValue, props: List<CameraProp>): PlanItem {
        val (p, key) = find(v, props) ?: return PlanItem(v, PlanStatus.NOT_REPORTED, null)
        val status = when {
            p.currentKey == key -> PlanStatus.ALREADY
            !p.writable -> PlanStatus.READ_ONLY
            p.stepOnly -> PlanStatus.STEP_ONLY
            p.options.isNotEmpty() && p.options.none { it.key == key } -> PlanStatus.NOT_OFFERED
            p.options.isEmpty() && p.numericRange == null -> PlanStatus.NOT_OFFERED
            else -> PlanStatus.READY
        }
        return PlanItem(v, status, p.valueLabel)
    }

    fun plan(preset: ShootingPreset, props: List<CameraProp>, model: String?, blockedReason: String?): PresetPlan =
        PresetPlan(preset, preset.values.sortedBy { order(it.propId) }.map { planItem(it, props) }, model, blockedReason)

    fun reasonOf(s: PlanStatus): String = when (s) {
        PlanStatus.NOT_REPORTED -> "The camera does not report it in this mode or on this connection."
        PlanStatus.READ_ONLY -> "The camera does not allow changing it right now."
        PlanStatus.NOT_OFFERED -> "The camera does not offer the saved value now."
        PlanStatus.STEP_ONLY -> "The camera only changes it one step at a time."
        PlanStatus.READY, PlanStatus.ALREADY -> ""
    }

    fun toJson(list: List<ShootingPreset>): String = JSONObject().put("version", 1).put("presets", JSONArray().apply {
        for (p in list) put(JSONObject().put("id", p.id).put("name", p.name).put("kind", p.kind.name).put("model", p.cameraModel)
            .put("created", p.createdAtMillis).put("values", JSONArray().apply {
                for (v in p.values) put(JSONObject().put("prop", v.propId.name).put("code", v.code).put("label", v.label)
                    .put("key", v.key).put("valueLabel", v.valueLabel))
            }))
    }).toString()

    /** Parses saved presets; entries that cannot be read are dropped, never guessed. */
    fun fromJson(text: String): List<ShootingPreset> {
        val a = JSONObject(text).optJSONArray("presets") ?: return emptyList()
        return (0 until a.length()).mapNotNull { i ->
            runCatching {
                val o = a.getJSONObject(i)
                val vs = o.getJSONArray("values")
                ShootingPreset(o.getString("id"), o.getString("name"), PresetKind.valueOf(o.getString("kind")),
                    (0 until vs.length()).mapNotNull { j ->
                        val v = vs.getJSONObject(j)
                        val id = PropId.entries.firstOrNull { it.name == v.optString("prop") } ?: return@mapNotNull null
                        PresetValue(id, v.getString("code"), v.optString("label"), v.getString("key"), v.optString("valueLabel"))
                    }, o.optString("model"), o.optLong("created"))
            }.getOrNull()
        }
    }
}

/** presets.json in the app's private files; written to a temporary file then renamed, so a crash never leaves half a file. */
class PresetStore(private val file: File) {
    fun load(): List<ShootingPreset> {
        if (!file.exists()) return emptyList()
        return runCatching { Presets.fromJson(file.readText()) }.getOrElse {
            // Keep the unreadable file for diagnosis instead of overwriting it on the next save.
            runCatching { file.copyTo(File(file.parentFile, file.name + ".unreadable"), overwrite = true) }
            ScaiLog.w("Presets", "presets.json unreadable: ${it.message}")
            emptyList()
        }
    }

    fun save(list: List<ShootingPreset>) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(Presets.toJson(list))
        if (!tmp.renameTo(file)) { file.delete(); if (!tmp.renameTo(file)) throw UserFacingException("The preset could not be saved. Free some space on this phone, then try again.") }
    }
}

class PresetController(
    private val store: CameraStateStore,
    private val controls: CameraControlsController,
    private val presetStore: PresetStore,
    private val errors: ErrorReporter,
    private val scope: CoroutineScope,
) {
    private val _presets = MutableStateFlow<List<ShootingPreset>>(emptyList())
    val presets: StateFlow<List<ShootingPreset>> = _presets
    private val _applying = MutableStateFlow<String?>(null)
    /** Id of the preset being applied (one at a time). */
    val applying: StateFlow<String?> = _applying
    private val _lastResult = MutableStateFlow<PresetResult?>(null)
    val lastResult: StateFlow<PresetResult?> = _lastResult
    private val single = Mutex()
    private val io = Mutex()

    init { scope.launch(Dispatchers.IO) { _presets.value = presetStore.load() } }

    private fun model(): String? = store.state.value.session?.identity?.model

    /** Why a preset cannot be applied right now, or null. */
    fun blockedReason(): String? {
        val st = store.state.value
        return when {
            !st.connected -> "No camera connected"
            Capability.PROPERTY_CONTROL !in st.capabilities -> "Camera settings cannot be changed on this connection."
            st.status.recording -> "The camera is recording. Apply the preset after the recording ends."
            st.status.propertiesStale -> "The camera's settings could not be read. Wait a moment or reconnect, then try again."
            else -> null
        }
    }

    fun plan(preset: ShootingPreset): PresetPlan = Presets.plan(preset, store.state.value.properties, model(), blockedReason())

    /** Saves the camera's current values as a new preset. Returns null (and reports why) when there is nothing to save. */
    fun saveCurrent(name: String, kind: PresetKind): ShootingPreset? {
        val st = store.state.value
        val why = when {
            !st.connected -> "No camera connected"
            name.isBlank() -> "Enter a name"
            _presets.value.size >= Presets.MAX_PRESETS -> "You can keep up to ${Presets.MAX_PRESETS} presets. Delete one first."
            else -> null
        }
        if (why != null) { errors.report(IllegalStateException(why), "Save preset", TAG); return null }
        val p = Presets.capture(name, kind, st.properties, model().orEmpty())
        if (p.values.isEmpty()) {
            errors.report(IllegalStateException("The camera reports no settings that can be saved."), "Save preset", TAG)
            return null
        }
        mutate { it + p }
        return p
    }

    fun delete(id: String) = mutate { l -> l.filterNot { it.id == id } }

    fun rename(id: String, name: String) {
        val n = name.trim().take(Presets.MAX_NAME)
        if (n.isEmpty()) return
        mutate { l -> l.map { if (it.id == id) it.copy(name = n) else it } }
    }

    fun clearResult() { _lastResult.value = null }

    private fun mutate(f: (List<ShootingPreset>) -> List<ShootingPreset>) {
        scope.launch(Dispatchers.IO) {
            io.withLock {
                val next = f(_presets.value)
                runCatching { presetStore.save(next) }
                    .onSuccess { _presets.value = next }
                    .onFailure { errors.report(it, "Save preset", TAG) }
            }
        }
    }

    fun applyAsync(preset: ShootingPreset): Job = scope.launch { apply(preset) }

    /**
     * Applies [preset]: one setting at a time, each re-planned against the camera's latest report
     * (a mode change can add or remove settings), each confirmed by read-back. Stops sending if the
     * camera starts recording or disconnects; the rest is reported as skipped.
     */
    suspend fun apply(preset: ShootingPreset): PresetResult {
        if (!single.tryLock()) {
            return PresetResult(preset, emptyList(), "Another preset is still being applied.").also { _lastResult.value = it }
        }
        try {
            _applying.value = preset.id
            blockedReason()?.let { return PresetResult(preset, emptyList(), it).also { r -> _lastResult.value = r } }
            val out = ArrayList<ApplyItem>()
            for (v in preset.values.sortedBy { Presets.order(it.propId) }) {
                val stop = blockedReason()
                if (stop != null) { out += ApplyItem(v, ApplyStatus.SKIPPED, stop); continue }
                val item = Presets.planItem(v, store.state.value.properties)
                out += when (item.status) {
                    PlanStatus.ALREADY -> ApplyItem(v, ApplyStatus.ALREADY, null)
                    PlanStatus.READY -> {
                        try {
                            val (prop, key) = Presets.find(v, store.state.value.properties) ?: throw UserFacingException(Presets.reasonOf(PlanStatus.NOT_REPORTED))
                            controls.setVerifiedExclusive(prop, key)
                            ApplyItem(v, ApplyStatus.APPLIED, null)
                        } catch (c: CancellationException) {
                            throw c
                        } catch (t: Throwable) {
                            ScaiLog.w(TAG, "${v.label} not applied", t)
                            ApplyItem(v, ApplyStatus.FAILED, ErrorMapper.map(t).message)
                        }
                    }
                    else -> ApplyItem(v, ApplyStatus.SKIPPED, Presets.reasonOf(item.status))
                }
            }
            val r = PresetResult(preset, out)
            ScaiLog.i(TAG, "Preset '${preset.name}': applied ${r.applied}, already ${out.count { it.status == ApplyStatus.ALREADY }}, skipped ${r.skipped}, failed ${r.failed}")
            _lastResult.value = r
            return r
        } finally {
            _applying.value = null
            single.unlock()
        }
    }

    /** One-line summary for the diagnostics export. */
    fun report(): String {
        val r = _lastResult.value
        return "Presets: ${_presets.value.size} saved" + (r?.let { x ->
            " · last apply '${x.preset.name}': " + (x.blockedReason ?: "applied ${x.applied}, skipped ${x.skipped}, failed ${x.failed}" + if (x.complete) " (complete)" else " (partial)")
        } ?: "")
    }

    private companion object { const val TAG = "Presets" }
}
