package app.scai.core.analysis

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File

/**
 * One LUT in the library. [title] is the name shown (the user's name if renamed, else the file's TITLE,
 * else the file name). The stored file itself is never modified by rename / favourite / category.
 */
data class LutInfo(
    val fileName: String,
    val title: String,
    val kind: String,
    val size: Int,
    val favorite: Boolean = false,
    val category: String = "",
    /** TITLE inside the .cube file ("" when absent). */
    val fileTitle: String = "",
    val bytes: Long = 0,
    val importedAtMillis: Long = 0,
    val domainLow: List<Float> = listOf(0f, 0f, 0f),
    val domainHigh: List<Float> = listOf(1f, 1f, 1f),
) {
    /** True when [query] matches the name, file name, file title or category (case-insensitive). */
    fun matches(query: String): Boolean {
        val q = query.trim()
        return q.isEmpty() || listOf(title, fileName, fileTitle, category).any { it.contains(q, ignoreCase = true) }
    }
}

/**
 * Imported .cube files, stored in filesDir/luts exactly as SCAI 0.3.0 did. These are SCAI's own copies:
 * the file the user picked is only read, never changed or deleted.
 *
 * Library data (Phase 10: display name, favourite, category, import time) lives in luts/library.json,
 * next to the files; a missing or damaged library file only loses those extras, never a LUT.
 */
class LutStore(private val context: Context) {
    private val dir = File(context.filesDir, "luts").apply { mkdirs() }
    private val libraryFile = File(dir, "library.json")
    private data class Meta(val name: String? = null, val favorite: Boolean = false, val category: String = "", val imported: Long = 0)
    private val _luts = MutableStateFlow<List<LutInfo>>(emptyList())
    val luts: StateFlow<List<LutInfo>> = _luts
    private var activeName: String? = null
    @Volatile var active: Lut? = null
        private set

    private fun readMeta(): MutableMap<String, Meta> = runCatching {
        val o = org.json.JSONObject(libraryFile.readText())
        o.keys().asSequence().associateWith { k ->
            val m = o.getJSONObject(k)
            Meta(m.optString("name").ifBlank { null }, m.optBoolean("favorite"), m.optString("category").trim(), m.optLong("imported"))
        }.toMutableMap()
    }.getOrDefault(mutableMapOf())

    private fun writeMeta(meta: Map<String, Meta>) {
        val o = org.json.JSONObject()
        meta.forEach { (k, m) ->
            o.put(k, org.json.JSONObject().put("name", m.name ?: "").put("favorite", m.favorite).put("category", m.category).put("imported", m.imported))
        }
        // Write-then-rename so a crash never leaves a half-written library file.
        val tmp = File(dir, "library.json.tmp")
        tmp.writeText(o.toString())
        if (!tmp.renameTo(libraryFile)) { libraryFile.writeText(o.toString()); tmp.delete() }
    }

    /** Favourites first, then by name. */
    suspend fun refresh() = withContext(Dispatchers.IO) {
        val meta = readMeta()
        _luts.value = dir.listFiles { f -> f.isFile && f.name.endsWith(".cube") }.orEmpty()
            .mapNotNull { f ->
                runCatching { Lut.parse(f.readBytes()) }.getOrNull()?.let { lut ->
                    val m = meta[f.name] ?: Meta()
                    LutInfo(f.name, m.name ?: lut.title.ifBlank { f.nameWithoutExtension }, lut.kindLabel, lut.size, m.favorite, m.category,
                        lut.title, f.length(), if (m.imported > 0) m.imported else f.lastModified(), lut.domainLow, lut.domainHigh)
                }
            }
            .sortedWith(compareBy<LutInfo>({ !it.favorite }, { it.title.lowercase() }, { it.fileName }))
    }

    private suspend fun updateMeta(fileName: String, change: (Meta) -> Meta) = withContext(Dispatchers.IO) {
        if (!File(dir, fileName).exists()) return@withContext
        val meta = readMeta()
        meta[fileName] = change(meta[fileName] ?: Meta())
        writeMeta(meta)
        refresh()
    }

    /** Shown name only; the stored file and its TITLE are unchanged. Blank = back to the file's own name. */
    suspend fun rename(fileName: String, name: String) = updateMeta(fileName) { it.copy(name = name.trim().take(MAX_NAME).ifBlank { null }) }

    suspend fun setFavorite(fileName: String, favorite: Boolean) = updateMeta(fileName) { it.copy(favorite = favorite) }

    suspend fun setCategory(fileName: String, category: String) = updateMeta(fileName) { it.copy(category = category.trim().take(MAX_NAME)) }

    /** Categories in use, sorted. */
    fun categories(): List<String> = luts.value.map { it.category }.filter { it.isNotBlank() }.distinct().sortedBy { it.lowercase() }

    /**
     * A small preview of [fileName] applied at full intensity to [base] (ARGB, w × h), or to SCAI's
     * reference chart when [base] is null. Returns the pixels, or null if the LUT cannot be read.
     */
    suspend fun preview(fileName: String, base: IntArray?, w: Int, h: Int, intensity: Float = 1f): IntArray? = withContext(Dispatchers.Default) {
        val lut = runCatching { Lut.parse(File(dir, fileName).readBytes()) }.getOrNull() ?: return@withContext null
        val px = base?.copyOf() ?: referenceChart(w, h)
        lut.apply(px, w * h, intensity.coerceIn(0f, 1f))
        px
    }

    suspend fun select(fileName: String?) = withContext(Dispatchers.IO) {
        if (fileName == activeName && (fileName == null || active != null)) return@withContext
        activeName = fileName
        active = fileName?.let { n -> File(dir, n).takeIf { it.exists() }?.let { runCatching { Lut.parse(it.readBytes()) }.getOrNull() } }
    }

    /** Validates then stores a LUT picked with the system file picker. */
    suspend fun import(uri: Uri): Result<LutInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf); if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > Lut.MAX_BYTES) throw LutException(LutErrorKind.TooLarge)
                }
                out.toByteArray()
            } ?: throw LutException(LutErrorKind.ReadFailed)
            val lut = Lut.parse(bytes)
            val display = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            } ?: "imported.cube"
            var name = display.replace(Regex("[^A-Za-z0-9 ._()-]"), "_").let { if (it.endsWith(".cube", true)) it else "$it.cube" }
            var i = 1
            while (File(dir, name).exists()) { name = display.substringBeforeLast('.') + " ($i).cube"; i++ }
            File(dir, name).writeBytes(bytes)
            val meta = readMeta(); meta[name] = Meta(imported = System.currentTimeMillis()); writeMeta(meta)
            refresh()
            LutInfo(name, lut.title.ifBlank { name.removeSuffix(".cube") }, lut.kindLabel, lut.size)
        }
    }

    /** Deletes SCAI's stored copy (the user's original file is not touched). */
    suspend fun delete(fileName: String) = withContext(Dispatchers.IO) {
        File(dir, fileName).delete()
        val meta = readMeta(); if (meta.remove(fileName) != null) writeMeta(meta)
        if (activeName == fileName) { activeName = null; active = null }
        refresh()
    }

    companion object {
        const val MAX_NAME = 60

        /**
         * Reference chart for LUT previews when no live frame exists: top half a grey ramp, bottom half
         * 75 % colour bars plus a skin-tone patch. Labelled as a reference chart in the UI.
         */
        fun referenceChart(w: Int, h: Int): IntArray = IntArray(w * h) { i ->
            val x = i % w; val y = i / w
            fun rgb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            if (y < h / 2) { val v = x * 255 / (w - 1).coerceAtLeast(1); rgb(v, v, v) }
            else {
                val bars = listOf(Triple(191, 191, 191), Triple(191, 191, 0), Triple(0, 191, 191), Triple(0, 191, 0),
                    Triple(191, 0, 191), Triple(191, 0, 0), Triple(0, 0, 191), Triple(224, 172, 138))
                val (r, g, b) = bars[(x * bars.size / w).coerceIn(0, bars.size - 1)]
                rgb(r, g, b)
            }
        }
    }
}
