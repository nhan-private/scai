package app.scai.core.analysis

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File

data class LutInfo(val fileName: String, val title: String, val kind: String, val size: Int)

/** Imported .cube files, stored in filesDir/luts exactly as SCAI 0.3.0 did. */
class LutStore(private val context: Context) {
    private val dir = File(context.filesDir, "luts").apply { mkdirs() }
    private val _luts = MutableStateFlow<List<LutInfo>>(emptyList())
    val luts: StateFlow<List<LutInfo>> = _luts
    private var activeName: String? = null
    @Volatile var active: Lut? = null
        private set

    suspend fun refresh() = withContext(Dispatchers.IO) {
        _luts.value = dir.listFiles { f -> f.isFile && f.name.endsWith(".cube") }.orEmpty().sortedBy { it.name.lowercase() }
            .mapNotNull { f -> runCatching { Lut.parse(f.readBytes()) }.getOrNull()?.let { LutInfo(f.name, it.title.ifBlank { f.nameWithoutExtension }, it.kindLabel, it.size) } }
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
            refresh()
            LutInfo(name, lut.title.ifBlank { name.removeSuffix(".cube") }, lut.kindLabel, lut.size)
        }
    }

    suspend fun delete(fileName: String) = withContext(Dispatchers.IO) {
        File(dir, fileName).delete()
        if (activeName == fileName) { activeName = null; active = null }
        refresh()
    }
}
