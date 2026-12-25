package app.scai.core.net

import app.scai.core.connection.ConnectionPolicy
import app.scai.core.remoteapi.RemoteApiClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException

/** Phase 16: cleartext traffic is limited in code to local camera addresses; replies are bounded. */
class LocalAddressTest {

    @Test fun localLiterals() {
        for (h in listOf("192.168.122.1", "10.0.0.1", "172.16.0.5", "172.31.255.1", "169.254.1.2", "127.0.0.1", "::1", "[fe80::1]", "fd00::2", "fe80::1%wlan0"))
            assertTrue(h, LocalAddress.isLocalLiteral(h))
    }

    @Test fun nonLocalOrNamesAreRefused() {
        for (h in listOf("8.8.8.8", "172.32.0.1", "192.169.0.1", "example.com", "camera.local", "192.168.1", "192.168.1.300", "2001:db8::1", "", null, "0x7f.0.0.1"))
            assertFalse(h.toString(), LocalAddress.isLocalLiteral(h))
    }

    @Test fun requireLocalHttp() {
        assertEquals("192.168.122.1", LocalAddress.requireLocalHttp("http://192.168.122.1:8080/sony").host)
        for (u in listOf("http://evil.example/sony", "file:///etc/hosts", "ftp://192.168.0.1/x", "http://8.8.8.8/", "not a url")) {
            try { LocalAddress.requireLocalHttp(u); fail(u) } catch (e: SecurityException) { /* expected */ }
        }
    }

    @Test fun remoteApiClientRefusesAnInternetBaseOrAReturnedInternetUrl() {
        try { RemoteApiClient("http://203.0.113.5:8080/sony", null); fail() } catch (e: SecurityException) { /* expected */ }
        val c = RemoteApiClient("http://192.168.122.1:8080/sony", null)
        try { c.open("http://203.0.113.5/postview.jpg"); fail() } catch (e: SecurityException) { /* expected */ }
    }

    @Test fun boundedRead() {
        assertEquals("hello", LocalAddress.readTextBounded(ByteArrayInputStream("hello".toByteArray()), 10))
        try { LocalAddress.readTextBounded(ByteArrayInputStream(ByteArray(20_000)), 10_000); fail() } catch (e: IOException) { /* expected */ }
    }

    @Test fun serialIsRedacted() {
        assertEquals("••••42", ConnectionPolicy.redactSerial("1234567842"))
        assertEquals("?", ConnectionPolicy.redactSerial(""))
        assertEquals("?", ConnectionPolicy.redactSerial(null))
    }

    /** The manifest must point at a config that permits cleartext (the Remote API has no HTTPS) and trusts only system CAs. */
    @Test fun networkSecurityConfigIsDeclared() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("android:networkSecurityConfig=\"@xml/network_security_config\""))
        val nsc = File("src/main/res/xml/network_security_config.xml").readText()
        assertTrue(nsc.contains("cleartextTrafficPermitted=\"true\""))
        assertTrue(nsc.contains("src=\"system\""))
        assertFalse("user CAs must not be trusted", nsc.contains("src=\"user\""))
    }

    /** SCAI's private library and the folder with diagnostic reports; nothing else of the cache or the phone's storage. */
    @Test fun fileProviderSharesOnlyTheLibraryAndReports() {
        val paths = Regex("<([a-z-]+-path) name=\"[a-z]+\" path=\"([^\"]+)\"").findAll(File("src/main/res/xml/file_paths.xml").readText()).map { it.groupValues[1] to it.groupValues[2] }.toList()
        assertEquals(listOf("files-path" to ".", "cache-path" to "reports/"), paths)
    }
}
