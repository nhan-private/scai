package app.scai.domain

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.LruCache
import app.scai.core.error.ErrorMapper
import app.scai.core.error.ErrorReporter
import app.scai.core.error.UserFacingException
import app.scai.core.frames.FrameExporter
import app.scai.core.frames.FramePhoto
import app.scai.core.frames.FrameRenderer
import app.scai.core.frames.FrameStyle
import app.scai.core.frames.FrameTemplates
import app.scai.core.frames.Gear
import app.scai.core.frames.GearPictures
import app.scai.core.frames.Maker
import app.scai.core.frames.PhotoInfo
import app.scai.core.frames.PhotoLoader
import app.scai.core.frames.SamplePhoto
import app.scai.core.frames.Slot
import app.scai.core.log.ScaiLog
import app.scai.core.transfer.MediaWriter
import app.scai.settings.AppSettings
import app.scai.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.UUID

/** A style that the person saved under a name. */
data class FrameRecipe(val id: String, val name: String, val style: FrameStyle)

data class FrameMemory(
    val recipes: List<FrameRecipe> = emptyList(), val favorites: Set<String> = emptySet(),
    /** Written into every frame that shows the photographer. */
    val author: String = "", val avatar: String? = null,
    val last: FrameStyle? = null,
)

/** One JSON file; written beside the old one and then put in its place. */
class FrameStore(private val file: File) {
    fun load(): FrameMemory = if (!file.exists()) FrameMemory() else runCatching {
        val o = JSONObject(file.readText())
        val recipes = o.optJSONArray("recipes")?.let { a -> (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { r -> r.optJSONObject("style")?.let(FrameStyle::of)?.let { FrameRecipe(r.getString("id"), r.getString("name"), it) } } } }.orEmpty()
        val favorites = o.optJSONArray("favorites")?.let { a -> (0 until a.length()).map { a.optString(it) }.toSet() }.orEmpty()
        FrameMemory(recipes, favorites, o.optString("author"), o.optString("avatar").ifEmpty { null }, o.optJSONObject("last")?.let(FrameStyle::of))
    }.getOrElse {
        runCatching { file.copyTo(File(file.parentFile, file.name + ".unreadable"), overwrite = true) }
        ScaiLog.w("Frames", "frames.json unreadable: ${it.message}"); FrameMemory()
    }

    fun save(m: FrameMemory) {
        file.parentFile?.mkdirs()
        val o = JSONObject().put("recipes", JSONArray(m.recipes.map { JSONObject().put("id", it.id).put("name", it.name).put("style", it.style.toJson()) }))
            .put("favorites", JSONArray(m.favorites.toList())).put("author", m.author)
        m.avatar?.let { o.put("avatar", it) }; m.last?.let { o.put("last", it.toJson()) }
        val tmp = File(file.parentFile, file.name + ".tmp").apply { writeText(o.toString()) }
        if (!tmp.renameTo(file)) { file.delete(); if (!tmp.renameTo(file)) throw UserFacingException("The style could not be saved. Free some space on this phone, then try again.") }
    }
}

/** A photo in the editor; [info] holds the details once the person changed them. */
data class DraftPhoto(val uri: String, val name: String, val info: PhotoInfo? = null)

/** What the editor shows: the photos, which of them is on the screen, and one style for all of them. */
data class FrameDraft(val photos: List<DraftPhoto>, val current: Int, val style: FrameStyle) {
    val photo: DraftPhoto get() = photos[current.coerceIn(0, photos.lastIndex)]
}

sealed interface FrameSaving {
    data object Idle : FrameSaving
    data class Working(val done: Int, val all: Int) : FrameSaving
    data class Done(val saved: List<Uri>, val place: String, val smaller: Boolean, val failed: List<String>) : FrameSaving
}

/** Whether the person lets SCAI load pictures of this maker's products. */
fun AppSettings.loads(maker: Maker): Boolean = if (maker == Maker.SONY) gearPictures else makerPictures

/** Photo frames: what is being edited, the saved styles, and the way from a photo to a finished file. */
class FramesController(context: Context, private val settings: SettingsRepository, writer: MediaWriter, private val errors: ErrorReporter, private val scope: CoroutineScope, private val store: FrameStore = FrameStore(File(context.filesDir, "frames/frames.json")), val pictures: GearPictures = GearPictures(context), locale: () -> Locale = { Locale.US }) {
    val renderer = FrameRenderer(context, pictures, locale)
    val loader = PhotoLoader(context)
    private val exporter = FrameExporter(context, loader, renderer, writer) { settings.current.transfer }

    private val _memory = MutableStateFlow(FrameMemory()); val memory: StateFlow<FrameMemory> = _memory
    private val _draft = MutableStateFlow<FrameDraft?>(null)
    /** Null while no editor is open. */
    val draft: StateFlow<FrameDraft?> = _draft
    private val _trial = MutableStateFlow<List<DraftPhoto>>(emptyList())
    /** The person's photos in the gallery of frames; empty = SCAI's example pictures. */
    val trial: StateFlow<List<DraftPhoto>> = _trial
    private val _saving = MutableStateFlow<FrameSaving>(FrameSaving.Idle); val saving: StateFlow<FrameSaving> = _saving
    private val file = Mutex(); private val opening = Mutex()
    private var job: Job? = null
    private val ready = scope.launch(Dispatchers.IO) { val m = store.load(); _memory.value = m }

    /** Opened photos: about 7 MB each. */
    private val photos = LruCache<String, FramePhoto>(4)

    suspend fun photo(d: DraftPhoto): FramePhoto {
        val p = photos.get(d.uri) ?: opening.withLock { photos.get(d.uri) ?: withContext(Dispatchers.IO) { loader.open(Uri.parse(d.uri), d.name) }.also { photos.put(d.uri, it) } }
        return d.info?.let(p::with) ?: p
    }

    // ---- editor

    fun open(uris: List<Uri>, template: String? = null) {
        if (uris.isEmpty()) return
        scope.launch {
            ready.join()
            val list = withContext(Dispatchers.IO) { uris.distinct().take(MOST_PHOTOS).map { DraftPhoto(it.toString(), loader.name(it)) } }
            start(list, template)
        }
    }

    fun start(list: List<DraftPhoto>, template: String?) {
        if (list.isEmpty()) return
        val m = _memory.value
        val style = (template?.let { FrameTemplates[it].style() } ?: m.last ?: FrameTemplates.all.first().style()).let { s ->
            s.copy(texts = if (m.author.isNotBlank()) s.texts + (Slot.AUTHOR to m.author) else s.texts, avatar = s.avatar ?: m.avatar)
        }
        _saving.value = FrameSaving.Idle; _draft.value = FrameDraft(list, 0, style)
    }

    fun close() { val d = _draft.value ?: return; if (_saving.value is FrameSaving.Working) return; _draft.value = null; _saving.value = FrameSaving.Idle; remember { it.copy(last = d.style) } }

    fun edit(f: (FrameStyle) -> FrameStyle) = _draft.update { d -> d?.copy(style = f(d.style)) }

    /** Another frame with everything that still makes sense in it; sizes and ground go back to the design. */
    fun switchTo(template: String) = edit { s -> if (s.template == template) s else FrameStyle(template, hidden = s.hidden, texts = s.texts.filterKeys { it != Slot.TITLE && it != Slot.LINE }, ownMark = s.ownMark, ownDevice = s.ownDevice, avatar = s.avatar, mark = s.mark, ratio = s.ratio) }

    fun applyRecipe(r: FrameRecipe) = edit { r.style }

    fun show(index: Int) = _draft.update { d -> d?.copy(current = index.coerceIn(0, d.photos.lastIndex)) }
    fun addPhotos(uris: List<Uri>) {
        scope.launch {
            val more = withContext(Dispatchers.IO) { uris.map { DraftPhoto(it.toString(), loader.name(it)) } }
            _draft.update { d -> if (d == null) null else (d.photos + more).distinctBy { it.uri }.take(MOST_PHOTOS).let { l -> d.copy(photos = l, current = if (l.size > d.photos.size) d.photos.size else d.current) } }
        }
    }
    fun removePhoto(index: Int) = _draft.update { d ->
        if (d == null || d.photos.size < 2 || index !in d.photos.indices) d
        else d.copy(photos = d.photos.filterIndexed { i, _ -> i != index }, current = (if (index < d.current) d.current - 1 else d.current).coerceAtMost(d.photos.size - 2))
    }
    /** New details for the photo on the screen; null puts back what the file says. */
    fun details(info: PhotoInfo?) = _draft.update { d -> d?.copy(photos = d.photos.mapIndexed { i, p -> if (i == d.current) p.copy(info = info) else p }) }

    /**
     * Gives all photos the camera or the [lens] of the one on the screen, whose details are [from]. Every photo keeps the rest of its own details, and its own focal length and
     * f-number as far as that lens has them. [then] hears how many photos there are.
     */
    fun toAll(from: PhotoInfo, lens: Boolean, then: (Int) -> Unit) {
        val d = _draft.value ?: return; val now = d.photo.uri
        scope.launch {
            val files = withContext(Dispatchers.IO) { d.photos.filter { it.uri != now }.associate { it.uri to loader.details(Uri.parse(it.uri)) } }
            _draft.update { x -> x?.copy(photos = x.photos.map { p ->
                val file = files[p.uri] ?: return@map p; val i = p.info ?: file; val body = from.body; val glass = from.glass
                val new = if (lens) (if (glass != null) i.with(glass, file) else i.copy(lens = from.lens)).copy(lensText = from.lensText) else (if (body != null) i.with(body, file) else i.copy(make = from.make, model = from.model)).copy(cameraText = from.cameraText)
                p.copy(info = new.takeIf { it != file })
            }) }
            then(d.photos.size)
        }
    }

    // ---- gallery

    fun tryWith(uris: List<Uri>) { scope.launch { _trial.value = withContext(Dispatchers.IO) { uris.distinct().take(MOST_PHOTOS).map { DraftPhoto(it.toString(), loader.name(it)) } } } }
    fun favorite(template: String) = remember { m -> m.copy(favorites = if (template in m.favorites) m.favorites - template else m.favorites + template) }

    // ---- what is remembered

    private fun remember(f: (FrameMemory) -> FrameMemory) {
        scope.launch(Dispatchers.IO) { ready.join(); errors.guard(null) { file.withLock { val m = f(_memory.value); _memory.value = m; store.save(m) } } }
    }

    fun saveRecipe(name: String) { val s = _draft.value?.style ?: return; remember { m -> m.copy(recipes = listOf(FrameRecipe(UUID.randomUUID().toString(), name, s)) + m.recipes) } }
    fun deleteRecipe(id: String) = remember { m -> m.copy(recipes = m.recipes.filterNot { it.id == id }) }
    fun author(name: String) { edit { it.copy(texts = it.texts + (Slot.AUTHOR to name)) }; remember { it.copy(author = name) } }
    fun avatar(name: String?) { edit { it.copy(avatar = name) }; remember { it.copy(avatar = name) } }

    /** Adds a picture of the person's own; [then] gets its name. */
    fun addPicture(uri: Uri, cut: Boolean, then: (String) -> Unit) { scope.launch(Dispatchers.IO) { errors.guard(null) { then(pictures.add(uri, cut)) } } }
    fun removePicture(name: String) {
        pictures.remove(name)
        edit { s -> s.copy(ownMark = s.ownMark.takeIf { it != name }, ownDevice = s.ownDevice.takeIf { it != name }, avatar = s.avatar.takeIf { it != name }) }
        if (_memory.value.avatar == name) remember { it.copy(avatar = null) }
    }

    /** Loads the maker's picture of [gear] unless it is on the phone already or the person does not want it. */
    fun fetch(gear: Gear, again: Boolean = false, back: Boolean = false) { if (settings.current.loads(gear.maker)) scope.launch { pictures.fetch(gear, again, back) } }
    /** The cameras and lenses in the gallery's examples. */
    fun fetchExamples(again: Boolean = false) = SamplePhoto.gear.forEach { (g, back) -> fetch(g, again, back) }

    // ---- saving

    fun save(all: Boolean) {
        val d = _draft.value ?: return; if (job?.isActive == true) return
        val list = if (all) d.photos else listOf(d.photo)
        _saving.value = FrameSaving.Working(0, list.size)
        job = scope.launch(Dispatchers.IO) {
            val saved = ArrayList<Uri>(); val failed = ArrayList<String>(); var smaller = false; var place = ""
            try {
                for ((i, p) in list.withIndex()) {
                    ensureActive(); _saving.value = FrameSaving.Working(i, list.size)
                    try { val s = exporter.save(photo(p), d.style); saved += s.uri; smaller = smaller || s.smaller; place = s.place } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
                        ScaiLog.w("Frames", "Saving ${p.name} failed: ${e.javaClass.simpleName}: ${e.message}"); failed += "${p.name}: ${ErrorMapper.map(e, fallback = ErrorMapper.FILE).message}"
                    }
                }
            } finally { _saving.value = if (saved.isEmpty() && failed.isEmpty()) FrameSaving.Idle else FrameSaving.Done(saved, place, smaller, failed) }
            remember { it.copy(last = d.style) }
        }
    }
    /** Stops after the photo that is being written; finished files stay. */
    fun stopSaving() { job?.cancel() }
    fun savingSeen() { if (_saving.value is FrameSaving.Done) _saving.value = FrameSaving.Idle }

    fun trimMemory() { photos.evictAll(); thumbs.evictAll(); pictures.trimMemory() }

    // ---- small pictures

    private val thumbs = object : LruCache<String, Bitmap>(32 * 1024 * 1024) { override fun sizeOf(key: String, value: Bitmap) = value.byteCount }
    private val drawing = Semaphore(2)

    /** The framed photo in a small size, for the gallery and for the row of frames in the editor. */
    suspend fun thumbnail(photo: FramePhoto, style: FrameStyle, w: Int, h: Int): Bitmap {
        val key = "${style.hashCode()}|${photo.key}|${photo.info.hashCode()}|${pictures.stamp(photo.info.body, photo.info.glass)}|$w|$h"
        return thumbs.get(key) ?: drawing.withPermit { thumbs.get(key) ?: withContext(Dispatchers.Default) { renderer.preview(photo, style, w, h) }.also { thumbs.put(key, it) } }
    }

    companion object { const val MOST_PHOTOS = 30 }
}
