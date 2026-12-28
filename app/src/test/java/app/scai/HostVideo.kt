package app.scai

import app.scai.core.video.SoftDecoder
import java.io.File
import java.nio.file.Files

/**
 * SCAI's own video decoders, built for this computer: `tools/ffmpeg/build.sh <folder> host`, then the tests with
 * `-Dscai.video.libs=<folder>/host/lib`. Tests that need them are skipped without.
 */
object HostVideo {
    /**
     * Whether they are there. A native library belongs to the class loader that loaded it, and Robolectric has one for every set of
     * stand-ins, several of them in one process: each gets a copy of its own.
     */
    val ready: Boolean by lazy {
        val from = System.getProperty("scai.video.libs")?.let(::File)?.takeIf { it.isDirectory } ?: return@lazy false
        val own = Files.createTempDirectory("scai-video").toFile().apply { deleteOnExit() }
        from.listFiles { f -> f.isFile }!!.forEach { f -> f.copyTo(File(own, f.name)).deleteOnExit() }
        System.setProperty("scai.video.libs", own.path)
        SoftDecoder.available
    }
}
