package app.scai.core.frames

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.RectF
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
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Where Sony shows its products on a white ground, seen from the front and from behind. The addresses are the ones that Sony's own product
 * pages use; every name was checked one by one (docs/PHOTO_FRAMES.md). Other makers' lenses stand in [OtherLenses].
 */
object GearSource {
    private const val PICTURES = "https://www.sony.jp/products/picture/"
    private const val SCENE7 = "https://sony.scene7.com/is/image/sonyglobalsolutions/"

    /** The back of a camera and its display: left, top, right, bottom in pixels of Sony's picture. */
    class Back internal constructor(internal val name: String, internal val screen: IntArray)

    /** Large pictures that are transparent around the product. */
    private val CLEAR = setOf("ILCE-7M4", "ILCE-7SM3", "ILCE-6400", "ZV-E10", "ZV-1F", "SEL70200GM2", "SELP18105G", "SEL14F18GM", "SEL24F28G", "SEL35F14GM", "SEL40F25G", "SEL50F12GM")
    /** On the second server only. */
    private val SECOND = setOf("DSC-RX1RM3_product_01", "DSC-RX10M5_product_01")

    /** Products whose camera alone, without a lens, stands under another name than their code; further names are other colours. */
    private val NAMES = mapOf(
        "ILCE-7CM2" to listOf("ILCE-7CM2_B_front", "ILCE-7CM2_S_front"), "ILCE-7CR" to listOf("ILCE-7CR_B", "ILCE-7CR_S"), "ILCE-7C" to listOf("ILCE-7C_B", "ILCE-7C_S"),
        "ILCE-6400" to listOf("ILCE-6400", "ILCE-6400_S"), "ILCE-6100" to listOf("ILCE-6100_B", "ILCE-6100_W"), "ILCE-5000" to listOf("ILCE-5000L_B", "ILCE-5000L_S", "ILCE-5000L_W"), "ILCE-6000" to listOf("ILCE-6000_B", "ILCE-6000_S"),
        "ILME-FX3" to listOf("ILME-FX3A_02"), "ILME-FX3A" to listOf("ILME-FX3A_02", "ILME-FX3A"), "ILME-FX2" to listOf("ILME-FX2B"), "ILME-FX5" to listOf("ILME-FX5B"), "ILME-FR7" to listOf("ILME-FR7K"),
        "ZV-1" to listOf("ZV-1_Front", "ZV-1_white_front"), "ZV-1F" to listOf("ZV-1F", "ZV-1F_white_front"), "ZV-1M2" to listOf("ZV-1M2_black_white"),
        "DSC-RX1RM3" to listOf("DSC-RX1RM3_product_01"), "DSC-RX10M5" to listOf("DSC-RX10M5_product_01"),
        "MPC-3628" to listOf("VENICE2"), "MPC-2610" to listOf("BURANO"), "PXW-FX9" to listOf("PXW-FX9", "PXW-FX9_front"),
        "FDR-X3000" to listOf("fdr-x3000"), "HDR-AS300" to listOf("hdr-as300"), "HDR-AS50" to listOf("hdr-as50"), "HDR-AS200V" to listOf("hdr-as200v"),
    )
    /** Cameras with a handle, rods or a stand: the ground shows through their openings, too. */
    private val OPEN = setOf("ILME-FX6V", "ILME-FR7K", "VENICE2", "MPC-3610", "BURANO", "PXW-FX9", "PXW-FX9_front", "PXW-FS7M2", "PXW-FS7", "PXW-FS5M2", "PXW-FS5", "PMW-F55", "PMW-F5", "PMW-F3L", "NEX-FS700R", "NEX-FS100J")
    /** Pictures that show the shadow on the ground, with the row of pixels where it begins. */
    private val FLOOR = mapOf("VENICE2" to 440, "MPC-3610" to 463, "ILME-FR7K" to 503)
    private val NONE = setOf("ZV-1A", "DSC-HX95", "DSC-HX80", "FDR-AX43A", "ILCA-68", "DSLR-A850", "SAL1855")

    private fun b(name: String, l: Int, t: Int, r: Int, b: Int) = Back(name, intArrayOf(l, t, r, b))
    /**
     * Where the display lies was measured in each picture. Sony shows no back of the FX30; it has the same housing as the FX3
     * (Sony's drawings give the same 129.7 x 77.8 x 84.5 mm for both), whose back carries no model name.
     */
    private val BACKS = mapOf(
        "ILCE-1M2" to b("ILCE-1M2_rear", 122, 207, 373, 374), "ILCE-1" to b("ILCE-1_rear", 140, 211, 364, 379), "ILCE-9M3" to b("ILCE-9M3_rear", 124, 208, 372, 375),
        "ILCE-9M2" to b("ILCE-9M2_rear", 139, 206, 366, 377), "ILCE-9" to b("ILCE-9_rear", 140, 211, 365, 381), "ILCE-7RM6" to b("ILCE-7RM6_rear", 121, 207, 370, 375),
        "ILCE-7RM5" to b("ILCE-7RM5_rear", 122, 209, 371, 374), "ILCE-7RM4A" to b("ILCE-7RM4A_rear", 142, 212, 364, 379), "ILCE-7RM4" to b("ILCE-7RM4_rear", 141, 211, 365, 379),
        "ILCE-7M5" to b("ILCE-7M5_rear", 121, 206, 376, 376), "ILCE-7M4" to b("ILCE-7M4_rear", 133, 222, 368, 379), "ILCE-7M3" to b("ILCE-7M3_rear", 143, 213, 368, 381),
        "ILCE-7SM3" to b("ILCE-7SM3_rear", 141, 221, 365, 390), "ILCE-7" to b("ILCE-7_rear", 144, 248, 442, 469), "ILCE-7R" to b("ILCE-7R_rear", 144, 247, 442, 468),
        "ILCE-7CM2" to b("ILCE-7CM2_S_rear", 153, 191, 382, 344), "ILCE-7CR" to b("ILCE-7CR_B_rear", 151, 192, 380, 343), "ILCE-7C" to b("ILCE-7C_rear", 151, 179, 374, 346),
        "ILCE-6700" to b("ILCE-6700_rear", 158, 190, 391, 345), "ILCE-6600" to b("ILCE-6600_rear", 116, 199, 364, 342),
        "ILME-FX5" to b("ILME-FX5B_rear", 127, 195, 415, 358), "ILME-FX3" to b("ILME-FX3A_06", 135, 174, 368, 351), "ILME-FX30" to b("ILME-FX3A_06", 135, 174, 368, 351), "ILME-FX2" to b("ILME-FX2B_05", 138, 208, 376, 367),
        "ZV-E1" to b("ZV-E1_rear", 132, 164, 402, 344), "ZV-E10M2" to b("ZV-E10M2_rear", 148, 175, 410, 348), "ZV-E10" to b("ZV-E10_rear", 149, 155, 399, 343), "ZV-1M2" to b("ZV-1M2_black_rear_jammer", 155, 205, 430, 412),
        "DSC-RX1RM2" to b("DSC-RX1RM2_rear", 94, 153, 395, 380), "DSC-RX0M2" to b("DSC-RX0M2_rear", 250, 155, 461, 315), "DSC-RX10M4" to b("DSC-RX10M4_rear", 147, 211, 373, 382),
    )

    /** Names of Sony's pictures of a product from the front, one for each colour; empty for products that Sony shows no such picture of and for lenses that are not Sony's. */
    internal fun looks(gear: Gear): List<String> = when {
        gear.maker != Maker.SONY || gear.code in NONE -> emptyList()
        else -> NAMES[gear.code] ?: listOf(gear.code)
    }
    fun back(gear: Gear): Back? = BACKS[gear.code]
    /** Whether the maker shows a picture that a frame can use. */
    fun exists(gear: Gear): Boolean = looks(gear).isNotEmpty() || OtherLenses.shots(gear.pictured).isNotEmpty()

    /** The products of Sony's picture [name] without its white ground. */
    internal fun cut(name: String, picture: Bitmap): List<CutOut.Part> = CutOut.of(picture, FLOOR[name] ?: picture.height, name in OPEN, rings = !name.startsWith("SEL") && !name.startsWith("SAL"))

    /** Where a picture lies, best first: most of them stand on both of Sony's servers. */
    internal fun addresses(name: String): List<String> = listOf("$PICTURES$name.jpg", "$SCENE7$name?fmt=png-alpha&scl=1").let { l -> when (name) { in SECOND -> l.drop(1); in CLEAR -> l.reversed(); else -> l } }
}

/** What is known about the picture of one product. */
sealed interface GearPicture {
    /** SCAI has not looked yet. */
    data object Unknown : GearPicture
    data object Loading : GearPicture
    /** On the phone; [parts] when the maker shows the product in more than one colour. */
    data class Ready(val parts: Int) : GearPicture
    /** The maker shows no picture that SCAI can use. */
    data object None : GearPicture
    data class Failed(val reason: String, internal val at: Long = System.nanoTime()) : GearPicture
}

/**
 * Pictures of cameras and lenses for the frames, and the person's own pictures (a device, a logo, a portrait).
 *
 * Product photos belong to their makers and are not part of SCAI. The phone loads them straight from the maker's site when a frame shows that
 * camera or lens, for private use, and keeps them in SCAI's own folder; two switches in Settings decide about it, one for Sony's pictures and
 * one, off until the person agrees, for those of the other makers.
 */
class GearPictures(private val context: Context, private val open: (URL, Network?) -> HttpURLConnection = { u, n -> web(u, n) }) : Pictures {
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

    override fun of(gear: Gear): Bitmap? = choice(gear).let { c -> if (c.startsWith(OWN)) own(c.removePrefix(OWN)) else part(gear, c.toIntOrNull() ?: 0) } ?: part(gear, 0)

    override fun back(gear: Gear): Back? {
        val name = GearSource.back(gear)?.name ?: return null; val b = load(File(shop, "$name.back.png")) ?: return null
        val s = screens.getOrPut(name) { runCatching { File(shop, "$name.back.txt").readText().split(' ').map { it.toFloat() }.let { (l, t, r, e) -> RectF(l, t, r, e) } }.getOrNull() ?: return null }
        return Back(b, s)
    }
    private val screens = ConcurrentHashMap<String, RectF>()

    fun part(gear: Gear, index: Int): Bitmap? = load(File(shop, "${gear.pictured}.$index.png"))
    override fun own(name: String?): Bitmap? = name?.takeIf { n -> n.all { it.isLetterOrDigit() || it == '-' } }?.let { load(File(mine, "$it.png")) }

    private fun load(f: File): Bitmap? = memory.get(f.name) ?: (if (f.exists()) BitmapFactory.decodeFile(f.path) else null)?.also { memory.put(f.name, it) }

    /** "0", "1"… for one of the colours that the maker shows, [OWN] + name for a picture of the person's own. */
    fun choice(gear: Gear): String = choices[gear.code] ?: "0"

    fun choose(gear: Gear, value: String) {
        choices = choices + (gear.code to value); saveChoices(); changed(gear.code)
    }
    private fun saveChoices() { runCatching { home.mkdirs(); chosen.writeText(JSONObject(choices).toString()) } }
    private fun changed(what: String? = null) { if (what == null) all.incrementAndGet() else stamps.merge(what, 1, Int::plus); _version.update { it + 1 } }
    private val stamps = ConcurrentHashMap<String, Int>(); private val all = AtomicInteger()
    /** Changes when a picture of [gear] changes: a frame that shows other gear does not have to be drawn again. */
    fun stamp(gear: Gear?, other: Gear? = null): String = listOf(gear, other).joinToString("-", "${all.get()}:") { g -> if (g == null) "" else "${stamps[g.code] ?: 0}.${stamps[g.pictured] ?: 0}.${GearSource.back(g)?.let { stamps[it.name] } ?: 0}" }

    // ---- the makers' pictures

    fun state(gear: Gear): GearPicture = _states.value[gear.pictured] ?: look(gear)
    private fun look(gear: Gear): GearPicture {
        val n = generateSequence(0) { it + 1 }.takeWhile { File(shop, "${gear.pictured}.$it.png").exists() }.count()
        return if (n > 0) GearPicture.Ready(n) else if (!GearSource.exists(gear)) GearPicture.None else GearPicture.Unknown
    }

    /** Loads what a frame shows of [gear], once: the picture from the front and, with [back], the one from behind. */
    suspend fun fetch(gear: Gear, again: Boolean = false, back: Boolean = false) {
        if (underway.add(gear.pictured)) try { few.withPermit { load(gear, again) } } finally { underway.remove(gear.pictured) }
        val b = if (back) GearSource.back(gear) else null
        if (b != null && underway.add(b.name)) try { few.withPermit { load(b, again) } } finally { underway.remove(b.name) }
    }

    private suspend fun load(gear: Gear, again: Boolean) {
        val now = look(gear); val known = _states.value[gear.pictured]
        if (now != GearPicture.Unknown) { set(gear, now); return }
        if (!wanted(known, again)) return
        set(gear, GearPicture.Loading)
        val result = tried(gear.pictured) {
            // Every colour is a picture of its own; one that is missing does not cost the others.
            val parts = GearSource.looks(gear).flatMap { n -> get(GearSource.addresses(n))?.let { cut(n, it) }.orEmpty() } + OtherLenses.shots(gear.pictured).mapNotNull { s -> get(listOf(s.address))?.let { cut(s, it) } }
            if (parts.isEmpty()) GearPicture.None else { store(gear.pictured, parts.map { limited(it.bitmap()) }); GearPicture.Ready(parts.size) }
        }
        set(gear, result); if (result is GearPicture.Ready) changed(gear.pictured)
    }
    /** After a failure the next try waits a little, unless the person asks for it. */
    private fun wanted(known: GearPicture?, again: Boolean) = again || known != GearPicture.None && (known !is GearPicture.Failed || System.nanoTime() - known.at > 20_000_000_000)

    private suspend fun load(back: GearSource.Back, again: Boolean) {
        val known = _states.value[back.name]
        if (File(shop, "${back.name}.back.png").exists() || !wanted(known, again)) return
        val result = tried(back.name) {
            val p = get(GearSource.addresses(back.name))?.let(::decode)?.let(CutOut::of)?.firstOrNull()
            if (p == null) GearPicture.None else {
                val s = back.screen; shop.mkdirs()
                File(shop, "${back.name}.back.txt").writeText("${(s[0] - p.x) / p.width.toFloat()} ${(s[1] - p.y) / p.height.toFloat()} ${(s[2] - p.x) / p.width.toFloat()} ${(s[3] - p.y) / p.height.toFloat()}")
                screens.remove(back.name); write(File(shop, "${back.name}.back.png"), p.bitmap()); GearPicture.Ready(1)
            }
        }
        _states.update { it + (back.name to result) }; if (result is GearPicture.Ready) changed(back.name)
    }

    private suspend fun tried(what: String, f: suspend () -> GearPicture): GearPicture = withContext(Dispatchers.IO) {
        try { f() } catch (e: IOException) {
            ScaiLog.w("Frames", "Picture of $what: ${e.javaClass.simpleName}: ${e.message}")
            GearPicture.Failed("The picture could not be loaded. Check the phone's internet connection, then try again.")
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
            ScaiLog.w("Frames", "Picture of $what: ${e.javaClass.simpleName}: ${e.message}")
            GearPicture.Failed("The picture could not be used.")
        }
    }

    private fun set(gear: Gear, s: GearPicture) = _states.update { it + (gear.pictured to s) }

    private fun decode(bytes: ByteArray): Bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: throw IllegalArgumentException("not a picture")
    private fun cut(name: String, bytes: ByteArray): List<CutOut.Part> = decode(bytes).let { b -> if (hasHoles(b)) listOfNotNull(CutOut.trimmed(b)) else GearSource.cut(name, b) }
    private fun cut(shot: Shot, bytes: ByteArray): CutOut.Part? = decode(bytes).let { b -> if (hasHoles(b)) CutOut.trimmed(b) else if (shot.outline != null) CutOut.inside(b, shot.outline, shot.veil) else CutOut.of(b, veil = shot.veil).firstOrNull() }
    /** Large enough for any frame and no larger: some makers show their lenses 3000 pixels wide. */
    private fun limited(b: Bitmap): Bitmap = FramePhoto.fits(b.width, b.height, LARGEST).let { f -> if (f >= 1f) b else Raster.sized(b, max(1, (b.width * f).roundToInt()), max(1, (b.height * f).roundToInt())) }

    private fun store(code: String, parts: List<Bitmap>) {
        shop.mkdirs()
        // The first part is written last: a stop in between leaves nothing that looks complete.
        parts.withIndex().reversed().forEach { (i, p) -> write(File(shop, "$code.$i.png"), p) }
    }

    private fun write(f: File, b: Bitmap) {
        val tmp = File(f.parentFile, f.name + ".tmp")
        val ok = tmp.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        if (!ok || !tmp.renameTo(f)) { tmp.delete(); throw IOException("could not write ${f.name}") }
        memory.remove(f.name)
    }

    /** The picture from the first of the [addresses] that has it; null when none does. */
    private suspend fun get(addresses: List<String>): ByteArray? {
        var trouble: IOException? = null
        for (a in addresses) try { internet { download(URL(a), it) }?.let { return it } } catch (e: IOException) { trouble = e }
        trouble?.let { throw it }; return null
    }

    /** The bytes of the picture, or null when the site has none under this address. */
    private fun download(url: URL, network: Network?): ByteArray? {
        val c = open(url, network)
        try {
            c.connectTimeout = 10_000; c.readTimeout = 15_000; c.instanceFollowRedirects = true
            when (c.responseCode) { 200 -> {}; 403, 404, 410 -> return null; else -> throw IOException("HTTP ${c.responseCode}") }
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
        shop.listFiles().orEmpty().forEach { it.delete() }; memory.evictAll(); screens.clear(); _states.value = emptyMap()
        choices = choices.filterValues { it.startsWith(OWN) }; saveChoices(); changed()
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
        val picture = if (cut && !hasHoles(b)) CutOut.of(b).firstOrNull()?.bitmap() ?: b else b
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
        const val OWN = "own:"
        /** The way to the makers' sites; tests put their own in its place. */
        internal var web: (URL, Network?) -> HttpURLConnection = { u, n -> (n?.openConnection(u) ?: u.openConnection()) as HttpURLConnection }
        private const val MOST = 8_000_000; private const val OWN_SIZE = 1200; private const val LARGEST = 1600
    }
}
