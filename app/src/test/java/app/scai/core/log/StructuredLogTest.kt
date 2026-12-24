package app.scai.core.log

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StructuredLogTest {
    @After fun tearDown() = ScaiLog.clear()

    @Test fun eventKeepsNameFieldsAndReadableMessage() {
        ScaiLog.clear()
        ScaiLog.event(LogLevel.INFO, "T", "connection.connected", "Connected: FX30", mapOf("kind" to "USB_PTP_REMOTE", "level" to 300, "none" to null))
        ScaiLog.i("T", "plain")
        val ev = ScaiLog.events("connection.").single()
        assertEquals("connection.connected", ev.event)
        assertEquals(mapOf("kind" to "USB_PTP_REMOTE", "level" to "300"), ev.fields)
        assertTrue(ev.toString().endsWith("T: Connected: FX30 [connection.connected kind=USB_PTP_REMOTE level=300]"))
        assertEquals(2, ScaiLog.snapshot().size)
    }

    @Test fun valuesWithSpacesAreQuoted() {
        assertEquals("abc", LogFields.quote("abc"))
        assertEquals("\"two words\"", LogFields.quote("two words"))
        assertEquals("\"\"", LogFields.quote(""))
        assertEquals("\"a\\\"b\"", LogFields.quote("a\"b"))
    }

    @Test fun debugEventsReachSinksButNotTheRing() {
        ScaiLog.clear()
        val seen = mutableListOf<LogEntry>()
        val sink = LogSink { e, _ -> seen += e }
        ScaiLog.addSink(sink)
        try { ScaiLog.event(LogLevel.DEBUG, "T", "x.debug", "d") } finally { ScaiLog.removeSink(sink) }
        assertEquals("x.debug", seen.single().event)
        assertTrue(ScaiLog.events().isEmpty())
    }
}
