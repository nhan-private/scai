package app.scai.core.media

import android.app.PendingIntent
import android.app.RecoverableSecurityException
import android.app.RemoteAction
import android.content.ClipData
import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.test.core.app.ApplicationProvider
import app.scai.ScaiApplication
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/**
 * Deleting photos that another app saved: Android refuses until the user has answered its own question.
 * [Gallery] stands in for Android's media store; the library, database and controller are the real ones.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GalleryDeleteTest {
    private lateinit var gallery: Gallery
    private val graph get() = ApplicationProvider.getApplicationContext<ScaiApplication>().graph
    private val library get() = graph.media
    private var question: PendingIntent? = null
    private var notDeleted = 0

    @Before fun setUp() { gallery = Robolectric.buildContentProvider(Gallery::class.java).create(MediaStore.AUTHORITY).get() }

    @After fun tearDown() { org.robolectric.util.ReflectionHelpers.setStaticField(Build.VERSION::class.java, "SDK_INT", 35) }

    private fun run(job: Job) { while (!job.isCompleted) { ShadowLooper.idleMainLooper(); Thread.sleep(2) }; ShadowLooper.idleMainLooper() }
    private fun photos(n: Int): List<LocalMedia> {
        repeat(n) { gallery.files[it + 1L] = "IMG_%05d.JPG".format(it + 1) }
        runBlocking { library.refresh(true) }
        return library.items.value.sortedBy { it.name }.also { assertEquals(n, it.size) }
    }
    private fun delete(items: List<LocalMedia>) { question = null; run(graph.mediaControl.deleteMedia(items, { notDeleted += it }) { question = it }) }
    private fun answer(yes: Boolean) { question = null; run(graph.mediaControl.deleteAnswered(yes, { notDeleted += it }) { question = it }) }

    @Test fun aNoKeepsThePhotoItsFavouriteMarkAndItsAlbum() {
        val (a, b) = photos(2)
        library.setFavorite(listOf(a), true); library.createAlbum("Wedding", listOf(a, b))
        delete(listOf(a))
        assertTrue("Android wants to ask", question != null)
        assertEquals("still listed while Android asks", 2, library.items.value.size)
        answer(yes = false)
        assertEquals(2, library.items.value.size)
        assertTrue(a.key in library.favorites.value); assertEquals(2, library.albums.value.single().uris.size)
        assertEquals(0, notDeleted)
    }

    @Test fun aYesRemovesThePhotoEverywhere() {
        val (a, b) = photos(2)
        library.setFavorite(listOf(a), true); library.createAlbum("Wedding", listOf(a, b))
        delete(listOf(a)); gallery.deleteAsked(); answer(yes = true)
        assertEquals(listOf(b.key), library.items.value.map { it.key })
        assertFalse(a.key in library.favorites.value); assertEquals(1, library.albums.value.single().uris.size)
    }

    @Test fun thousandsOfPhotosAreAskedInPartsAndroidAccepts() {
        val all = photos(4_500)
        delete(all)
        var questions = 0
        while (question != null) { questions++; gallery.deleteAsked(); answer(yes = true) }
        assertEquals(3, questions); assertEquals(listOf(2000, 2000, 500), gallery.requests.map { it.size })
        assertEquals(0, library.items.value.size)
    }

    @Test fun android10AsksForEachPhoto() {
        // Only the version number is Android 10 here; the exception with its own question is the same class.
        org.robolectric.util.ReflectionHelpers.setStaticField(Build.VERSION::class.java, "SDK_INT", 29)
        val (a, b, c) = photos(3)
        delete(listOf(a, b))
        var questions = 0
        while (question != null) { questions++; gallery.allowed += gallery.lastRefused; answer(yes = true) }
        assertEquals(2, questions)
        assertEquals(listOf(c.key), library.items.value.map { it.key }); assertEquals(0, notDeleted)
    }

    @Test fun aPhotoThatIsAlreadyGoneLeavesTheLibrary() {
        val (a, b) = photos(2)
        gallery.files.remove(a.mediaStoreId)
        delete(listOf(a))
        assertEquals(null, question); assertEquals(0, notDeleted)
        assertEquals(listOf(b.key), library.items.value.map { it.key })
    }

    /** Photos saved by another app, behind the same calls and refusals as Android's media store. */
    class Gallery : ContentProvider() {
        val files = LinkedHashMap<Long, String>()
        val requests = ArrayList<List<Uri>>()
        val allowed = HashSet<Long>()
        var lastRefused = 0L

        fun deleteAsked() { requests.last().forEach { files.remove(ContentUris.parseId(it)) } }

        override fun onCreate() = true
        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0
        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, order: String?): Cursor {
            val columns = projection ?: arrayOf(MediaStore.MediaColumns._ID)
            val c = MatrixCursor(columns)
            if ("images" !in uri.pathSegments) return c
            val one = uri.lastPathSegment?.toLongOrNull()
            files.filterKeys { one == null || it == one }.forEach { (id, name) ->
                c.addRow(columns.map { when (it) {
                    MediaStore.MediaColumns._ID -> id
                    MediaStore.MediaColumns.DISPLAY_NAME -> name
                    MediaStore.MediaColumns.MIME_TYPE -> "image/jpeg"
                    MediaStore.MediaColumns.RELATIVE_PATH -> "DCIM/Camera/"
                    else -> 1000L
                } })
            }
            return c
        }
        override fun delete(uri: Uri, selection: String?, args: Array<out String>?): Int {
            val id = ContentUris.parseId(uri)
            if (id !in files) return 0
            if (id in allowed) { files.remove(id); return 1 }
            lastRefused = id
            if (Build.VERSION.SDK_INT != 29) throw SecurityException("app.scai has no access to $uri")
            throw RecoverableSecurityException(SecurityException(), "Allow?", RemoteAction(Icon.createWithBitmap(android.graphics.Bitmap.createBitmap(1, 1, android.graphics.Bitmap.Config.ARGB_8888)), "Allow", "Allow", ask(context!!)))
        }
        override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
            assertEquals("create_delete_request", method)
            @Suppress("DEPRECATION") val clip = extras!!.getParcelable<ClipData>("clip_data")!!
            require(clip.itemCount <= 2000) { "Android 16 refuses more than 2000 files" }
            requests += List(clip.itemCount) { clip.getItemAt(it).uri }
            return Bundle().apply { putParcelable("result", ask(context!!)) }
        }
        private fun ask(c: Context) = PendingIntent.getActivity(c, 1, Intent("ask").setPackage(c.packageName), PendingIntent.FLAG_IMMUTABLE)
    }
}
