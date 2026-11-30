package app.scai.domain

import android.app.PendingIntent
import app.scai.core.camera.Capability
import app.scai.core.camera.RemoteMediaItem
import app.scai.core.camera.TransferOrigin
import app.scai.core.error.ErrorReporter
import app.scai.core.media.LocalMedia
import app.scai.core.media.LocalMediaRepository
import app.scai.core.transfer.TransferManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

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
    private val _cardItems = MutableStateFlow<List<RemoteMediaItem>>(emptyList())
    val cardItems: StateFlow<List<RemoteMediaItem>> = _cardItems
    private val _cardLoading = MutableStateFlow(false)
    val cardLoading: StateFlow<Boolean> = _cardLoading

    init {
        // Card listings belong to one session; never show another camera's files.
        scope.launch { store.session.collect { _cardItems.value = emptyList() } }
    }

    fun loadCard(): Job = scope.launch {
        _cardLoading.value = true
        try {
            errors.guard("Reading card") {
                _cardItems.value = store.requireCapability(Capability.CONTENT_BROWSE, "Card browsing").listMedia()
            }
        } finally { _cardLoading.value = false }
    }

    suspend fun cardThumb(item: RemoteMediaItem): ByteArray? = store.session.value?.thumbnail(item)

    /** Queues card files for verified import. Returns how many were queued (duplicates excluded). */
    fun importFromCard(items: List<RemoteMediaItem>): Int = transfers.enqueue(items, TransferOrigin.CARD_IMPORT)

    fun refreshLibrary(all: Boolean): Job = scope.launch { errors.guard("Library") { library.refresh(all) } }

    fun deleteMedia(items: Collection<LocalMedia>, onConfirmNeeded: (PendingIntent) -> Unit): Job = scope.launch {
        errors.guard("Delete") { library.delete(items)?.let(onConfirmNeeded) }
    }
}
