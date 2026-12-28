package app.scai.core.sony

import app.scai.ui.ScriptedCamera
import java.io.File
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * TOOL, not a test: serves the simulated Sony camera so that an installed SCAI can be exercised end to end, over Wi-Fi (an emulator
 * reaches this computer at 10.0.2.2) or over a USB cable (tools/emulator/UsbCamera.java). Skipped unless SCAI_SIM_MINUTES is set, e.g.
 * `SCAI_SIM_MINUTES=20 ./gradlew testDebugUnitTest --tests '*SimulatorServer*'`.
 *
 * SCAI_SIM_PORT: another port than 15740. SCAI_SIM_CARD: a folder with files, shown as the memory card in USB mode MTP, without remote
 * shooting. SCAI_SIM_PHOTO: a JPEG file; the camera takes this photo by itself each time a file with the same name and ".shoot" appears.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class SimulatorServer {
    @Test fun serve() {
        val minutes = System.getenv("SCAI_SIM_MINUTES")?.toLongOrNull()
        assumeTrue("set SCAI_SIM_MINUTES to run the simulator", minutes != null)
        val port = System.getenv("SCAI_SIM_PORT")?.toIntOrNull() ?: 15740
        val card = System.getenv("SCAI_SIM_CARD")?.let { File(it).listFiles()?.filter(File::isFile)?.sorted() }
        val photo = System.getenv("SCAI_SIM_PHOTO")?.let(::File)
        val camera = if (card != null) SimulatedSonyCamera(listenPort = port, mtp = true, cardDelete = true, model = "ILME-FX30")
        else SimulatedSonyCamera(photoProps = true, recordingStateProp = true, videoProps = true, listenPort = port, model = "ILME-FX30")
        camera.use { sim ->
            if (card == null) {
                sim.addSavingSettings() // as on a new FX30: small copies of the JPEG only
                sim.addAutofocus(400)
            }
            card?.forEachIndexed { i, f -> sim.card.add(SimulatedSonyCamera.CardFile(i + 1, f.name, f.readBytes())) }
            sim.liveJpeg = ScriptedCamera.sceneJpeg(640, 360)
            sim.liveUniqueFrames = true
            println("SIMULATOR READY on $port for $minutes min" + if (card == null) "" else ", ${card.size} files on the card")
            val end = System.currentTimeMillis() + minutes!! * 60_000
            var last = ""
            var taken = 0
            while (System.currentTimeMillis() < end) {
                Thread.sleep(1000)
                if (photo != null && File(photo.path + ".shoot").delete()) sim.pending.add(SimulatedSonyCamera.StoredFile("DSC0${7000 + ++taken}.JPG", photo.readBytes()))
                val now = "connections=${sim.connections} delivered=${sim.delivered.map { it.name to it.bytes.size }} liveFrames=${sim.liveFramesServed.get() / 50 * 50} buttons=${sim.buttonCalls.size} recording=${sim.recording}"
                if (now != last) { last = now; println("SIM $now") }
            }
        }
    }
}
