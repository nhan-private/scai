package app.scai.core.sony

import app.scai.ui.ScriptedCamera
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * TOOL, not a test: serves the simulated Sony PC Remote camera on TCP 15740 so an installed SCAI
 * build (emulator → host at 10.0.2.2) can be exercised end to end. Skipped unless
 * SCAI_SIM_MINUTES is set, e.g. `SCAI_SIM_MINUTES=20 ./gradlew testDebugUnitTest --tests '*SimulatorServer*'`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class SimulatorServer {
    @Test fun serve() {
        val minutes = System.getenv("SCAI_SIM_MINUTES")?.toLongOrNull()
        assumeTrue("set SCAI_SIM_MINUTES to run the simulator", minutes != null)
        SimulatedSonyCamera(photoProps = true, recordingStateProp = true, listenPort = 15740).use { sim ->
            sim.liveJpeg = ScriptedCamera.sceneJpeg(640, 360)
            sim.liveUniqueFrames = true
            println("SIMULATOR READY on 15740 for $minutes min")
            val end = System.currentTimeMillis() + minutes!! * 60_000
            var last = ""
            while (System.currentTimeMillis() < end) {
                Thread.sleep(1000)
                val now = "connections=${sim.connections} delivered=${sim.delivered.map { it.name to it.bytes.size }} liveFrames=${sim.liveFramesServed.get() / 50 * 50} buttons=${sim.buttonCalls.size} recording=${sim.recording}"
                if (now != last) { last = now; println("SIM $now") }
            }
        }
    }
}
