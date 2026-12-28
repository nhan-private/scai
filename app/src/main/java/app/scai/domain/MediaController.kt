package app.scai.domain

import android.app.PendingIntent
import app.scai.core.camera.CameraSession
import app.scai.core.camera.Capability
import app.scai.core.camera.RemoteMediaItem
import app.scai.core.camera.TransferOrigin
import app.scai.core.error.ErrorMapper
import app.scai.core.error.ErrorReporter
import app.scai.core.log.ScaiLog
import app.scai.core.media.DeleteResult
import app.scai.core.media.LocalMedia
import app.scai.core.media.LocalMediaRepository
import app.scai.core.media.RenameResult
import app.scai.core.transfer.TransferManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Media management: camera card browsing/import (through the verifying [TransferManager]) and the
 * phone-side library ([LocalMediaRepository]).
 */
class MediaController(
    private val store: CameraStateStore,
    private val transfers: TransferManager,
    private val library: LocalMediaRepository,
    private val errors: ErrorReporter,
    private val scope: CoroutineScope,
) {
    /** The files of a card, together with the session that listed them. */
    private class Card(val of: CameraSession?, val items: List<RemoteMediaItem>)
    private val card = MutableStateFlow(Card(null, emptyList()))
    /** The files on the card of the camera that is connected now, never those of another one. Null as long as its card was not read. */
    val cardItems: StateFlow<List<RemoteMediaItem>?> = combine(store.session, card) { s, c -> if (s != null && c.of === s) c.items else null }.stateIn(scope, SharingStarted.Eagerly, null)
    private val loads = MutableStateFlow(0)
    val cardLoading: StateFlow<Boolean> = loads.map { it > 0 }.stateIn(scope, SharingStarted.Eagerly, false)

    fun loadCard(): Job = scope.launch {
        loads.update { it + 1 }
        try {
            errors.guard("Memory card") {
                val s = store.requireCapability(Capability.CONTENT_BROWSE, "Card browsing"); val list = s.listMedia()
                // Reading a full card takes a while: by now another camera may be connected, and its card be listed.
                card.update { if (store.session.value === s) Card(s, list) else it }
            }
        } finally { loads.update { it - 1 } }
    }

    /** Card thumbnails are cached per camera so scrolling does not re-read them over USB/Wi-Fi. */
    private val thumbCache = object : android.util.LruCache<String, ByteArray>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ByteArray) = value.size
    }

    /** Phase 16: drops the in-memory card thumbnails under memory pressure; they are re-read on demand. */
    fun trimMemory() { thumbCache.evictAll() }

    suspend fun cardThumb(item: RemoteMediaItem): ByteArray? {
        val s = store.session.value ?: return null
        val key = "${s.identity.serial}/${TransferManager.cardSourceId(item)}"
        thumbCache.get(key)?.let { return it }
        return s.thumbnail(item)?.also { thumbCache.put(key, it) }
    }

    /** True when this card file was already saved and the saved copy still exists. */
    suspend fun cardItemSaved(item: RemoteMediaItem): Boolean = withContext(Dispatchers.IO) {
        val serial = store.session.value?.identity?.serial ?: return@withContext false
        transfers.wasSaved(serial, item)
    }

    /** Queues card files for verified import. Returns how many were queued (duplicates excluded). */
    fun importFromCard(items: List<RemoteMediaItem>): Int = transfers.enqueue(items, TransferOrigin.CARD_IMPORT)

    /** Outcome of deleting card files: names deleted (confirmed by the camera) and failures with reasons. */
    data class CardDeleteResult(val deleted: List<String>, val failed: List<String>)

    /**
     * Deletes card files one by one, only after the user confirmed in the UI. Each deletion is
     * confirmed by the camera no longer listing the file; the list shows only confirmed removals.
     */
    fun deleteFromCard(items: List<RemoteMediaItem>, onResult: (CardDeleteResult) -> Unit): Job = scope.launch {
        val deleted = ArrayList<String>(); val failed = ArrayList<String>()
        errors.guard("Delete from the camera") {
            val s = store.requireCapability(Capability.CONTENT_DELETE, "Deleting files on the camera")
            for (item in items) {
                runCatching { s.deleteMedia(item) }
                    .onSuccess { deleted += item.name; card.update { c -> if (c.of === s) Card(s, c.items.filterNot { it.id == item.id }) else c } }
                    .onFailure { ScaiLog.w("Media", "Delete ${item.name}", it); failed += "${item.name}: ${ErrorMapper.map(it).message}" }
            }
        }
        onResult(CardDeleteResult(deleted, failed))
    }

    fun refreshLibrary(all: Boolean): Job = scope.launch { errors.guard("Library") { library.refresh(all) } }

    /** Copies private-library / folder items into the Gallery (verified). Reports the outcome. */
    fun saveToGallery(items: Collection<LocalMedia>, onResult: (LocalMediaRepository.SaveResult) -> Unit): Job = scope.launch {
        errors.guard("Save to Gallery") {
            val r = library.saveToGallery(items)
            onResult(r)
        }
    }

    suspend fun thumbnail(uri: android.net.Uri, kind: app.scai.core.camera.MediaKind?) = library.thumbnail(uri, kind)

    /** Phase 12: renames one library file in place (extension and bytes kept). */
    fun rename(m: LocalMedia, newBase: String, onResult: (RenameResult) -> Unit): Job = scope.launch {
        errors.guard("Rename") { onResult(library.rename(m, newBase)) }
    }

    /** Favourites and albums are written one after another, away from the screen. What cannot be written (the phone is full) is said. */
    private val notes = Dispatchers.IO.limitedParallelism(1)
    private fun note(block: () -> Unit): Job = scope.launch(notes) { errors.guard("Library") { block() } }
    fun setFavorite(items: Collection<LocalMedia>, favorite: Boolean): Job = note { library.setFavorite(items, favorite) }
    fun addToAlbum(id: Long, items: Collection<LocalMedia>): Job = note { library.addToAlbum(id, items) }
    fun createAlbum(name: String, items: Collection<LocalMedia>): Job = note { library.createAlbum(name, items) }
    fun removeFromAlbum(id: Long, items: Collection<LocalMedia>): Job = note { library.removeFromAlbum(id, items) }
    fun deleteAlbum(id: Long): Job = note { library.deleteAlbum(id) }

    fun storageReport() = library.storageReport().copy(cardThumbBytes = thumbCache.size().toLong())

    /**
     * Phase 12: clears thumbnail caches (phone and camera card) and SCAI's cache folder, keeping the
     * transfer folder. User media, LUTs, presets and settings are never touched. Reports bytes freed on disk.
     */
    fun clearCaches(onResult: (Long) -> Unit): Job = scope.launch {
        val freed = withContext(Dispatchers.IO) { library.clearCaches() }
        thumbCache.evictAll()
        onResult(freed)
    }

    /** Files that wait for the user's answer to Android's own question. */
    private var deleting: DeleteResult? = null

    fun deleteMedia(items: Collection<LocalMedia>, onFailed: (Int) -> Unit, onQuestion: (PendingIntent) -> Unit): Job = scope.launch {
        errors.guard("Delete") {
            val r = library.delete(items)
            deleting = r.takeIf { it.question != null }
            if (r.failed > 0) onFailed(r.failed)
            r.question?.let(onQuestion)
        }
    }

    /** The user answered the question of [deleteMedia]. After a no, everything stays as it was. */
    fun deleteAnswered(allowed: Boolean, onFailed: (Int) -> Unit, onQuestion: (PendingIntent) -> Unit): Job = scope.launch {
        val r = deleting ?: return@launch
        deleting = null
        if (!allowed) return@launch
        errors.guard("Delete") { library.forgetDeleted(r.asked) }
        if (r.next.isNotEmpty()) deleteMedia(r.next, onFailed, onQuestion).join()
    }
}
