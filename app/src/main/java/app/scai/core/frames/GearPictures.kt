package app.scai.core.frames

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.util.LruCache
import app.scai.core.error.UserFacingException
import app.scai.core.log.ScaiLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Where Sony shows a product on a white ground. The addresses are the ones that Sony's own product pages use; which code has a picture
 * was checked one by one (docs/PHOTO_FRAMES.md).
 */
object GearSource {
    const val SITE = "sony.jp"
    private const val PICTURES = "https://www.sony.jp/products/picture/"
    private const val SCENE7 = "https://sony.scene7.com/is/image/sonyglobalsolutions/"
    /** Products whose picture stands under the code of a kit or a colour. */
    private val NAMES = mapOf(
        "ILCE-7C" to "ILCE-7CL", "ILCE-6400" to "ILCE-6400X", "ILCE-6000" to "ILCE-6000Y", "ILME-FX2" to "ILME-FX2B", "ILME-FR7" to "ILME-FR7K",
        "FDR-X3000" to "fdr-x3000", "HDR-AS300" to "hdr-as300", "HDR-AS50" to "hdr-as50", "HDR-AS200V" to "hdr-as200v",
    )
    /** Too new for the first address; taken from the product pages, NOT VERIFIED by loading them. */
    private val NEWER = mapOf(
        "ILME-FX5" to "ILME-FX5B?\$S7Product$", "DSC-RX1RM3" to "DSC-RX1RM3_product_01?\$S7Product$", "DSC-RX10M5" to "DSC-RX10M5_product_01?\$S7Product$",
    )
    private val NONE = setOf("ZV-1A", "DSC-HX95", "DSC-HX80", "FDR-AX43A", "ILCA-68", "DSLR-A850", "SAL1855")

    /** Null for products that Sony shows no such picture of, and for lenses that are not Sony's. */
    fun address(gear: Gear): String? = when {
        gear.code in NONE || gear is Lens && !gear.code.startsWith("SEL") && !gear.code.startsWith("SAL") -> null
        gear.code in NEWER -> SCENE7 + NEWER[gear.code]
        else -> PICTURES + (NAMES[gear.code] ?: gear.code) + ".jpg"
    }
}

/** What is known about the picture of one product. */
sealed interface GearPicture {
    /** SCAI has not looked yet. */
    data object Unknown : GearPicture
    data object Loading : GearPicture
    /** On the phone; [parts] when Sony's picture shows more than one item or colour. */
    data class Ready(val parts: Int) : GearPicture
    /** Sony shows no picture that SCAI can use. */
    data object None : GearPicture
    data class Failed(val reason: String) : GearPicture
}

/**
 * Pictures of cameras and lenses for the frames, and the person's own pictures (a device, a logo, a portrait).
 *
 * Sony's product photos belong to Sony and are not part of SCAI. They are fetched only when the person asks for them, straight from
 * Sony's site to this phone, for private use, and stay in SCAI's own folder.
 */
class GearPictures(private val context: Context, private val open: (URL, Network?) -> HttpURLConnection = { u, n -> (n?.openConnection(u) ?: u.openConnection()) as HttpURLConnection }) : Pictures {
    private val home = File(context.filesDir, "frames")
    private val shop = File(home, "gear"); private val mine = File(home, "own"); private val chosen = File(home, "pictures.json")
    private val memory = object : LruCache<String, Bitmap>(24 * 1024 * 1024) { override fun sizeOf(key: String, value: Bitmap) = value.byteCount }
    private val few = Semaphore(3)
    private val underway = ConcurrentHashMap.newKeySet<String>()

    private val _states = MutableStateFlow<Map<String, GearPicture>>(emptyMap())
    val states: StateFlow<Map<String, GearPicture>> = _states
    /** Goes up whenever a frame may look different now. */
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version
    private val _own = MutableStateFlow<List<String>>(emptyList())
    /** Names of the person's own pictures, newest first. */
    val own: StateFlow<List<String>> = _own
    @Volatile private var choices: Map<String, String> = emptyMap()

    init {
        choices = runCatching { JSONObject(chosen.readText()).let { o -> o.keys().asSequence().associateWith { k -> o.getString(k) } } }.getOrDefault(emptyMap())
        _own.value = ownFiles()
    }

    private fun ownFiles() = mine.listFiles { f -> f.name.endsWith(".png") }.orEmpty().sortedByDescending { it.lastModified() }.map { it.name.removeSuffix(".png") }

    // ---- what a frame draws

    override fun of(gear: Gear): Bitmap? = when (val c = choice(gear)) {
        DRAWN -> null
        else -> if (c.startsWith(OWN)) own(c.removePrefix(OWN)) else part(gear, c.toIntOrNull() ?: 0) ?: part(gear, 0)
    }

    fun part(gear: Gear, index: Int): Bitmap? = load(File(shop, "${gear.code}.$index.png"))
    override fun own(name: String?): Bitmap? = name?.takeIf { n -> n.all { it.isLetterOrDigit() || it == '-' } }?.let { load(File(mine, "$it.png")) }

    private fun load(f: File): Bitmap? = memory.get(f.name) ?: (if (f.exists()) BitmapFactory.decodeFile(f.path) else null)?.also { memory.put(f.name, it) }

    /** "0", "1"… for a part of Sony's picture, [DRAWN] for SCAI's drawing, [OWN] + name for a picture of the person's own. */
    fun choice(gear: Gear): String = choices[gear.code] ?: "0"

    fun choose(gear: Gear, value: String) {
        choices = choices + (gear.code to value); saveChoices(); changed()
    }
    private fun saveChoices() { runCatching { home.mkdirs(); chosen.writeText(JSONObject(choices).toString()) } }
    private fun changed() { _version.update { it + 1 } }

    // ---- Sony's pictures

    fun state(gear: Gear): GearPicture = _states.value[gear.code] ?: look(gear)
    private fun look(gear: Gear): GearPicture {
        val n = generateSequence(0) { it + 1 }.takeWhile { File(shop, "${gear.code}.$it.png").exists() }.count()
        return if (n > 0) GearPicture.Ready(n) else if (GearSource.address(gear) == null) GearPicture.None else GearPicture.Unknown
    }

    /** Fetches the picture once; a product whose picture is there is left alone. */
    suspend fun fetch(gear: Gear, again: Boolean = false) {
        if (!underway.add(gear.code)) return
        try { few.withPermit { load(gear, again) } } finally { underway.remove(gear.code) }
    }

    private suspend fun load(gear: Gear, again: Boolean) {
        val now = look(gear); val known = _states.value[gear.code]
        if (now != GearPicture.Unknown) { set(gear, now); return }
        if (known == GearPicture.None || known is GearPicture.Failed && !again) return
        val address = GearSource.address(gear) ?: return
        set(gear, GearPicture.Loading)
        val result = withContext(Dispatchers.IO) {
            try {
                val bytes = internet { download(URL(address), it) }
                if (bytes == null) GearPicture.None else keep(gear, bytes)
            } catch (e: IOException) {
                ScaiLog.w("Frames", "Picture of ${gear.code}: ${e.javaClass.simpleName}: ${e.message}")
                GearPicture.Failed("No connection to Sony's site. Check the phone's internet connection, then try again.")
            } catch (e: Exception) {
                ScaiLog.w("Frames", "Picture of ${gear.code}: ${e.javaClass.simpleName}: ${e.message}")
                GearPicture.Failed("The picture could not be used.")
            }
        }
        set(gear, result); if (result is GearPicture.Ready) changed()
    }

    private fun set(gear: Gear, s: GearPicture) = _states.update { it + (gear.code to s) }

    private fun keep(gear: Gear, bytes: ByteArray): GearPicture {
        val b = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return GearPicture.Failed("The picture could not be used.")
        val parts = CutOut.of(b).ifEmpty { return GearPicture.None }
        shop.mkdirs()
        // The first part is written last: a stop in between leaves nothing that looks complete.
        parts.withIndex().reversed().forEach { (i, p) -> write(File(shop, "${gear.code}.$i.png"), p) }
        return GearPicture.Ready(parts.size)
    }

    private fun write(f: File, b: Bitmap) {
        val tmp = File(f.parentFile, f.name + ".tmp")
        val ok = tmp.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        if (!ok || !tmp.renameTo(f)) { tmp.delete(); throw IOException("could not write ${f.name}") }
        memory.remove(f.name)
    }

    /** The bytes of the picture, or null when the site has none under this address. */
    private fun download(url: URL, network: Network?): ByteArray? {
        val c = open(url, network)
        try {
            c.connectTimeout = 10_000; c.readTimeout = 15_000; c.instanceFollowRedirects = true
            when (c.responseCode) { 200 -> {}; 404, 410 -> return null; else -> throw IOException("HTTP ${c.responseCode}") }
            // A page instead of a picture: usually the sign-in page of a public Wi-Fi network.
            if (c.contentType?.startsWith("image/") != true) throw IOException("${c.contentType} instead of a picture")
            val out = ByteArrayOutputStream()
            c.inputStream.use { i -> val b = ByteArray(16 * 1024); while (true) { val n = i.read(b); if (n < 0) break; out.write(b, 0, n); if (out.size() > MOST) throw IOException("too large") } }
            return out.toByteArray()
        } finally { c.disconnect() }
    }

    /** While SCAI talks to a camera over Wi-Fi its connections go to the camera; pictures then come over another network, such as mobile data. */
    private suspend fun <T> internet(use: (Network?) -> T): T {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val bound = cm.boundNetworkForProcess
        if (bound == null || cm.getNetworkCapabilities(bound)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true) return use(null)
        val found = CompletableDeferred<Network>()
        val cb = object : ConnectivityManager.NetworkCallback() { override fun onAvailable(network: Network) { found.complete(network) } }
        cm.requestNetwork(NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(), cb)
        try { return use(withTimeoutOrNull(12_000) { found.await() } ?: throw IOException("no network with internet")) } finally { runCatching { cm.unregisterNetworkCallback(cb) } }
    }

    fun trimMemory() = memory.evictAll()

    /** Removes everything that was fetched; the person's own pictures stay. */
    fun forgetFetched() {
        shop.listFiles().orEmpty().forEach { it.delete() }; memory.evictAll(); _states.value = emptyMap()
        choices = choices.filterValues { it.startsWith(OWN) || it == DRAWN }; saveChoices(); changed()
    }

    // ---- the person's own pictures

    /** Takes a copy of [uri]; [cut] removes a plain white background. The name is what a style remembers. */
    fun add(uri: Uri, cut: Boolean): String {
        val b = runCatching {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { d, i, _ ->
                val f = FramePhoto.fits(i.size.width, i.size.height, OWN_SIZE)
                if (f < 1f) d.setTargetSize(max(1, (i.size.width * f).roundToInt()), max(1, (i.size.height * f).roundToInt()))
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }.getOrElse { throw UserFacingException(PhotoLoader.UNREADABLE) }
        val picture = if (cut && !hasHoles(b)) CutOut.of(b).firstOrNull() ?: b else b
        val name = UUID.randomUUID().toString()
        try { mine.mkdirs(); write(File(mine, "$name.png"), picture) } catch (_: IOException) { throw UserFacingException("The picture could not be saved. Free some space on this phone, then try again.") }
        _own.value = ownFiles().let { l -> listOf(name) + (l - name) }; changed()
        return name
    }

    /** A picture that is transparent in places has no background to remove. */
    private fun hasHoles(b: Bitmap): Boolean = b.hasAlpha() && listOf(0 to 0, b.width - 1 to 0, 0 to b.height - 1, b.width - 1 to b.height - 1).any { (x, y) -> b.getPixel(x, y) ushr 24 < 250 }

    fun remove(name: String) {
        File(mine, "$name.png").delete(); memory.remove("$name.png"); _own.value = ownFiles()
        choices = choices.filterValues { it != OWN + name }; saveChoices(); changed()
    }

    companion object {
        const val DRAWN = "drawn"; const val OWN = "own:"
        private const val MOST = 8_000_000; private const val OWN_SIZE = 1200
    }
}
