package app.scai.core.media

import app.scai.core.media.MediaAccess.Companion.IMAGES
import app.scai.core.media.MediaAccess.Companion.PICKED
import app.scai.core.media.MediaAccess.Companion.STORAGE
import app.scai.core.media.MediaAccess.Companion.VIDEO
import org.junit.Assert.assertEquals
import org.junit.Test

/** The three answers Android can give when SCAI asks to see the photos and videos of other apps. */
class MediaAccessTest {
    private fun access(sdk: Int, vararg granted: String) = MediaAccess.of(sdk) { it in granted }

    @Test fun eachAndroidVersionIsAskedForThePermissionsItKnows() {
        assertEquals(listOf(STORAGE), MediaAccess.permissions(29))
        assertEquals(listOf(STORAGE), MediaAccess.permissions(32))
        assertEquals(listOf(IMAGES, VIDEO), MediaAccess.permissions(33))
        // Without the third one, Android 14 and later report "denied" although some files were picked.
        assertEquals(listOf(IMAGES, VIDEO, PICKED), MediaAccess.permissions(34))
        assertEquals(listOf(IMAGES, VIDEO, PICKED), MediaAccess.permissions(36))
    }

    @Test fun allSomeOrNone() {
        assertEquals(MediaAccess.ALL, access(29, STORAGE))
        assertEquals(MediaAccess.NONE, access(32))
        assertEquals(MediaAccess.ALL, access(33, IMAGES, VIDEO))
        assertEquals(MediaAccess.NONE, access(33, STORAGE))
        assertEquals(MediaAccess.SELECTED, access(34, PICKED))
        assertEquals(MediaAccess.SELECTED, access(36, PICKED))
        assertEquals("the full permission also grants the small one", MediaAccess.ALL, access(35, IMAGES, VIDEO, PICKED))
        assertEquals(MediaAccess.NONE, access(35))
        assertEquals("unknown before Android 14", MediaAccess.NONE, access(33, PICKED))
    }
}
