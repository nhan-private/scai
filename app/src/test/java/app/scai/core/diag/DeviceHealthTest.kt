package app.scai.core.diag

import android.app.Application
import android.content.Intent
import android.os.BatteryManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class DeviceHealthTest {
    private fun s(atMin: Double, pct: Int?, temp: Float?, cpuMs: Long, charging: Boolean? = false, thermal: Int? = 0) = DeviceHealthSample(
        atMillis = (atMin * 60_000).toLong(), batteryPercent = pct, batteryTempC = temp, charging = charging, batteryCurrentMicroA = null,
        thermalStatus = thermal, thermalHeadroom = null, processCpuMillis = cpuMs, javaHeapUsedBytes = 50L shl 20, javaHeapMaxBytes = 256L shl 20,
        nativeHeapBytes = 30L shl 20, threads = 40, openFiles = 80)

    @Test fun ratesComeFromTheTwoSamples() {
        // 30 minutes, 80 % → 70 %, 36 °C → 41 °C, 2 700 s of CPU time over 1 800 s = 150 % of one core.
        val sum = DeviceHealthSummary(s(0.0, 80, 36f, 0), s(30.0, 70, 41f, 2_700_000), worstThermal = 2, maxTempC = 41.5f, cores = 8)
        assertEquals(30.0, sum.minutes, 1e-9)
        assertEquals(20.0, sum.batteryPerHour!!, 1e-9)
        assertEquals(150.0, sum.cpuPercentOfOneCore!!, 1e-9)
        assertEquals(5f, sum.tempRiseC!!, 1e-6f)
        val f = sum.fields()
        assertEquals("20.00", f["battery.percent_per_hour"]); assertEquals("150.00", f["app.cpu_percent_of_one_core"])
        assertEquals("2", f["thermal.status_worst"]); assertEquals("no", f["hardware_verified"])
    }

    @Test fun noBatteryRateWhileChargingOrForAShortSession() {
        assertNull(DeviceHealthSummary(s(0.0, 80, 36f, 0), s(30.0, 85, 37f, 10, charging = true), null, null, 8).batteryPerHour)
        assertNull(DeviceHealthSummary(s(0.0, 80, 36f, 0), s(5.0, 79, 37f, 10), null, null, 8).batteryPerHour)
        // Unknown values are written as na, never guessed.
        val f = DeviceHealthSummary(s(0.0, null, null, 0, charging = null, thermal = null), s(20.0, null, null, 10, charging = null, thermal = null), null, null, 4).fields()
        assertEquals("na", f["battery.percent_per_hour"]); assertEquals("na", f["battery.temp_rise_c"]); assertEquals("na", f["thermal.status_now"])
    }

    @Test fun trackerReadsTheBatteryBroadcastAndProcessState() {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        @Suppress("DEPRECATION")
        ctx.sendStickyBroadcast(Intent(Intent.ACTION_BATTERY_CHANGED).putExtra(BatteryManager.EXTRA_LEVEL, 45).putExtra(BatteryManager.EXTRA_SCALE, 50)
            .putExtra(BatteryManager.EXTRA_TEMPERATURE, 372).putExtra(BatteryManager.EXTRA_PLUGGED, 0))
        val t = DeviceHealthTracker(ctx)
        t.reset()
        val first = t.track()
        assertEquals(90, first.batteryPercent)
        assertEquals(37.2f, first.batteryTempC!!, 1e-4f)
        assertEquals(false, first.charging)
        assertTrue(first.javaHeapMaxBytes > 0 && first.processCpuMillis >= 0)
        val sum = t.summary()
        assertEquals(first.atMillis, sum.start.atMillis)
        assertEquals(37.2f, sum.maxTempC!!, 1e-4f)
        val text = sum.toKeyValue()
        assertTrue(text.startsWith(DeviceHealthSummary.BEGIN)); assertTrue(text.trimEnd().endsWith(DeviceHealthSummary.END))
        assertNotNull(sum.fields()["app.java_heap_mb"])
        // A new session starts from a new first sample.
        t.reset(); val again = t.track()
        assertEquals(again.atMillis, t.summary().start.atMillis)
    }
}
