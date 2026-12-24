package app.scai.core.transfer

import android.app.Application
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import app.scai.core.camera.MediaKind
import app.scai.core.camera.TransferOrigin
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Phase 13 (P12-K3): "Clear" in the transfer list hides saved transfers instead of deleting them,
 * so a Library file keeps its camera origin and a re-import is still recognised as a duplicate.
 * Also checks the v1 → v2 schema migration on a database written by the v1 schema.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class TransferHistoryClearTest {
    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private lateinit var db: TransferDatabase

    @Before fun setUp() { app.deleteDatabase("scai_library.db"); db = TransferDatabase(app) }
    @After fun tearDown() { db.close(); app.deleteDatabase("scai_library.db") }

    private fun rec(name: String, state: TransferState, uri: String? = null) = TransferRecord(
        name = name, kind = MediaKind.PHOTO, origin = TransferOrigin.REMOTE_CAPTURE, cameraModel = "ILME-FX30",
        cameraSerial = "SN1", sourceId = "cap:$name", expectedSize = 1000, bytes = 1000, state = state,
        destUri = uri, sha256 = if (uri != null) "hash-$name" else null, createdAt = 1, updatedAt = 1)

    @Test fun clearHidesSavedRowsButKeepsTheirLibraryRecord() {
        val saved = db.insert(rec("DSC00001.JPG", TransferState.SAVED, "content://x/1"))
        db.insert(rec("DSC00002.JPG", TransferState.DUPLICATE))
        db.insert(rec("DSC00003.JPG", TransferState.SKIPPED))
        db.insert(rec("DSC00004.JPG", TransferState.FAILED))
        db.clearFinished()

        // The transfer list no longer shows the saved / duplicate / skipped rows; failures stay.
        assertEquals(listOf("DSC00004.JPG"), db.recent().map { it.name })
        // The saved file keeps its camera origin and model in the Library…
        assertEquals("ILME-FX30", db.savedModelsByUri()["content://x/1"])
        assertNotNull(db.findByUri("content://x/1"))
        // …and a second import of the same camera file is still recognised.
        assertEquals(saved.id, db.findSaved("SN1", "DSC00001.JPG", 1000, "cap:DSC00001.JPG")?.id)
    }

    @Test fun migratesAVersion1Database() {
        db.close(); app.deleteDatabase("scai_library.db")
        // A database exactly as the v1 schema created it, with one saved row.
        SQLiteDatabase.openOrCreateDatabase(app.getDatabasePath("scai_library.db").apply { parentFile?.mkdirs() }, null).use { v1 ->
            v1.execSQL("""CREATE TABLE transfers(id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL, saved_name TEXT, kind TEXT NOT NULL, origin TEXT NOT NULL,
                camera_model TEXT, camera_serial TEXT, source_id TEXT,
                expected_size INTEGER, bytes INTEGER, state TEXT NOT NULL, error TEXT,
                dest_uri TEXT, dest_label TEXT, sha256 TEXT, reduced INTEGER, preview INTEGER,
                attempts INTEGER, retryable INTEGER, created_at INTEGER, updated_at INTEGER)""")
            v1.execSQL("CREATE TABLE favorites(uri TEXT PRIMARY KEY, added_at INTEGER)")
            v1.execSQL("CREATE TABLE albums(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL UNIQUE, created_at INTEGER)")
            v1.execSQL("CREATE TABLE album_items(album_id INTEGER NOT NULL, uri TEXT NOT NULL, PRIMARY KEY(album_id, uri))")
            v1.insert("transfers", null, ContentValues().apply {
                put("name", "OLD.ARW"); put("kind", "RAW"); put("origin", "REMOTE_CAPTURE"); put("camera_model", "ILCE-7M4")
                put("camera_serial", "S"); put("source_id", "s"); put("expected_size", 5L); put("bytes", 5L); put("state", "SAVED")
                put("dest_uri", "content://old/1"); put("reduced", 0); put("preview", 0); put("attempts", 1); put("retryable", 0)
                put("created_at", 1L); put("updated_at", 1L)
            })
            v1.version = 1
        }
        db = TransferDatabase(app)
        assertEquals(listOf("OLD.ARW"), db.recent().map { it.name })
        assertEquals(TransferDatabase.DB_VERSION, db.readableDatabase.version)
        db.clearFinished()
        assertTrue(db.recent().isEmpty())
        assertEquals("ILCE-7M4", db.savedModelsByUri()["content://old/1"])
        assertNull(db.findByUri("content://missing"))
    }
}
