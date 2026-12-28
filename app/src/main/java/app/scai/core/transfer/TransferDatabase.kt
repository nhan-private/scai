package app.scai.core.transfer

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.core.database.sqlite.transaction
import app.scai.core.camera.MediaKind
import app.scai.core.camera.TransferOrigin

enum class TransferState {
    QUEUED, RECEIVING, VERIFYING, SAVED, DUPLICATE, SKIPPED, FAILED, CANCELLED;

    val isActive get() = this == QUEUED || this == RECEIVING || this == VERIFYING
    val isFinal get() = !isActive
}

data class TransferRecord(
    val id: Long = 0,
    val name: String,
    val savedName: String? = null,
    val kind: MediaKind,
    val origin: TransferOrigin,
    val cameraModel: String,
    val cameraSerial: String,
    val sourceId: String,
    val expectedSize: Long,
    val bytes: Long = 0,
    val state: TransferState = TransferState.QUEUED,
    val error: String? = null,
    val destUri: String? = null,
    val destLabel: String? = null,
    val sha256: String? = null,
    val reducedPostview: Boolean = false,
    val preview: Boolean = false,
    val attempts: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    /** Bytes per second while receiving (in-memory only). */
    val speed: Long = 0,
    /** True if this job can be retried from the camera card (card import / Remote API content). */
    val retryable: Boolean = false,
) {
    val progress: Float get() = if (expectedSize > 0) (bytes.toFloat() / expectedSize).coerceIn(0f, 1f) else 0f
}

/** Transfer history, favourites and albums. */
class TransferDatabase(context: Context) : SQLiteOpenHelper(context, "scai_library.db", null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE transfers(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL, saved_name TEXT, kind TEXT NOT NULL, origin TEXT NOT NULL,
                camera_model TEXT, camera_serial TEXT, source_id TEXT,
                expected_size INTEGER, bytes INTEGER, state TEXT NOT NULL, error TEXT,
                dest_uri TEXT, dest_label TEXT, sha256 TEXT, reduced INTEGER, preview INTEGER,
                attempts INTEGER, retryable INTEGER, created_at INTEGER, updated_at INTEGER,
                hidden INTEGER NOT NULL DEFAULT 0)"""
        )
        db.execSQL("CREATE INDEX idx_transfers_hash ON transfers(sha256)")
        db.execSQL("CREATE INDEX idx_transfers_source ON transfers(camera_serial, name, expected_size)")
        db.execSQL("CREATE TABLE favorites(uri TEXT PRIMARY KEY, added_at INTEGER)")
        db.execSQL("CREATE TABLE albums(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL UNIQUE, created_at INTEGER)")
        db.execSQL("CREATE TABLE album_items(album_id INTEGER NOT NULL, uri TEXT NOT NULL, PRIMARY KEY(album_id, uri))")
    }

    /**
     * Applies migrations one version at a time. Bump the version passed to the constructor and
     * add a `from ->` branch for every schema change; a missing step fails loudly instead of
     * silently running against an old schema.
     */
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        for (from in oldVersion until newVersion) {
            when (from) {
                // v2 (Phase 13, P12-K3): "Clear" hides saved transfers instead of deleting them, so the
                // Library keeps their camera origin and duplicate detection keeps working.
                1 -> db.execSQL("ALTER TABLE transfers ADD COLUMN hidden INTEGER NOT NULL DEFAULT 0")
                else -> throw IllegalStateException("No migration for scai_library.db v$from → v${from + 1}")
            }
        }
    }

    private fun values(r: TransferRecord) = ContentValues().apply {
        put("name", r.name); put("saved_name", r.savedName); put("kind", r.kind.name); put("origin", r.origin.name)
        put("camera_model", r.cameraModel); put("camera_serial", r.cameraSerial); put("source_id", r.sourceId)
        put("expected_size", r.expectedSize); put("bytes", r.bytes); put("state", r.state.name); put("error", r.error)
        put("dest_uri", r.destUri); put("dest_label", r.destLabel); put("sha256", r.sha256)
        put("reduced", if (r.reducedPostview) 1 else 0); put("preview", if (r.preview) 1 else 0)
        put("attempts", r.attempts); put("retryable", if (r.retryable) 1 else 0)
        put("created_at", r.createdAt); put("updated_at", r.updatedAt)
    }

    /** A phone that is full to the last byte cannot take the entry: it then gets a number above all others and lasts until SCAI closes. */
    @Synchronized fun insert(r: TransferRecord): TransferRecord {
        val id = runCatching { writableDatabase.insert("transfers", null, values(r)) }.getOrDefault(-1L)
        return r.copy(id = if (id >= 0) id else NOT_WRITTEN + unwritten++)
    }
    private var unwritten = 0L

    @Synchronized fun update(r: TransferRecord) {
        writableDatabase.update("transfers", values(r), "id=?", arrayOf(r.id.toString()))
    }

    @Synchronized fun delete(id: Long) { writableDatabase.delete("transfers", "id=?", arrayOf(id.toString())) }

    /**
     * Clears finished jobs from the transfer list. SAVED rows are only hidden: they are the record
     * that a Library file came from the camera (origin badge, camera model) and the basis of
     * duplicate detection. Rows that describe no saved file are deleted.
     */
    @Synchronized fun clearFinished() {
        writableDatabase.transaction {
            execSQL("UPDATE transfers SET hidden=1 WHERE state='SAVED'")
            delete("transfers", "state IN ('DUPLICATE','SKIPPED','CANCELLED')", null)
        }
    }

    private fun read(c: Cursor) = TransferRecord(
        id = c.getLong(c.getColumnIndexOrThrow("id")),
        name = c.getString(c.getColumnIndexOrThrow("name")),
        savedName = c.getString(c.getColumnIndexOrThrow("saved_name")),
        kind = runCatching { MediaKind.valueOf(c.getString(c.getColumnIndexOrThrow("kind"))) }.getOrDefault(MediaKind.OTHER),
        origin = runCatching { TransferOrigin.valueOf(c.getString(c.getColumnIndexOrThrow("origin"))) }.getOrDefault(TransferOrigin.CARD_IMPORT),
        cameraModel = c.getString(c.getColumnIndexOrThrow("camera_model")) ?: "",
        cameraSerial = c.getString(c.getColumnIndexOrThrow("camera_serial")) ?: "",
        sourceId = c.getString(c.getColumnIndexOrThrow("source_id")) ?: "",
        expectedSize = c.getLong(c.getColumnIndexOrThrow("expected_size")),
        bytes = c.getLong(c.getColumnIndexOrThrow("bytes")),
        state = runCatching { TransferState.valueOf(c.getString(c.getColumnIndexOrThrow("state"))) }.getOrDefault(TransferState.FAILED),
        error = c.getString(c.getColumnIndexOrThrow("error")),
        destUri = c.getString(c.getColumnIndexOrThrow("dest_uri")),
        destLabel = c.getString(c.getColumnIndexOrThrow("dest_label")),
        sha256 = c.getString(c.getColumnIndexOrThrow("sha256")),
        reducedPostview = c.getInt(c.getColumnIndexOrThrow("reduced")) == 1,
        preview = c.getInt(c.getColumnIndexOrThrow("preview")) == 1,
        attempts = c.getInt(c.getColumnIndexOrThrow("attempts")),
        retryable = c.getInt(c.getColumnIndexOrThrow("retryable")) == 1,
        createdAt = c.getLong(c.getColumnIndexOrThrow("created_at")),
        updatedAt = c.getLong(c.getColumnIndexOrThrow("updated_at")),
    )

    @Synchronized fun recent(limit: Int = 500): List<TransferRecord> =
        readableDatabase.query("transfers", null, "hidden=0", null, null, null, "id DESC", limit.toString()).use { c ->
            buildList { while (c.moveToNext()) add(read(c)) }
        }

    /** Finds a previously saved copy of the same camera file. */
    @Synchronized fun findSaved(serial: String, name: String, size: Long, sourceId: String): TransferRecord? =
        readableDatabase.query("transfers", null,
            "state='SAVED' AND camera_serial=? AND name=? AND expected_size=? AND source_id=?",
            arrayOf(serial, name, size.toString(), sourceId), null, null, "id DESC", "1").use { c ->
            if (c.moveToFirst()) read(c) else null
        }

    @Synchronized fun findByHash(hash: String, excludeId: Long): TransferRecord? =
        readableDatabase.query("transfers", null, "state='SAVED' AND sha256=? AND id<>?",
            arrayOf(hash, excludeId.toString()), null, null, "id DESC", "1").use { c ->
            if (c.moveToFirst()) read(c) else null
        }

    /** Marks transfers left unfinished by a previous run (created before [before]) as failed. */
    @Synchronized fun failInterrupted(before: Long = System.currentTimeMillis(), reason: String = TransferManager.INTERRUPTED) {
        val cv = ContentValues().apply { put("state", TransferState.FAILED.name); put("error", reason); put("bytes", 0) }
        writableDatabase.update("transfers", cv, "state IN ('QUEUED','RECEIVING','VERIFYING') AND created_at < ?", arrayOf(before.toString()))
    }

    // ---- favourites & albums ----

    @Synchronized fun favorites(): Set<String> =
        readableDatabase.rawQuery("SELECT uri FROM favorites", null).use { c -> buildSet { while (c.moveToNext()) add(c.getString(0)) } }

    @Synchronized fun setFavorite(uri: String, fav: Boolean) {
        if (fav) writableDatabase.insertWithOnConflict("favorites", null,
            ContentValues().apply { put("uri", uri); put("added_at", System.currentTimeMillis()) }, SQLiteDatabase.CONFLICT_REPLACE)
        else writableDatabase.delete("favorites", "uri=?", arrayOf(uri))
    }

    data class Album(val id: Long, val name: String, val uris: Set<String>)

    @Synchronized fun albums(): List<Album> {
        val items = HashMap<Long, MutableSet<String>>()
        readableDatabase.rawQuery("SELECT album_id, uri FROM album_items", null).use { c ->
            while (c.moveToNext()) items.getOrPut(c.getLong(0)) { mutableSetOf() } += c.getString(1)
        }
        return readableDatabase.rawQuery("SELECT id, name FROM albums ORDER BY name", null).use { c ->
            buildList { while (c.moveToNext()) add(Album(c.getLong(0), c.getString(1), items[c.getLong(0)].orEmpty())) }
        }
    }

    @Synchronized fun createAlbum(name: String): Long = writableDatabase.insertWithOnConflict("albums", null,
        ContentValues().apply { put("name", name.trim()); put("created_at", System.currentTimeMillis()) }, SQLiteDatabase.CONFLICT_IGNORE)

    @Synchronized fun deleteAlbum(id: Long) {
        writableDatabase.delete("album_items", "album_id=?", arrayOf(id.toString()))
        writableDatabase.delete("albums", "id=?", arrayOf(id.toString()))
    }

    @Synchronized fun addToAlbum(albumId: Long, uris: Collection<String>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            uris.forEach { db.insertWithOnConflict("album_items", null, ContentValues().apply { put("album_id", albumId); put("uri", it) }, SQLiteDatabase.CONFLICT_IGNORE) }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    @Synchronized fun removeFromAlbum(albumId: Long, uris: Collection<String>) {
        uris.forEach { writableDatabase.delete("album_items", "album_id=? AND uri=?", arrayOf(albumId.toString(), it)) }
    }

    /** Phase 12: camera model per saved destination URI (files SCAI received from a camera). */
    @Synchronized fun savedModelsByUri(): Map<String, String> =
        readableDatabase.rawQuery("SELECT dest_uri, camera_model FROM transfers WHERE state='SAVED' AND dest_uri IS NOT NULL ORDER BY id", null).use { c ->
            buildMap { while (c.moveToNext()) put(c.getString(0), c.getString(1) ?: "") }
        }

    /** Phase 12: the transfer record of a saved file, by its destination URI (latest first). */
    @Synchronized fun findByUri(uri: String): TransferRecord? =
        readableDatabase.query("transfers", null, "dest_uri=? AND state='SAVED'", arrayOf(uri), null, null, "id DESC", "1").use { c ->
            if (c.moveToNext()) read(c) else null
        }

    /** Phase 12 rename: favourites, albums and the transfer record follow the file to its new URI. */
    @Synchronized fun renameUri(old: String, new: String, newName: String) {
        if (old == new) {
            writableDatabase.execSQL("UPDATE transfers SET saved_name=? WHERE dest_uri=?", arrayOf(newName, old)); return
        }
        writableDatabase.transaction {
            execSQL("UPDATE OR REPLACE favorites SET uri=? WHERE uri=?", arrayOf(new, old))
            execSQL("UPDATE OR REPLACE album_items SET uri=? WHERE uri=?", arrayOf(new, old))
            execSQL("UPDATE transfers SET dest_uri=?, saved_name=? WHERE dest_uri=?", arrayOf(new, newName, old))
        }
    }

    @Synchronized fun forgetUris(uris: Collection<String>) {
        uris.forEach {
            writableDatabase.delete("favorites", "uri=?", arrayOf(it))
            writableDatabase.delete("album_items", "uri=?", arrayOf(it))
        }
    }

    companion object {
        /** v1: Phase 02–12. v2: Phase 13 `hidden` column (P12-K3). */
        const val DB_VERSION = 2
        const val NOT_WRITTEN = 1L shl 40
    }
}
